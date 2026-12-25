package com.fac.pos.pricing.service;

import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.authorization.service.RolePermissionPolicy;
import com.fac.pos.catalog.repository.InternalCatalogProductRepository;
import com.fac.pos.pricing.entity.InternalPriceDraft;
import com.fac.pos.pricing.entity.InternalPriceReviewProposal;
import com.fac.pos.pricing.repository.InternalPriceDraftRepository;
import com.fac.pos.pricing.repository.InternalPriceReviewProposalRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.security.access.AccessDeniedException;

/**
 * An administrative diagnostic, NEVER a currency, VAT, unit, quote or sale
 * approval. No authenticated request can turn PROPOSED into a usable price.
 */
@Service
@ConditionalOnProperty(prefix = "fac.pos.pricing",
    name = "internal-review-readiness-enabled", havingValue = "true")
public class InternalPriceReviewReadinessService {
    public enum Status { BLOCKED }

    public enum Blocker {
        DRAFT_SNAPSHOT_STALE,
        PROPOSED_WINDOW_NOT_CURRENT,
        CURRENCY_POLICY_UNVERIFIED,
        UNIT_DEFINITION_UNVERIFIED,
        TAX_POLICY_UNVERIFIED,
        ROUNDING_POLICY_UNVERIFIED,
        VALIDITY_POLICY_UNVERIFIED
    }

    private final PosAuthorizationService authorization;
    private final InternalPriceReviewProposalRepository proposals;
    private final InternalPriceDraftRepository drafts;
    private final InternalCatalogProductRepository products;
    private final Clock clock;

    public InternalPriceReviewReadinessService(PosAuthorizationService authorization,
            InternalPriceReviewProposalRepository proposals,
            InternalPriceDraftRepository drafts,
            InternalCatalogProductRepository products) {
        this.authorization = authorization;
        this.proposals = proposals;
        this.drafts = drafts;
        this.products = products;
        this.clock = Clock.systemUTC();
    }

    /**
     * Authorization BEFORE even attempting the scoped proposal read. The
     * proposal's stored candidate tax/unit/date terms are not verification.
     * Until independently admitted policy registries exist, mandatory blockers
     * are ALWAYS present and the only possible status is BLOCKED.
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Assessment assess(String verifiedActor, UUID merchantId, UUID storeId,
            UUID proposalId) {
        if (proposalId == null || merchantId == null || storeId == null) {
            throw new IllegalArgumentException("Missing price review proposal ID");
        }
        var scope = authorization.requireStorePermission(
            verifiedActor, merchantId, storeId, PosPermission.MANAGE_CATALOG);
        if (scope == null || scope.userId() == null || !merchantId.equals(scope.merchantId())
                || !storeId.equals(scope.storeId())
                || !RolePermissionPolicy.allows(scope.role(), PosPermission.MANAGE_CATALOG)) {
            throw new AccessDeniedException("POS access denied");
        }
        var proposal = proposals.findByIdAndMerchantIdAndStoreIdAndState(
                proposalId, merchantId, storeId, InternalPriceReviewProposal.State.PROPOSED)
            .filter(candidate -> proposalId.equals(candidate.getId())
                && merchantId.equals(candidate.getMerchantId()) && storeId.equals(candidate.getStoreId())
                && candidate.getDraftId() != null && candidate.getState() == InternalPriceReviewProposal.State.PROPOSED
                && candidate.getProposedValidFrom() != null && candidate.getProposedValidUntil() != null
                && candidate.getProposedValidUntil().isAfter(candidate.getProposedValidFrom()))
            .orElseThrow(() -> new NoSuchElementException("Price review unavailable"));
        var draft = drafts.findByIdAndMerchantIdAndStoreIdAndState(
                proposal.getDraftId(), merchantId, storeId, InternalPriceDraft.State.DRAFT)
            .filter(candidate -> proposal.getDraftId().equals(candidate.getId())
                && merchantId.equals(candidate.getMerchantId()) && storeId.equals(candidate.getStoreId())
                && candidate.getState() == InternalPriceDraft.State.DRAFT && candidate.getProductId() != null)
            .orElseThrow(() -> new NoSuchElementException("Active price draft unavailable"));
        products.findByIdAndMerchantIdAndActiveTrue(draft.getProductId(), merchantId)
            .filter(product -> draft.getProductId().equals(product.getId())
                && merchantId.equals(product.getMerchantId()) && product.isActive())
            .orElseThrow(() -> new NoSuchElementException("Active catalog product unavailable"));

        boolean matching = draft.getRowVersion() != null
            && draft.getRowVersion().longValue() == proposal.getDraftVersion()
            && draft.getUnitPriceMinor() == proposal.getUnitPriceMinor()
            && draft.getMinorDigits() == proposal.getMinorDigits()
            && Objects.equals(draft.getCurrencyCode(), proposal.getCurrencyCode());
        Instant now = clock.instant();
        boolean inProposedWindow = !now.isBefore(proposal.getProposedValidFrom())
            && now.isBefore(proposal.getProposedValidUntil());
        var reasons = EnumSet.noneOf(Blocker.class);
        if (!matching) reasons.add(Blocker.DRAFT_SNAPSHOT_STALE);
        if (!inProposedWindow) reasons.add(Blocker.PROPOSED_WINDOW_NOT_CURRENT);
        // There is NO independently certified policy registry or signoff
        // source in B1.8b. A candidate cannot self-approve its own policy.
        reasons.add(Blocker.CURRENCY_POLICY_UNVERIFIED);
        reasons.add(Blocker.UNIT_DEFINITION_UNVERIFIED);
        reasons.add(Blocker.TAX_POLICY_UNVERIFIED);
        reasons.add(Blocker.ROUNDING_POLICY_UNVERIFIED);
        reasons.add(Blocker.VALIDITY_POLICY_UNVERIFIED);
        return new Assessment(proposalId, Status.BLOCKED, matching, List.copyOf(reasons));
    }

    /** No amount or tax is returned. These are diagnostics, not a checkout DTO. */
    public record Assessment(UUID proposalId, Status status,
            boolean snapshotMatchesCurrentDraft, List<Blocker> blockers) {
        public Assessment {
            Objects.requireNonNull(proposalId);
            if (status != Status.BLOCKED) {
                throw new IllegalArgumentException("Only BLOCKED review is supported");
            }
            blockers = List.copyOf(blockers);
            if (blockers.isEmpty()) {
                throw new IllegalArgumentException("No approval authority exists");
            }
        }
    }
}
