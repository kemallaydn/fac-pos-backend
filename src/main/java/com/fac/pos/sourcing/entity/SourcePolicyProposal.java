package com.fac.pos.sourcing.entity;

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
 * Immutable proposed source ownership for ONE store and capability.
 * Never an active route, approved policy, provider credential or quote.
 */
@Entity
@Table(name = "pos_source_policy_proposals")
public class SourcePolicyProposal {
    public enum Capability { CATALOG_IDENTITY, UNIT_DEFINITION, PRICE_QUOTE, INVENTORY }
    public enum SourceType { INTERNAL, EXTERNAL }
    public enum Status { PROPOSED_UNVERIFIED }
    public static final long MAX_VERSION = 1_000_000_000L;

    @Id @Column(nullable = false, updatable = false)
    private UUID id;
    @Column(name = "merchant_id", nullable = false, updatable = false)
    private UUID merchantId;
    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24, updatable = false)
    private Capability capability;
    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", nullable = false, length = 8, updatable = false)
    private SourceType sourceType;
    @Column(name = "provider_key", length = 40, updatable = false)
    private String providerKey;
    @Column(name = "proposed_version", nullable = false, updatable = false)
    private long proposedVersion;
    @Column(name = "effective_from", nullable = false, updatable = false)
    private Instant effectiveFrom;
    @Column(name = "effective_until", nullable = false, updatable = false)
    private Instant effectiveUntil;
    @Column(name = "proposed_by", nullable = false, updatable = false)
    private UUID proposedBy;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24, updatable = false)
    private Status status;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected SourcePolicyProposal() {}

    public SourcePolicyProposal(UUID id, UUID merchantId, UUID storeId,
            Capability capability, SourceType sourceType, String providerKey,
            long proposedVersion, Instant effectiveFrom, Instant effectiveUntil,
            UUID proposedBy, Instant createdAt) {
        validate(capability, sourceType, providerKey,
            proposedVersion, effectiveFrom, effectiveUntil);
        this.id = Objects.requireNonNull(id);
        this.merchantId = Objects.requireNonNull(merchantId);
        this.storeId = Objects.requireNonNull(storeId);
        this.capability = capability;
        this.sourceType = sourceType;
        this.providerKey = providerKey;
        this.proposedVersion = proposedVersion;
        this.effectiveFrom = effectiveFrom;
        this.effectiveUntil = effectiveUntil;
        this.proposedBy = Objects.requireNonNull(proposedBy);
        this.createdAt = Objects.requireNonNull(createdAt);
        this.status = Status.PROPOSED_UNVERIFIED;
    }

    /** Fail closed on invalid provider selection, versions or date intervals. */
    public static void validate(Capability capability, SourceType sourceType,
            String providerKey, long version, Instant from, Instant until) {
        if (capability == null || sourceType == null
                || version < 1 || version > MAX_VERSION || from == null
                || until == null || !until.isAfter(from)) {
            throw new IllegalArgumentException("Invalid source policy proposal");
        }
        if (sourceType == SourceType.INTERNAL && providerKey != null) {
            throw new IllegalArgumentException("INTERNAL cannot name an external provider");
        }
        if (sourceType == SourceType.EXTERNAL
                && (providerKey == null
                    || !providerKey.matches("[a-z][a-z0-9_-]{0,39}"))) {
            throw new IllegalArgumentException("Invalid external provider key");
        }
    }

    public UUID getId() { return id; }
    public UUID getMerchantId() { return merchantId; }
    public UUID getStoreId() { return storeId; }
    public Capability getCapability() { return capability; }
    public SourceType getSourceType() { return sourceType; }
    public String getProviderKey() { return providerKey; }
    public long getProposedVersion() { return proposedVersion; }
    public Instant getEffectiveFrom() { return effectiveFrom; }
    public Instant getEffectiveUntil() { return effectiveUntil; }
    public UUID getProposedBy() { return proposedBy; }
    public Status getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
}
