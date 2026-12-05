package com.fac.pos.sourcing.entity;

import com.fac.pos.sourcing.entity.SourcePolicyProposal.Capability;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Historical metadata for DECLARED external provider artifacts. The SHA-256
 * string is not independently computed/verified. No certification or routing.
 */
@Entity
@Table(name = "pos_external_provider_evidence_submissions")
public class ExternalProviderEvidenceSubmission {
    public enum Kind {
        CONTRACT_FIXTURE, TLS_TRUST_CHAIN, AUTH_SCOPE_MATRIX, UNIT_MAPPING,
        MONEY_TAX_PRECISION, STOCK_READ_SEMANTICS,
        STOCK_COMMIT_IDEMPOTENCY, OUTAGE_RECONCILIATION
    }
    public enum Status { SUBMITTED_UNVERIFIED }
    public static final Duration MAX_DECLARED_WINDOW = Duration.ofDays(180);

    @Id @Column(nullable = false, updatable = false)
    private UUID id;
    @Column(name = "merchant_id", nullable = false, updatable = false)
    private UUID merchantId;
    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 24)
    private Capability capability;
    @Column(name = "proposal_id", nullable = false, updatable = false)
    private UUID proposalId;
    @Column(name = "proposal_version", nullable = false, updatable = false)
    private long proposalVersion;
    @Column(name = "provider_key", nullable = false, updatable = false, length = 40)
    private String providerKey;
    @Enumerated(EnumType.STRING)
    @Column(name = "evidence_kind", nullable = false, updatable = false, length = 32)
    private Kind kind;
    @Column(name = "contract_version", nullable = false, updatable = false, length = 40)
    private String contractVersion;
    @Column(name = "artifact_sha256", nullable = false, updatable = false, length = 64)
    private String declaredSha256;
    @Column(name = "review_case_ref", nullable = false, updatable = false, length = 48)
    private String caseReference;
    @Column(name = "observed_at", nullable = false, updatable = false)
    private Instant observedAt;
    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;
    @Column(name = "submitted_by", nullable = false, updatable = false)
    private UUID submittedBy;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 24)
    private Status status;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ExternalProviderEvidenceSubmission() {}

    public ExternalProviderEvidenceSubmission(UUID id, UUID merchantId, UUID storeId,
            Capability capability, UUID proposalId, long proposalVersion,
            String providerKey, Kind kind, String contractVersion,
            String declaredSha256, String caseReference, Instant observedAt,
            Instant expiresAt, UUID submittedBy, Instant createdAt) {
        validate(kind, providerKey, contractVersion, declaredSha256,
            caseReference, observedAt, expiresAt);
        this.id = Objects.requireNonNull(id);
        this.merchantId = Objects.requireNonNull(merchantId);
        this.storeId = Objects.requireNonNull(storeId);
        this.capability = Objects.requireNonNull(capability);
        this.proposalId = Objects.requireNonNull(proposalId);
        if (proposalVersion < 1 || proposalVersion > SourcePolicyProposal.MAX_VERSION) {
            throw new IllegalArgumentException("Invalid evidence candidate version");
        }
        this.proposalVersion = proposalVersion;
        this.providerKey = providerKey;
        this.kind = kind;
        this.contractVersion = contractVersion;
        this.declaredSha256 = declaredSha256;
        this.caseReference = caseReference;
        this.observedAt = observedAt;
        this.expiresAt = expiresAt;
        this.submittedBy = Objects.requireNonNull(submittedBy);
        this.createdAt = Objects.requireNonNull(createdAt);
        this.status = Status.SUBMITTED_UNVERIFIED;
    }

    public static void validate(Kind kind, String providerKey, String contractVersion,
            String declaredSha256, String caseReference, Instant observedAt, Instant expiresAt) {
        if (kind == null || providerKey == null
                || !providerKey.matches("[a-z][a-z0-9_-]{0,39}")
                || contractVersion == null
                || !contractVersion.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,39}")
                || declaredSha256 == null
                || !declaredSha256.matches("[0-9a-f]{64}")
                || caseReference == null
                || !caseReference.matches("CASE-[A-Z0-9-]{6,40}")
                || observedAt == null || expiresAt == null
                || !expiresAt.isAfter(observedAt)) {
            throw new IllegalArgumentException("Invalid declared provider evidence metadata");
        }
        try {
            if (Duration.between(observedAt, expiresAt).compareTo(MAX_DECLARED_WINDOW) > 0) {
                throw new IllegalArgumentException("Declared evidence interval too long");
            }
        } catch (ArithmeticException overflow) {
            throw new IllegalArgumentException("Invalid declared evidence interval", overflow);
        }
    }

    public UUID getId() { return id; }
    public UUID getMerchantId() { return merchantId; }
    public UUID getStoreId() { return storeId; }
    public Capability getCapability() { return capability; }
    public UUID getProposalId() { return proposalId; }
    public long getProposalVersion() { return proposalVersion; }
    public String getProviderKey() { return providerKey; }
    public Kind getKind() { return kind; }
    public String getContractVersion() { return contractVersion; }
    public String getDeclaredSha256() { return declaredSha256; }
    public String getCaseReference() { return caseReference; }
    public Instant getObservedAt() { return observedAt; }
    public Instant getExpiresAt() { return expiresAt; }
    public UUID getSubmittedBy() { return submittedBy; }
    public Status getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
}
