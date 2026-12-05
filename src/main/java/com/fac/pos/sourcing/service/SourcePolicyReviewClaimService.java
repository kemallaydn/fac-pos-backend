package com.fac.pos.sourcing.service;

import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.sourcing.entity.SourcePolicyProposal;
import com.fac.pos.sourcing.entity.SourcePolicyReviewClaim;
import com.fac.pos.sourcing.entity.SourcePolicyReviewClaim.Status;
import com.fac.pos.sourcing.repository.SourcePolicyProposalRepository;
import com.fac.pos.sourcing.repository.SourcePolicyReviewClaimRepository;
import com.fac.pos.sourcing.repository.SourcePolicyReviewRevisionRepository;
import java.time.Clock;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * B3.3: Records an INDEPENDENT, UNVERIFIED review tracking CLAIM.
 * This is not provider verification, evidence approval, an active-source
 * revision or permission to issue a quote / mutate inventory / perform sale.
 */
@Service
@ConditionalOnProperty(prefix = "fac.pos.sources",
    name = "policy-review-claim-enabled", havingValue = "true")
public class SourcePolicyReviewClaimService {
    private final PosAuthorizationService authorization;
    private final SourcePolicyProposalRepository proposals;
    private final SourcePolicyReviewRevisionRepository revisions;
    private final SourcePolicyReviewClaimRepository claims;
    private final PosAuditService audit;
    private final Clock clock;

    public SourcePolicyReviewClaimService(PosAuthorizationService authorization,
            SourcePolicyProposalRepository proposals,
            SourcePolicyReviewRevisionRepository revisions,
            SourcePolicyReviewClaimRepository claims, PosAuditService audit) {
        this.authorization = authorization;
        this.proposals = proposals;
        this.revisions = revisions;
        this.claims = claims;
        this.audit = audit;
        this.clock = Clock.systemUTC();
    }

    /**
     * Compare-and-swap expectedReviewRevision is an independent REVIEW counter,
     * not source policy version. The DB transaction atomically advances this
     * counter, writes the immutable claim, and records audit.
     */
    @Transactional
    public Receipt recordUnverifiedReview(String verifiedActor,
            UUID merchantId, UUID storeId, UUID proposalId,
            long expectedProposalVersion, long expectedReviewRevision,
            String reviewCaseReference) {
        if (merchantId == null || storeId == null || proposalId == null
                || expectedProposalVersion < 1
                || expectedProposalVersion > SourcePolicyProposal.MAX_VERSION
                || expectedReviewRevision < 0
                || expectedReviewRevision >= SourcePolicyReviewClaim.MAX_REVISION) {
            throw new IllegalArgumentException("Invalid source policy review identity");
        }
        SourcePolicyReviewClaim.validateReviewCaseReference(reviewCaseReference);
        var reviewer = authorization.requireStorePermission(
            verifiedActor, merchantId, storeId, PosPermission.MANAGE_CATALOG);
        if (reviewer.role() != MerchantRole.OWNER) {
            throw new AccessDeniedException("Only OWNER can record source review claims");
        }
        var proposal = proposals.findByIdAndMerchantIdAndStoreIdAndStatus(
            proposalId, merchantId, storeId,
            SourcePolicyProposal.Status.PROPOSED_UNVERIFIED)
            .orElseThrow(() -> new NoSuchElementException("Source policy proposal unavailable"));
        if (!merchantId.equals(proposal.getMerchantId())
                || !storeId.equals(proposal.getStoreId())
                || !proposalId.equals(proposal.getId())
                || proposal.getStatus() != SourcePolicyProposal.Status.PROPOSED_UNVERIFIED
                || proposal.getProposedVersion() != expectedProposalVersion) {
            throw new IllegalStateException("Source policy proposal changed or has wrong scope");
        }
        SourcePolicyProposal.validate(proposal.getCapability(),
            proposal.getSourceType(), proposal.getProviderKey(),
            proposal.getProposedVersion(), proposal.getEffectiveFrom(),
            proposal.getEffectiveUntil());
        if (reviewer.userId().equals(proposal.getProposedBy())) {
            throw new AccessDeniedException("Independent source policy reviewer required");
        }

        // CAS fails closed on same expected revision; no retry or auto-approval.
        if (!revisions.advance(merchantId, storeId, proposal.getCapability(),
                expectedReviewRevision)) {
            throw new IllegalStateException("Stale source policy review revision");
        }
        var record = new SourcePolicyReviewClaim(UUID.randomUUID(),
            merchantId, storeId, proposal.getCapability(), proposalId,
            expectedProposalVersion, expectedReviewRevision + 1,
            reviewer.userId(), reviewCaseReference, clock.instant());
        var saved = claims.saveAndFlush(record);
        audit.record(merchantId, storeId, null, reviewer.userId(),
            "SOURCE_POLICY_REVIEW_CLAIMED", saved.getId(), null);
        return receipt(saved, merchantId, storeId);
    }

    /** Scoped receipt read is review history, never active source selection. */
    @Transactional(readOnly = true)
    public Receipt read(String verifiedActor, UUID merchantId, UUID storeId, UUID claimId) {
        if (merchantId == null || storeId == null || claimId == null) {
            throw new IllegalArgumentException("Missing source policy review scope");
        }
        var viewer = authorization.requireStorePermission(
            verifiedActor, merchantId, storeId, PosPermission.MANAGE_CATALOG);
        if (viewer.role() != MerchantRole.OWNER) {
            throw new AccessDeniedException("Only OWNER can inspect source review claims");
        }
        return receipt(claims.findByIdAndMerchantIdAndStoreIdAndStatus(
            claimId, merchantId, storeId, Status.UNVERIFIED_REVIEW_CLAIM)
            .orElseThrow(() -> new NoSuchElementException("Source review claim unavailable")),
            merchantId, storeId);
    }

    private static Receipt receipt(SourcePolicyReviewClaim value,
            UUID merchantId, UUID storeId) {
        if (value == null || !merchantId.equals(value.getMerchantId())
                || !storeId.equals(value.getStoreId())
                || value.getStatus() != Status.UNVERIFIED_REVIEW_CLAIM) {
            throw new IllegalStateException("Untrusted source review receipt");
        }
        return new Receipt(value.getId(), value.getMerchantId(), value.getStoreId(),
            value.getCapability(), value.getProposalId(), value.getProposalVersion(),
            value.getReviewRevision(), value.getStatus(),
            Verdict.NOT_APPROVED_NOT_ACTIVATABLE);
    }

    public enum Verdict { NOT_APPROVED_NOT_ACTIVATABLE }

    /** No approved status, provider credentials, monetary or stock authority. */
    public record Receipt(UUID id, UUID merchantId, UUID storeId,
        SourcePolicyProposal.Capability capability, UUID proposalId,
        long proposalVersion, long reviewRevision, Status status, Verdict verdict) {}
}
