package com.fac.pos.pricing.service;

import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.catalog.repository.InternalCatalogProductRepository;
import com.fac.pos.pricing.entity.InternalPriceDraft;
import com.fac.pos.pricing.entity.InternalPriceReviewProposal;
import com.fac.pos.pricing.entity.InternalPriceReviewProposal.State;
import com.fac.pos.pricing.model.QuoteAmountCalculator.TaxRounding;
import com.fac.pos.pricing.model.QuoteAmountCalculator.TaxTreatment;
import com.fac.pos.pricing.repository.InternalPriceDraftRepository;
import com.fac.pos.pricing.repository.InternalPriceReviewProposalRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Separately default-OFF review proposal only. Contains no publication, policy
 * approval, effective price, quote, stock, tax ownership or payment authority.
 */
@Service
@ConditionalOnProperty(prefix = "fac.pos.pricing", name = "internal-review-proposal-enabled",
    havingValue = "true")
public class InternalPriceReviewProposalService {
    private final PosAuthorizationService authorization;
    private final InternalPriceDraftRepository drafts;
    private final InternalCatalogProductRepository products;
    private final InternalPriceReviewProposalRepository proposals;
    private final PosAuditService audit;
    private final Clock clock;

    public InternalPriceReviewProposalService(PosAuthorizationService authorization,
            InternalPriceDraftRepository drafts, InternalCatalogProductRepository products,
            InternalPriceReviewProposalRepository proposals, PosAuditService audit) {
        this.authorization = authorization;
        this.drafts = drafts;
        this.products = products;
        this.proposals = proposals;
        this.audit = audit;
        this.clock = Clock.systemUTC();
    }

    /**
     * Every field is a PROPOSED review annotation, not a verified unit/tax
     * policy. Approval and actual effective dates are separate future gates.
     */
    public record ReviewTerms(String unitCode, TaxTreatment taxTreatment,
            TaxRounding taxRounding, int taxBasisPoints,
            Instant proposedValidFrom, Instant proposedValidUntil) {
        public ReviewTerms {
            if (unitCode == null || !unitCode.matches("[A-Z][A-Z0-9_]{0,15}")
                    || taxTreatment == null || taxRounding == null
                    || taxBasisPoints < 0 || taxBasisPoints > 10_000
                    || proposedValidFrom == null || proposedValidUntil == null
                    || !proposedValidUntil.isAfter(proposedValidFrom)) {
                throw new IllegalArgumentException("Invalid proposed review terms");
            }
        }
    }

    /** Immutable draft/version snapshot; a future draft revision makes it stale. */
    @Transactional
    public ProposalReceipt propose(String verifiedActor, UUID merchantId, UUID storeId,
            UUID draftId, long expectedDraftVersion, ReviewTerms terms) {
        if (draftId == null || expectedDraftVersion < 0 || terms == null) {
            throw new IllegalArgumentException("Invalid proposed review identity");
        }
        var scope = authorization.requireStorePermission(
            verifiedActor, merchantId, storeId, PosPermission.MANAGE_CATALOG);
        var draft = activeDraft(merchantId, storeId, draftId);
        if (draft.getRowVersion() == null
                || draft.getRowVersion().longValue() != expectedDraftVersion) {
            throw new OptimisticLockingFailureException("Stale draft review version");
        }
        var proposal = new InternalPriceReviewProposal(UUID.randomUUID(),
            merchantId, storeId, draftId, expectedDraftVersion,
            draft.getUnitPriceMinor(), draft.getCurrencyCode(), draft.getMinorDigits(),
            terms.unitCode(), terms.taxTreatment(), terms.taxRounding(),
            terms.taxBasisPoints(), terms.proposedValidFrom(),
            terms.proposedValidUntil(), clock.instant());
        var expected = receipt(proposal);
        var saved = receipt(proposals.saveAndFlush(proposal));
        if (!expected.equals(saved)) throw invalidPersistence();
        audit.record(merchantId, storeId, null, scope.userId(),
            "INTERNAL_PRICE_REVIEW_PROPOSED", saved.id(), null);
        return saved;
    }

    /** Historical PROPOSED snapshot; never imply still-current draft contents. */
    @Transactional(readOnly = true)
    public ProposalReceipt readProposed(String verifiedActor, UUID merchantId, UUID storeId,
            UUID proposalId) {
        if (proposalId == null) throw new IllegalArgumentException("Missing proposal ID");
        authorization.requireStorePermission(
            verifiedActor, merchantId, storeId, PosPermission.MANAGE_CATALOG);
        var entry = proposals.findByIdAndMerchantIdAndStoreIdAndState(
                proposalId, merchantId, storeId, State.PROPOSED)
            .orElseThrow(() -> new NoSuchElementException("Proposal unavailable"));
        var stored = receipt(entry);
        if (!proposalId.equals(stored.id()) || !Objects.equals(merchantId, stored.merchantId())
                || !Objects.equals(storeId, stored.storeId())) throw invalidPersistence();
        activeDraft(merchantId, storeId, stored.draftId());
        return stored;
    }

    private InternalPriceDraft activeDraft(UUID merchantId, UUID storeId, UUID draftId) {
        var draft = drafts.findByIdAndMerchantIdAndStoreIdAndState(
                draftId, merchantId, storeId, InternalPriceDraft.State.DRAFT)
            .orElseThrow(() -> new NoSuchElementException("Price draft unavailable"));
        if (!draftId.equals(draft.getId()) || !Objects.equals(merchantId, draft.getMerchantId())
                || !Objects.equals(storeId, draft.getStoreId()) || draft.getProductId() == null
                || draft.getState() != InternalPriceDraft.State.DRAFT || draft.getRowVersion() == null
                || draft.getRowVersion() < 0 || !validMoney(draft.getCurrencyCode(),
                    draft.getMinorDigits(), draft.getUnitPriceMinor())) throw invalidPersistence();
        var product = products.findByIdAndMerchantIdAndActiveTrue(draft.getProductId(), merchantId)
            .orElseThrow(() -> new NoSuchElementException("Active product unavailable"));
        if (!draft.getProductId().equals(product.getId()) || !Objects.equals(merchantId, product.getMerchantId())
                || !product.isActive()) throw invalidPersistence();
        return draft;
    }

    private static ProposalReceipt receipt(InternalPriceReviewProposal proposal) {
        if (proposal == null || proposal.getId() == null || proposal.getMerchantId() == null
                || proposal.getStoreId() == null || proposal.getDraftId() == null
                || proposal.getDraftVersion() < 0 || proposal.getState() != State.PROPOSED
                || !validMoney(proposal.getCurrencyCode(), proposal.getMinorDigits(), proposal.getUnitPriceMinor())) {
            throw invalidPersistence();
        }
        try {
            return new ProposalReceipt(proposal.getId(), proposal.getMerchantId(),
            proposal.getStoreId(), proposal.getDraftId(), proposal.getDraftVersion(),
            proposal.getUnitPriceMinor(), proposal.getCurrencyCode(), proposal.getMinorDigits(),
            new ReviewTerms(proposal.getUnitCode(), proposal.getTaxTreatment(),
                proposal.getTaxRounding(), proposal.getTaxBasisPoints(),
                proposal.getProposedValidFrom(), proposal.getProposedValidUntil()),
            proposal.getState());
        } catch (IllegalArgumentException invalidTerms) {
            throw invalidPersistence();
        }
    }

    private static boolean validMoney(String currency, int digits, long amount) {
        return currency != null && currency.matches("[A-Z]{3}") && digits >= 0 && digits <= 3 && amount > 0;
    }

    private static IllegalStateException invalidPersistence() {
        return new IllegalStateException("Inconsistent private review proposal");
    }

    /** Source-only receipt, not a current/approved/sellable price or quote. */
    public record ProposalReceipt(UUID id, UUID merchantId, UUID storeId,
            UUID draftId, long draftVersion, long unitPriceMinor,
            String currencyCode, int minorDigits, ReviewTerms terms, State state) {}
}
