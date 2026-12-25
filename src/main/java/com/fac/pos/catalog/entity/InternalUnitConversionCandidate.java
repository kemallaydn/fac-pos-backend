package com.fac.pos.catalog.entity;

import com.fac.pos.catalog.service.UnverifiedUnitRatio;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Immutable merchant-scoped candidate; no conversion authority. */
@Entity
@Table(name = "pos_internal_unit_conversion_candidates")
public class InternalUnitConversionCandidate {
    public enum Status { PROPOSED_UNVERIFIED }

    @Id @Column(nullable = false, updatable = false)
    private UUID id;
    @Column(name = "merchant_id", nullable = false, updatable = false)
    private UUID merchantId;
    @Column(name = "origin_store_id", nullable = false, updatable = false)
    private UUID originStoreId;
    @Column(name = "lower_unit_id", nullable = false, updatable = false)
    private UUID lowerUnitId;
    @Column(name = "upper_unit_id", nullable = false, updatable = false)
    private UUID upperUnitId;
    @Column(name = "numerator", nullable = false, updatable = false)
    private long numerator;
    @Column(name = "denominator", nullable = false, updatable = false)
    private long denominator;
    @Column(name = "proposed_by", nullable = false, updatable = false)
    private UUID proposedBy;
    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 24, nullable = false, updatable = false)
    private Status status;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected InternalUnitConversionCandidate() {}

    public InternalUnitConversionCandidate(UUID id, UUID merchantId, UUID originStoreId,
            UUID lowerUnitId, UUID upperUnitId, UnverifiedUnitRatio ratio,
            UUID proposedBy, Instant createdAt) {
        this.id = Objects.requireNonNull(id);
        this.merchantId = Objects.requireNonNull(merchantId);
        this.originStoreId = Objects.requireNonNull(originStoreId);
        this.lowerUnitId = Objects.requireNonNull(lowerUnitId);
        this.upperUnitId = Objects.requireNonNull(upperUnitId);
        if (comparePostgresUuid(lowerUnitId, upperUnitId) >= 0) {
            throw new IllegalArgumentException("Unit identities must be strictly ordered");
        }
        this.numerator = Objects.requireNonNull(ratio).numerator();
        this.denominator = ratio.denominator();
        this.proposedBy = Objects.requireNonNull(proposedBy);
        this.createdAt = Objects.requireNonNull(createdAt);
        this.status = Status.PROPOSED_UNVERIFIED;
    }

    private static int comparePostgresUuid(UUID left, UUID right) {
        int most = Long.compareUnsigned(left.getMostSignificantBits(), right.getMostSignificantBits());
        return most != 0 ? most : Long.compareUnsigned(
            left.getLeastSignificantBits(), right.getLeastSignificantBits());
    }

    public UUID getId() { return id; }
    public UUID getMerchantId() { return merchantId; }
    public UUID getOriginStoreId() { return originStoreId; }
    public UUID getLowerUnitId() { return lowerUnitId; }
    public UUID getUpperUnitId() { return upperUnitId; }
    public long getNumerator() { return numerator; }
    public long getDenominator() { return denominator; }
    public Status getStatus() { return status; }
    public UUID getProposedBy() { return proposedBy; }
}
