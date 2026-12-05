package com.fac.pos.sourcing.entity;

import com.fac.pos.sourcing.entity.SourcePolicyProposal.Capability;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Immutable, independently claimed review-case reference. A claim is NOT
 * verified evidence, provider readiness, source approval or activation.
 */
@Entity
@Table(name = "pos_source_policy_review_claims")
public class SourcePolicyReviewClaim {
    public enum Status { UNVERIFIED_REVIEW_CLAIM }
    public static final long MAX_REVISION = 1_000_000_000L;

    @Id @Column(nullable = false, updatable = false)
    private UUID id;
    @Column(name = "merchant_id", nullable = false, updatable = false)
    private UUID merchantId;
    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24, updatable = false)
    private Capability capability;
    @Column(name = "proposal_id", nullable = false, updatable = false)
    private UUID proposalId;
    @Column(name = "proposal_version", nullable = false, updatable = false)
    private long proposalVersion;
    @Column(name = "review_revision", nullable = false, updatable = false)
    private long reviewRevision;
    @Column(name = "claimant_id", nullable = false, updatable = false)
    private UUID claimantId;
    @Column(name = "review_case_ref", nullable = false, length = 48, updatable = false)
    private String reviewCaseRef;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32, updatable = false)
    private Status status;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected SourcePolicyReviewClaim() {}

    public SourcePolicyReviewClaim(UUID id, UUID merchantId, UUID storeId,
            Capability capability, UUID proposalId, long proposalVersion,
            long reviewRevision, UUID claimantId, String reviewCaseRef, Instant createdAt) {
        this.id = Objects.requireNonNull(id);
        this.merchantId = Objects.requireNonNull(merchantId);
        this.storeId = Objects.requireNonNull(storeId);
        this.capability = Objects.requireNonNull(capability);
        this.proposalId = Objects.requireNonNull(proposalId);
        this.claimantId = Objects.requireNonNull(claimantId);
        this.createdAt = Objects.requireNonNull(createdAt);
        if (proposalVersion < 1 || proposalVersion > MAX_REVISION
                || reviewRevision < 1 || reviewRevision > MAX_REVISION) {
            throw new IllegalArgumentException("Invalid unverified review revision");
        }
        validateReviewCaseReference(reviewCaseRef);
        this.proposalVersion = proposalVersion;
        this.reviewRevision = reviewRevision;
        this.reviewCaseRef = reviewCaseRef;
        this.status = Status.UNVERIFIED_REVIEW_CLAIM;
    }

    /** Strict non-secret tracking ID, not documentary proof or certification. */
    public static void validateReviewCaseReference(String value) {
        if (value == null || !value.matches("CASE-[A-Z0-9-]{6,40}")) {
            throw new IllegalArgumentException("Invalid source review tracking reference");
        }
    }

    public UUID getId() { return id; }
    public UUID getMerchantId() { return merchantId; }
    public UUID getStoreId() { return storeId; }
    public Capability getCapability() { return capability; }
    public UUID getProposalId() { return proposalId; }
    public long getProposalVersion() { return proposalVersion; }
    public long getReviewRevision() { return reviewRevision; }
    public UUID getClaimantId() { return claimantId; }
    public String getReviewCaseRef() { return reviewCaseRef; }
    public Status getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
}
