package com.fac.pos.catalog.entity;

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
 * Merchant-scoped, append-only *proposed* unit identity.
 * No verified conversion, scale calibration, stock or price authority.
 */
@Entity
@Table(name = "pos_internal_unit_definition_proposals")
public class InternalUnitDefinitionProposal {
    public enum Dimension { COUNT, MASS, VOLUME }
    public enum Status { PROPOSED_UNVERIFIED }

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "merchant_id", nullable = false, updatable = false)
    private UUID merchantId;

    @Column(name = "origin_store_id", nullable = false, updatable = false)
    private UUID originStoreId;

    @Column(name = "unit_code", length = 16, nullable = false, updatable = false)
    private String unitCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "dimension", length = 12, nullable = false, updatable = false)
    private Dimension dimension;

    @Column(name = "proposed_fractional_digits", nullable = false, updatable = false)
    private int proposedFractionalDigits;

    @Column(name = "proposed_by", nullable = false, updatable = false)
    private UUID proposedBy;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 24, nullable = false, updatable = false)
    private Status status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected InternalUnitDefinitionProposal() {}

    public InternalUnitDefinitionProposal(UUID id, UUID merchantId, UUID originStoreId,
            String unitCode, Dimension dimension, int proposedFractionalDigits,
            UUID proposedBy, Instant createdAt) {
        this.id = Objects.requireNonNull(id);
        this.merchantId = Objects.requireNonNull(merchantId);
        this.originStoreId = Objects.requireNonNull(originStoreId);
        if (unitCode == null || !unitCode.matches("[A-Z][A-Z0-9_-]{0,15}")
                || dimension == null || proposedFractionalDigits < 0
                || proposedFractionalDigits > 6) {
            throw new IllegalArgumentException("Invalid unverified unit proposal");
        }
        this.unitCode = unitCode;
        this.dimension = dimension;
        this.proposedFractionalDigits = proposedFractionalDigits;
        this.proposedBy = Objects.requireNonNull(proposedBy);
        this.createdAt = Objects.requireNonNull(createdAt);
        this.status = Status.PROPOSED_UNVERIFIED;
    }

    public UUID getId() { return id; }
    public UUID getMerchantId() { return merchantId; }
    public UUID getOriginStoreId() { return originStoreId; }
    public String getUnitCode() { return unitCode; }
    public Dimension getDimension() { return dimension; }
    public int getProposedFractionalDigits() { return proposedFractionalDigits; }
    public UUID getProposedBy() { return proposedBy; }
    public Status getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
}
