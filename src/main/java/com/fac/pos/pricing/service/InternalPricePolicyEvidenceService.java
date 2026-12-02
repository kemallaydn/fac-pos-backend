package com.fac.pos.pricing.service;

import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.catalog.repository.InternalCatalogProductRepository;
import com.fac.pos.pricing.entity.InternalPriceDraft;
import com.fac.pos.pricing.entity.InternalPricePolicyEvidenceSubmission;
import com.fac.pos.pricing.entity.InternalPricePolicyEvidenceSubmission.Category;
import com.fac.pos.pricing.entity.InternalPricePolicyEvidenceSubmission.Status;
import com.fac.pos.pricing.entity.InternalPriceReviewProposal;
import com.fac.pos.pricing.repository.InternalPriceDraftRepository;
import com.fac.pos.pricing.repository.InternalPricePolicyEvidenceSubmissionRepository;
import com.fac.pos.pricing.repository.InternalPriceReviewProposalRepository;
import java.time.Clock;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Internal, separately default-OFF evidence-fingerprint CLAIM ledger.
 * A SHA-256-looking value is NOT a verified document, issuer or approval.
 * Absolutely no method publishes a price, settles a tax or alters readiness.
 */
@Service
@ConditionalOnProperty(prefix = "fac.pos.pricing",
    name = "internal-policy-evidence-enabled", havingValue = "true")
public class InternalPricePolicyEvidenceService {
    private final PosAuthorizationService authorization;
    private final InternalPriceReviewProposalRepository proposals;
    private final InternalPriceDraftRepository drafts;
    private final InternalCatalogProductRepository products;
    private final InternalPricePolicyEvidenceSubmissionRepository submissions;
    private final PosAuditService audit;
    private final Clock clock;

    public InternalPricePolicyEvidenceService(PosAuthorizationService authorization,
            InternalPriceReviewProposalRepository proposals,
            InternalPriceDraftRepository drafts,
            InternalCatalogProductRepository products,
            InternalPricePolicyEvidenceSubmissionRepository submissions,
            PosAuditService audit) {
        this.authorization = authorization;
        this.proposals = proposals;
        this.drafts = drafts;
        this.products = products;
        this.submissions = submissions;
        this.audit = audit;
        this.clock = Clock.systemUTC();
    }

    /**
     * Authorization before repository access. In a single transaction, a new
     * claim is associated with the exact current draft/proposal version.
     * No unverified fingerprint may satisfy a B1.8b readiness blocker.
     */
    @Transactional
    public EvidenceReceipt submitClaim(String trustedActor, UUID merchantId, UUID storeId,
            UUID proposalId, Category category, String fingerprint) {
        validateInput(proposalId, category, fingerprint);
        var scope = authorization.requireStorePermission(
            trustedActor, merchantId, storeId, PosPermission.MANAGE_CATALOG);
        var proposal = scopedProposal(merchantId, storeId, proposalId);
        requireActiveDraftAndProduct(merchantId, storeId, proposal, true);
        var entity = new InternalPricePolicyEvidenceSubmission(UUID.randomUUID(),
            merchantId, storeId, proposalId, proposal.getDraftVersion(), category,
            fingerprint, scope.userId(), clock.instant());
        var persisted = submissions.saveAndFlush(entity);
        audit.record(merchantId, storeId, null, scope.userId(),
            "INTERNAL_PRICE_EVIDENCE_SUBMITTED", persisted.getId(), null);
        return receipt(persisted);
    }

    /** Historical unverified claim, not current policy and not a legal decision. */
    @Transactional(readOnly = true)
    public EvidenceReceipt readClaim(String trustedActor, UUID merchantId, UUID storeId,
            UUID claimId) {
        if (claimId == null) throw new IllegalArgumentException("Missing claim ID");
        authorization.requireStorePermission(
            trustedActor, merchantId, storeId, PosPermission.MANAGE_CATALOG);
        var claim = submissions.findByIdAndMerchantIdAndStoreIdAndStatus(
                claimId, merchantId, storeId, Status.SUBMITTED_UNVERIFIED)
            .orElseThrow(() -> new NoSuchElementException("Evidence claim unavailable"));
        var proposal = scopedProposal(merchantId, storeId, claim.getProposalId());
        requireActiveDraftAndProduct(merchantId, storeId, proposal, false);
        return receipt(claim);
    }

    private static void validateInput(UUID proposalId, Category category, String fingerprint) {
        if (proposalId == null || category == null || fingerprint == null
                || !fingerprint.matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException("Invalid evidence fingerprint claim");
        }
    }

    private InternalPriceReviewProposal scopedProposal(
            UUID merchantId, UUID storeId, UUID proposalId) {
        return proposals.findByIdAndMerchantIdAndStoreIdAndState(
                proposalId, merchantId, storeId, InternalPriceReviewProposal.State.PROPOSED)
            .orElseThrow(() -> new NoSuchElementException("Review proposal unavailable"));
    }

    private void requireActiveDraftAndProduct(UUID merchantId, UUID storeId,
            InternalPriceReviewProposal proposal, boolean requireCurrent) {
        var draft = drafts.findByIdAndMerchantIdAndStoreIdAndState(
                proposal.getDraftId(), merchantId, storeId, InternalPriceDraft.State.DRAFT)
            .orElseThrow(() -> new NoSuchElementException("Active price draft unavailable"));
        products.findByIdAndMerchantIdAndActiveTrue(draft.getProductId(), merchantId)
            .orElseThrow(() -> new NoSuchElementException("Active product unavailable"));
        if (requireCurrent && (draft.getRowVersion() == null
                || draft.getRowVersion().longValue() != proposal.getDraftVersion()
                || draft.getUnitPriceMinor() != proposal.getUnitPriceMinor()
                || draft.getMinorDigits() != proposal.getMinorDigits()
                || !Objects.equals(draft.getCurrencyCode(), proposal.getCurrencyCode()))) {
            throw new OptimisticLockingFailureException("Stale price review snapshot");
        }
    }

    private static EvidenceReceipt receipt(InternalPricePolicyEvidenceSubmission submission) {
        if (submission.getStatus() != Status.SUBMITTED_UNVERIFIED) {
            throw new IllegalStateException("No evidence verification authority");
        }
        return new EvidenceReceipt(submission.getId(), submission.getMerchantId(),
            submission.getStoreId(), submission.getProposalId(), submission.getDraftVersion(),
            submission.getCategory(), submission.getEvidenceFingerprint(),
            submission.getSubmittedBy(), submission.getStatus());
    }

    /** No raw documents or approved policy can be returned. */
    public record EvidenceReceipt(UUID id, UUID merchantId, UUID storeId, UUID proposalId,
            long draftVersion, Category category, String evidenceFingerprint,
            UUID submittedBy, Status status) {}
}
