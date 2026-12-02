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
 * Immutable claim that a caller submitted a SHA-256 fingerprint string.
 * It is NOT independently authenticated evidence, approval or price authority.
 */
@Entity
@Table(name = "pos_internal_price_policy_evidence_submissions")
public class InternalPricePolicyEvidenceSubmission {
    public enum Category { CURRENCY, UNIT, TAX, ROUNDING, VALIDITY }
    public enum Status { SUBMITTED_UNVERIFIED }

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "merchant_id", nullable = false, updatable = false)
    private UUID merchantId;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    @Column(name = "proposal_id", nullable = false, updatable = false)
    private UUID proposalId;

    @Column(name = "draft_version", nullable = false, updatable = false)
    private long draftVersion;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, updatable = false, length = 12)
    private Category category;

    @Column(name = "evidence_fingerprint", nullable = false, updatable = false, length = 64)
    private String evidenceFingerprint;

    @Column(name = "submitted_by", nullable = false, updatable = false)
    private UUID submittedBy;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, updatable = false, length = 24)
    private Status status;

    @Column(name = "submitted_at", nullable = false, updatable = false)
    private Instant submittedAt;

    protected InternalPricePolicyEvidenceSubmission() {}

    public InternalPricePolicyEvidenceSubmission(UUID id, UUID merchantId, UUID storeId,
            UUID proposalId, long draftVersion, Category category, String evidenceFingerprint,
            UUID submittedBy, Instant submittedAt) {
        this.id = Objects.requireNonNull(id);
        this.merchantId = Objects.requireNonNull(merchantId);
        this.storeId = Objects.requireNonNull(storeId);
        this.proposalId = Objects.requireNonNull(proposalId);
        if (draftVersion < 0 || category == null || evidenceFingerprint == null
                || !evidenceFingerprint.matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException("Invalid unverified evidence claim");
        }
        this.draftVersion = draftVersion;
        this.category = category;
        this.evidenceFingerprint = evidenceFingerprint;
        this.submittedBy = Objects.requireNonNull(submittedBy);
        this.submittedAt = Objects.requireNonNull(submittedAt);
        this.status = Status.SUBMITTED_UNVERIFIED;
    }

    public UUID getId() { return id; }
    public UUID getMerchantId() { return merchantId; }
    public UUID getStoreId() { return storeId; }
    public UUID getProposalId() { return proposalId; }
    public long getDraftVersion() { return draftVersion; }
    public Category getCategory() { return category; }
    public String getEvidenceFingerprint() { return evidenceFingerprint; }
    public UUID getSubmittedBy() { return submittedBy; }
    public Instant getSubmittedAt() { return submittedAt; }
    public Status getStatus() { return status; }
}
