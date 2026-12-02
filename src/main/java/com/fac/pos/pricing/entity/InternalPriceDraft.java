package com.fac.pos.pricing.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Administrative DRAFT ONLY. Never a current price or checkout authority. */
@Entity
@Table(name = "pos_internal_price_drafts", uniqueConstraints = {
    @UniqueConstraint(name = "uk_internal_price_draft_scope",
        columnNames = {"merchant_id", "store_id", "product_id", "currency_code"})
})
public class InternalPriceDraft {
    public enum State { DRAFT }

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "merchant_id", nullable = false, updatable = false)
    private UUID merchantId;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    @Column(name = "product_id", nullable = false, updatable = false)
    private UUID productId;

    @Column(name = "currency_code", nullable = false, length = 3, updatable = false)
    private String currencyCode;

    @Column(name = "minor_digits", nullable = false, updatable = false)
    private int minorDigits;

    @Column(name = "unit_price_minor", nullable = false)
    private long unitPriceMinor;

    @Enumerated(EnumType.STRING)
    @Column(name = "state", nullable = false, length = 12, updatable = false)
    private State state;

    @Version
    @Column(name = "row_version", nullable = false)
    private Long rowVersion;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected InternalPriceDraft() {}

    public InternalPriceDraft(UUID id, UUID merchantId, UUID storeId, UUID productId,
            String currencyCode, int minorDigits, long unitPriceMinor, Instant now) {
        this.id = Objects.requireNonNull(id);
        this.merchantId = Objects.requireNonNull(merchantId);
        this.storeId = Objects.requireNonNull(storeId);
        this.productId = Objects.requireNonNull(productId);
        if (currencyCode == null || !currencyCode.matches("[A-Z]{3}")
                || minorDigits < 0 || minorDigits > 3 || unitPriceMinor <= 0) {
            throw new IllegalArgumentException("Invalid unapproved price draft");
        }
        this.currencyCode = currencyCode;
        this.minorDigits = minorDigits;
        this.unitPriceMinor = unitPriceMinor;
        this.state = State.DRAFT;
        this.createdAt = Objects.requireNonNull(now);
        this.updatedAt = now;
    }

    /** CAS is performed by JPA @Version when the enclosing transaction flushes. */
    public void revise(long nextUnitPriceMinor, Instant now) {
        if (state != State.DRAFT || nextUnitPriceMinor <= 0
                || nextUnitPriceMinor == unitPriceMinor) {
            throw new IllegalArgumentException("Invalid unchanged draft revision");
        }
        unitPriceMinor = nextUnitPriceMinor;
        updatedAt = Objects.requireNonNull(now);
    }

    public UUID getId() { return id; }
    public UUID getMerchantId() { return merchantId; }
    public UUID getStoreId() { return storeId; }
    public UUID getProductId() { return productId; }
    public String getCurrencyCode() { return currencyCode; }
    public int getMinorDigits() { return minorDigits; }
    public long getUnitPriceMinor() { return unitPriceMinor; }
    public State getState() { return state; }
    public Long getRowVersion() { return rowVersion; }
}
