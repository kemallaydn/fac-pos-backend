package com.fac.pos.pricing.entity;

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
 * Append-only bytes-to-claimed-digest comparison, not evidence authentication.
 * An equal SHA-256 digest is not a regulatory or merchant price approval.
 */
@Entity
@Table(name = "pos_internal_price_policy_integrity_findings")
public class InternalPricePolicyIntegrityFinding {
    public enum Outcome { MATCHED_UNVERIFIED, MISMATCH }
    public enum Status { INTEGRITY_ONLY }

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "merchant_id", nullable = false, updatable = false)
    private UUID merchantId;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    @Column(name = "claim_id", nullable = false, updatable = false)
    private UUID claimId;

    @Column(name = "claim_fingerprint", length = 64, nullable = false, updatable = false)
    private String claimFingerprint;

    @Column(name = "observed_fingerprint", length = 64, nullable = false, updatable = false)
    private String observedFingerprint;

    @Column(name = "submitted_by", nullable = false, updatable = false)
    private UUID submittedBy;

    @Column(name = "reviewed_by", nullable = false, updatable = false)
    private UUID reviewedBy;

    @Enumerated(EnumType.STRING)
    @Column(name = "outcome", length = 24, nullable = false, updatable = false)
    private Outcome outcome;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 16, nullable = false, updatable = false)
    private Status status;

    @Column(name = "reviewed_at", nullable = false, updatable = false)
    private Instant reviewedAt;

    protected InternalPricePolicyIntegrityFinding() {}

    public InternalPricePolicyIntegrityFinding(UUID id, UUID merchantId, UUID storeId,
            UUID claimId, String claimFingerprint, String observedFingerprint,
            UUID submittedBy, UUID reviewedBy, Outcome outcome, Instant reviewedAt) {
        this.id = Objects.requireNonNull(id);
        this.merchantId = Objects.requireNonNull(merchantId);
        this.storeId = Objects.requireNonNull(storeId);
        this.claimId = Objects.requireNonNull(claimId);
        if (claimFingerprint == null || !claimFingerprint.matches("[0-9a-f]{64}")
                || observedFingerprint == null || !observedFingerprint.matches("[0-9a-f]{64}")
                || submittedBy == null || reviewedBy == null
                || submittedBy.equals(reviewedBy)
                || outcome == null
                || (outcome == Outcome.MATCHED_UNVERIFIED
                    && !claimFingerprint.equals(observedFingerprint))
                || (outcome == Outcome.MISMATCH
                    && claimFingerprint.equals(observedFingerprint))) {
            throw new IllegalArgumentException("Invalid integrity-only finding");
        }
        this.claimFingerprint = claimFingerprint;
        this.observedFingerprint = observedFingerprint;
        this.submittedBy = submittedBy;
        this.reviewedBy = reviewedBy;
        this.outcome = outcome;
        this.status = Status.INTEGRITY_ONLY;
        this.reviewedAt = Objects.requireNonNull(reviewedAt);
    }

    public UUID getId() { return id; }
    public UUID getMerchantId() { return merchantId; }
    public UUID getStoreId() { return storeId; }
    public UUID getClaimId() { return claimId; }
    public String getClaimFingerprint() { return claimFingerprint; }
    public String getObservedFingerprint() { return observedFingerprint; }
    public UUID getSubmittedBy() { return submittedBy; }
    public UUID getReviewedBy() { return reviewedBy; }
    public Outcome getOutcome() { return outcome; }
    public Status getStatus() { return status; }
    public Instant getReviewedAt() { return reviewedAt; }
}
