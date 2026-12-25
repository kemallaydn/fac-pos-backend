package com.fac.pos.pricing.service;

import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.catalog.repository.InternalCatalogProductRepository;
import com.fac.pos.pricing.entity.InternalPriceDraft;
import com.fac.pos.pricing.entity.InternalPricePolicyEvidenceSubmission;
import com.fac.pos.pricing.entity.InternalPricePolicyEvidenceSubmission.Status;
import com.fac.pos.pricing.entity.InternalPricePolicyIntegrityFinding;
import com.fac.pos.pricing.entity.InternalPricePolicyIntegrityFinding.Outcome;
import com.fac.pos.pricing.entity.InternalPriceReviewProposal;
import com.fac.pos.pricing.model.BoundedEvidenceDigest;
import com.fac.pos.pricing.repository.InternalPriceDraftRepository;
import com.fac.pos.pricing.repository.InternalPricePolicyEvidenceSubmissionRepository;
import com.fac.pos.pricing.repository.InternalPricePolicyIntegrityFindingRepository;
import com.fac.pos.pricing.repository.InternalPriceReviewProposalRepository;
import java.time.Clock;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Default-OFF server-internal SHA-256 *byte consistency* reviewer.
 * Only a distinct active merchant OWNER can check a submitted claim.
 * Source issuer, bytes authenticity, legality, tax and price remain UNVERIFIED.
 * No HTTP interface, provider fallback, publication or price permission.
 */
@Service
@ConditionalOnProperty(prefix = "fac.pos.pricing",
    name = "internal-policy-integrity-enabled", havingValue = "true")
public class InternalPricePolicyIntegrityService {
    private final PosAuthorizationService authorization;
    private final InternalPricePolicyEvidenceSubmissionRepository claims;
    private final InternalPriceReviewProposalRepository proposals;
    private final InternalPriceDraftRepository drafts;
    private final InternalCatalogProductRepository products;
    private final InternalPricePolicyIntegrityFindingRepository findings;
    private final PosAuditService audit;
    private final Clock clock;

    public InternalPricePolicyIntegrityService(PosAuthorizationService authorization,
            InternalPricePolicyEvidenceSubmissionRepository claims,
            InternalPriceReviewProposalRepository proposals, InternalPriceDraftRepository drafts,
            InternalCatalogProductRepository products,
            InternalPricePolicyIntegrityFindingRepository findings, PosAuditService audit) {
        this.authorization = authorization;
        this.claims = claims;
        this.proposals = proposals;
        this.drafts = drafts;
        this.products = products;
        this.findings = findings;
        this.audit = audit;
        this.clock = Clock.systemUTC();
    }

    /**
     * A trusted server-internal caller supplies ephemeral bounded bytes.
     * OWNER check precedes any claim/draft/product access and a submitter can
     * NEVER check their own claim. This is no independent issuer attestation.
     * One append-only finding per claim, no automatic retry on failures.
     */
    @Transactional
    public IntegrityReceipt checkClaim(String trustedActor, UUID merchantId, UUID storeId,
            UUID claimId, byte[] ephemeralContents) {
        if (claimId == null || merchantId == null || storeId == null || ephemeralContents == null
                || ephemeralContents.length == 0
                || ephemeralContents.length > BoundedEvidenceDigest.MAX_BYTES) {
            throw new IllegalArgumentException("Invalid integrity check input");
        }
        var scope = authorization.requireStorePermission(
            trustedActor, merchantId, storeId, PosPermission.MANAGE_CATALOG);
        if (!exactOwner(scope, merchantId, storeId)) {
            throw new AccessDeniedException("Independent owner review required");
        }
        var claim = claims.findByIdAndMerchantIdAndStoreIdAndStatus(
                claimId, merchantId, storeId, Status.SUBMITTED_UNVERIFIED)
            .filter(candidate -> claimId.equals(candidate.getId())
                && merchantId.equals(candidate.getMerchantId()) && storeId.equals(candidate.getStoreId())
                && candidate.getStatus() == Status.SUBMITTED_UNVERIFIED
                && candidate.getProposalId() != null && candidate.getSubmittedBy() != null
                && canonicalDigest(candidate.getEvidenceFingerprint()))
            .orElseThrow(() -> new NoSuchElementException("Evidence claim unavailable"));
        if (scope.userId().equals(claim.getSubmittedBy())) {
            throw new AccessDeniedException("Independent reviewer required");
        }
        var proposal = proposals.findByIdAndMerchantIdAndStoreIdAndState(
                claim.getProposalId(), merchantId, storeId,
                InternalPriceReviewProposal.State.PROPOSED)
            .filter(candidate -> claim.getProposalId().equals(candidate.getId())
                && merchantId.equals(candidate.getMerchantId()) && storeId.equals(candidate.getStoreId())
                && candidate.getState() == InternalPriceReviewProposal.State.PROPOSED
                && candidate.getDraftId() != null)
            .orElseThrow(() -> new NoSuchElementException("Review proposal unavailable"));
        var draft = drafts.findByIdAndMerchantIdAndStoreIdAndState(
                proposal.getDraftId(), merchantId, storeId, InternalPriceDraft.State.DRAFT)
            .filter(candidate -> proposal.getDraftId().equals(candidate.getId())
                && merchantId.equals(candidate.getMerchantId()) && storeId.equals(candidate.getStoreId())
                && candidate.getState() == InternalPriceDraft.State.DRAFT && candidate.getProductId() != null)
            .orElseThrow(() -> new NoSuchElementException("Active price draft unavailable"));
        products.findByIdAndMerchantIdAndActiveTrue(draft.getProductId(), merchantId)
            .filter(product -> draft.getProductId().equals(product.getId())
                && merchantId.equals(product.getMerchantId()) && product.isActive())
            .orElseThrow(() -> new NoSuchElementException("Active product unavailable"));
        if (draft.getRowVersion() == null
                || draft.getRowVersion().longValue() != proposal.getDraftVersion()
                || draft.getRowVersion().longValue() != claim.getDraftVersion()
                || draft.getUnitPriceMinor() != proposal.getUnitPriceMinor()
                || draft.getMinorDigits() != proposal.getMinorDigits()
                || !Objects.equals(draft.getCurrencyCode(), proposal.getCurrencyCode())) {
            throw new OptimisticLockingFailureException("Stale price evidence claim");
        }
        String observed = BoundedEvidenceDigest.sha256(ephemeralContents);
        Outcome outcome = BoundedEvidenceDigest.matches(
            claim.getEvidenceFingerprint(), observed)
            ? Outcome.MATCHED_UNVERIFIED : Outcome.MISMATCH;
        UUID findingId = UUID.randomUUID();
        var finding = findings.saveAndFlush(new InternalPricePolicyIntegrityFinding(
            findingId, merchantId, storeId, claimId,
            claim.getEvidenceFingerprint(), observed, claim.getSubmittedBy(),
            scope.userId(), outcome, clock.instant()));
        if (!exactFinding(finding, findingId, merchantId, storeId)
                || !claimId.equals(finding.getClaimId())
                || !claim.getSubmittedBy().equals(finding.getSubmittedBy())
                || !scope.userId().equals(finding.getReviewedBy())
                || !claim.getEvidenceFingerprint().equals(finding.getClaimFingerprint())
                || !observed.equals(finding.getObservedFingerprint())
                || outcome != finding.getOutcome()) throw invalidFinding();
        audit.record(merchantId, storeId, null, scope.userId(),
            "INTERNAL_PRICE_INTEGRITY_CHECKED", finding.getId(), null);
        return receipt(finding);
    }

    /** Historical integrity only; no current signed/tax/price authority. */
    @Transactional(readOnly = true)
    public IntegrityReceipt readFinding(String trustedActor, UUID merchantId, UUID storeId,
            UUID findingId) {
        if (findingId == null || merchantId == null || storeId == null) throw new IllegalArgumentException("Missing integrity finding ID");
        var scope = authorization.requireStorePermission(
            trustedActor, merchantId, storeId, PosPermission.MANAGE_CATALOG);
        if (!exactOwner(scope, merchantId, storeId)) {
            throw new AccessDeniedException("Owner-only historical integrity read");
        }
        var finding = findings.findByIdAndMerchantIdAndStoreIdAndStatus(
            findingId, merchantId, storeId, InternalPricePolicyIntegrityFinding.Status.INTEGRITY_ONLY)
            .filter(candidate -> exactFinding(candidate, findingId, merchantId, storeId))
            .orElseThrow(() -> new NoSuchElementException("Integrity finding unavailable"));
        // Historical record remains "only integrity" even if the draft changes.
        return receipt(finding);
    }

    private static boolean exactOwner(PosAuthorizationService.AuthorizedStore scope, UUID merchantId, UUID storeId) {
        return scope != null && scope.userId() != null && scope.role() == MerchantRole.OWNER
            && merchantId.equals(scope.merchantId()) && storeId.equals(scope.storeId());
    }

    private static boolean canonicalDigest(String digest) {
        return digest != null && digest.matches("[0-9a-f]{64}");
    }

    private static boolean exactFinding(InternalPricePolicyIntegrityFinding finding, UUID id,
            UUID merchantId, UUID storeId) {
        return finding != null && id.equals(finding.getId()) && merchantId.equals(finding.getMerchantId())
            && storeId.equals(finding.getStoreId()) && finding.getClaimId() != null
            && finding.getSubmittedBy() != null && finding.getReviewedBy() != null
            && !finding.getSubmittedBy().equals(finding.getReviewedBy()) && finding.getReviewedAt() != null
            && finding.getStatus() == InternalPricePolicyIntegrityFinding.Status.INTEGRITY_ONLY
            && canonicalDigest(finding.getClaimFingerprint()) && canonicalDigest(finding.getObservedFingerprint())
            && ((finding.getOutcome() == Outcome.MATCHED_UNVERIFIED
                    && finding.getClaimFingerprint().equals(finding.getObservedFingerprint()))
                || (finding.getOutcome() == Outcome.MISMATCH
                    && !finding.getClaimFingerprint().equals(finding.getObservedFingerprint())));
    }

    private static IllegalStateException invalidFinding() {
        return new IllegalStateException("Inconsistent integrity finding");
    }

    private static IntegrityReceipt receipt(InternalPricePolicyIntegrityFinding finding) {
        if (finding.getStatus() != InternalPricePolicyIntegrityFinding.Status.INTEGRITY_ONLY) {
            throw new IllegalStateException("No policy approval via integrity review");
        }
        return new IntegrityReceipt(finding.getId(), finding.getClaimId(),
            finding.getOutcome(), finding.getStatus(), finding.getReviewedBy());
    }

    /** Intentionally omits raw content, digests and anything sale/approval-like. */
    public record IntegrityReceipt(UUID id, UUID claimId, Outcome outcome,
            InternalPricePolicyIntegrityFinding.Status status, UUID reviewedBy) {}
}
