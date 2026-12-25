package com.fac.pos.pricing.service;

import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.authorization.service.RolePermissionPolicy;
import com.fac.pos.catalog.repository.InternalCatalogProductRepository;
import com.fac.pos.pricing.entity.InternalPriceDraft;
import com.fac.pos.pricing.entity.InternalPricePolicyEvidenceSubmission;
import com.fac.pos.pricing.entity.InternalPriceReviewProposal;
import com.fac.pos.pricing.model.BoundedEvidenceDigest;
import com.fac.pos.pricing.repository.InternalEvidenceVaultRepository;
import com.fac.pos.pricing.repository.InternalPriceDraftRepository;
import com.fac.pos.pricing.repository.InternalPricePolicyEvidenceSubmissionRepository;
import com.fac.pos.pricing.repository.InternalPriceReviewProposalRepository;
import java.time.Clock;
import java.util.Arrays;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Source-only encrypted document intake. It does NOT authenticate document
 * issuer/source, prove legal accuracy, approve tax or publish a sellable price.
 * No HTTP/mobile endpoint. A matching SHA-256 remains UNVERIFIED.
 */
@Service
@ConditionalOnProperty(prefix = "fac.pos.pricing",
    name = "internal-evidence-vault-enabled", havingValue = "true")
public class InternalEvidenceVaultService {
    private final PosAuthorizationService authorization;
    private final InternalPricePolicyEvidenceSubmissionRepository claims;
    private final InternalPriceReviewProposalRepository proposals;
    private final InternalPriceDraftRepository drafts;
    private final InternalCatalogProductRepository products;
    private final InternalEvidenceVaultRepository vault;
    private final InternalEvidenceVaultCipher cipher;
    private final InternalPricePolicyIntegrityService integrity;
    private final PosAuditService audit;
    private final Clock clock;

    public InternalEvidenceVaultService(PosAuthorizationService authorization,
            InternalPricePolicyEvidenceSubmissionRepository claims,
            InternalPriceReviewProposalRepository proposals, InternalPriceDraftRepository drafts,
            InternalCatalogProductRepository products, InternalEvidenceVaultRepository vault,
            InternalEvidenceVaultCipher cipher, InternalPricePolicyIntegrityService integrity,
            PosAuditService audit) {
        if (!cipher.available()) {
            throw new IllegalStateException("Enabled evidence vault requires a valid server key");
        }
        this.authorization = authorization;
        this.claims = claims;
        this.proposals = proposals;
        this.drafts = drafts;
        this.products = products;
        this.vault = vault;
        this.cipher = cipher;
        this.integrity = integrity;
        this.audit = audit;
        this.clock = Clock.systemUTC();
    }

    /**
     * Only the ORIGINAL active submitter may attach a bounded blob to their
     * own existing claim. Digest mismatch is rejected before encryption.
     */
    @Transactional
    public StoreReceipt storeClaim(String trustedActor, UUID merchantId, UUID storeId,
            UUID claimId, byte[] contents) {
        validInput(claimId, contents);
        var actor = requireScope(trustedActor, merchantId, storeId);
        var claim = scopedClaim(merchantId, storeId, claimId);
        if (!actor.userId().equals(claim.getSubmittedBy())) {
            throw new AccessDeniedException("Only original submitter may attach evidence");
        }
        requireCurrentDraft(merchantId, storeId, claim);
        // Caller owns a mutable array. Digest and AES-GCM MUST consume the
        // same bounded private snapshot or a concurrent mutation can poison
        // the append-only stored evidence. Wipe only our owned copy.
        byte[] snapshot = contents.clone();
        InternalEvidenceVaultCipher.Sealed sealed;
        try {
            String digest = BoundedEvidenceDigest.sha256(snapshot);
            if (!BoundedEvidenceDigest.matches(claim.getEvidenceFingerprint(), digest)) {
                throw new IllegalArgumentException("Claim does not match evidence bytes");
            }
            sealed = cipher.seal(scope(merchantId, storeId, claim), snapshot);
        } finally {
            Arrays.fill(snapshot, (byte) 0);
        }
        int inserted = vault.insert(merchantId, storeId, claimId,
            claim.getDraftVersion(), claim.getEvidenceFingerprint(),
            actor.userId(), sealed, clock.instant());
        if (inserted != 1) throw new IllegalStateException("Evidence vault insert failed");
        audit.record(merchantId, storeId, null, actor.userId(),
            "INTERNAL_PRICE_EVIDENCE_ENCRYPTED", claimId, null);
        return new StoreReceipt(claimId, "STORED_UNVERIFIED");
    }

    /**
     * Independent OWNER-only server-side decrypt + V40 integrity finding.
     * Plaintext is wiped even if V40 denies, duplicate-conflicts or audits fail.
     */
    @Transactional
    public InternalPricePolicyIntegrityService.IntegrityReceipt verifyStoredClaim(
            String trustedReviewer, UUID merchantId, UUID storeId, UUID claimId) {
        if (claimId == null) throw new IllegalArgumentException("Missing evidence claim ID");
        var reviewer = requireScope(trustedReviewer, merchantId, storeId);
        if (reviewer.role() != MerchantRole.OWNER) {
            throw new AccessDeniedException("Owner-only evidence review");
        }
        var claim = scopedClaim(merchantId, storeId, claimId);
        if (reviewer.userId().equals(claim.getSubmittedBy())) {
            throw new AccessDeniedException("Independent reviewer required");
        }
        requireCurrentDraft(merchantId, storeId, claim);
        var envelope = vault.findScoped(merchantId, storeId, claimId)
            .orElseThrow(() -> new NoSuchElementException("Encrypted evidence unavailable"));
        if (envelope.keyVersion() != 1
                || envelope.claimVersion() != claim.getDraftVersion()
                || !Objects.equals(envelope.fingerprint(), claim.getEvidenceFingerprint())
                || !Objects.equals(envelope.submitter(), claim.getSubmittedBy())) {
            throw new IllegalStateException("Encrypted evidence binding mismatch");
        }
        byte[] original = cipher.open(scope(merchantId, storeId, claim), envelope.sealed());
        try {
            if (!BoundedEvidenceDigest.matches(claim.getEvidenceFingerprint(),
                    BoundedEvidenceDigest.sha256(original))) {
                throw new IllegalStateException("Encrypted evidence digest mismatch");
            }
            // V40 reauthorizes and records an append-only INTEGRITY_ONLY finding.
            var finding = integrity.checkClaim(trustedReviewer, merchantId, storeId, claimId, original);
            if (finding == null || finding.id() == null || !claimId.equals(finding.claimId())
                    || !reviewer.userId().equals(finding.reviewedBy())
                    || finding.status() != com.fac.pos.pricing.entity.InternalPricePolicyIntegrityFinding.Status.INTEGRITY_ONLY
                    || finding.outcome() != com.fac.pos.pricing.entity.InternalPricePolicyIntegrityFinding.Outcome.MATCHED_UNVERIFIED) {
                throw new IllegalStateException("Inconsistent integrity-only evidence receipt");
            }
            return finding;
        } finally {
            Arrays.fill(original, (byte) 0);
        }
    }

    private InternalPricePolicyEvidenceSubmission scopedClaim(
            UUID merchantId, UUID storeId, UUID claimId) {
        return claims.findByIdAndMerchantIdAndStoreIdAndStatus(
                claimId, merchantId, storeId,
                InternalPricePolicyEvidenceSubmission.Status.SUBMITTED_UNVERIFIED)
            .filter(candidate -> claimId.equals(candidate.getId())
                && merchantId.equals(candidate.getMerchantId()) && storeId.equals(candidate.getStoreId())
                && candidate.getStatus() == InternalPricePolicyEvidenceSubmission.Status.SUBMITTED_UNVERIFIED
                && candidate.getProposalId() != null && candidate.getSubmittedBy() != null
                && candidate.getEvidenceFingerprint() != null
                && candidate.getEvidenceFingerprint().matches("[0-9a-f]{64}"))
            .orElseThrow(() -> new NoSuchElementException("Evidence claim unavailable"));
    }

    private void requireCurrentDraft(UUID merchantId, UUID storeId,
            InternalPricePolicyEvidenceSubmission claim) {
        var review = proposals.findByIdAndMerchantIdAndStoreIdAndState(
                claim.getProposalId(), merchantId, storeId,
                InternalPriceReviewProposal.State.PROPOSED)
            .filter(candidate -> claim.getProposalId().equals(candidate.getId())
                && merchantId.equals(candidate.getMerchantId()) && storeId.equals(candidate.getStoreId())
                && candidate.getState() == InternalPriceReviewProposal.State.PROPOSED && candidate.getDraftId() != null)
            .orElseThrow(() -> new NoSuchElementException("Review proposal unavailable"));
        var draft = drafts.findByIdAndMerchantIdAndStoreIdAndState(
                review.getDraftId(), merchantId, storeId, InternalPriceDraft.State.DRAFT)
            .filter(candidate -> review.getDraftId().equals(candidate.getId())
                && merchantId.equals(candidate.getMerchantId()) && storeId.equals(candidate.getStoreId())
                && candidate.getState() == InternalPriceDraft.State.DRAFT && candidate.getProductId() != null)
            .orElseThrow(() -> new NoSuchElementException("Active price draft unavailable"));
        products.findByIdAndMerchantIdAndActiveTrue(draft.getProductId(), merchantId)
            .filter(product -> draft.getProductId().equals(product.getId())
                && merchantId.equals(product.getMerchantId()) && product.isActive())
            .orElseThrow(() -> new NoSuchElementException("Active product unavailable"));
        if (draft.getRowVersion() == null
                || draft.getRowVersion().longValue() != claim.getDraftVersion()
                || draft.getRowVersion().longValue() != review.getDraftVersion()
                || draft.getUnitPriceMinor() != review.getUnitPriceMinor()
                || draft.getMinorDigits() != review.getMinorDigits()
                || !Objects.equals(draft.getCurrencyCode(), review.getCurrencyCode())) {
            throw new OptimisticLockingFailureException("Stale evidence snapshot");
        }
    }

    private PosAuthorizationService.AuthorizedStore requireScope(String actor, UUID merchantId, UUID storeId) {
        var scope = authorization.requireStorePermission(actor, merchantId, storeId, PosPermission.MANAGE_CATALOG);
        if (scope == null || scope.userId() == null || merchantId == null || storeId == null
                || !merchantId.equals(scope.merchantId()) || !storeId.equals(scope.storeId())
                || !RolePermissionPolicy.allows(scope.role(), PosPermission.MANAGE_CATALOG)) {
            throw new AccessDeniedException("POS access denied");
        }
        return scope;
    }

    private static void validInput(UUID claimId, byte[] bytes) {
        if (claimId == null || bytes == null || bytes.length == 0
                || bytes.length > BoundedEvidenceDigest.MAX_BYTES) {
            throw new IllegalArgumentException("Invalid evidence vault payload");
        }
    }

    private static InternalEvidenceVaultCipher.Scope scope(UUID merchantId, UUID storeId,
            InternalPricePolicyEvidenceSubmission claim) {
        return new InternalEvidenceVaultCipher.Scope(merchantId, storeId, claim.getId(),
            claim.getDraftVersion(), claim.getEvidenceFingerprint());
    }

    /** No decrypted evidence, issuer, tax policy or price in any response. */
    public record StoreReceipt(UUID claimId, String status) {}
}
