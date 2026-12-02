package com.fac.pos.pricing.entity;

import com.fac.pos.pricing.model.QuoteAmountCalculator.TaxRounding;
import com.fac.pos.pricing.model.QuoteAmountCalculator.TaxTreatment;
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
 * Append-only review material, not an approved tax rule, unit or sellable price.
 * No mutation, activation, publication, checkout or quote method exists.
 */
@Entity
@Table(name = "pos_internal_price_review_proposals")
public class InternalPriceReviewProposal {
    public enum State { PROPOSED }

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "merchant_id", nullable = false, updatable = false)
    private UUID merchantId;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    @Column(name = "draft_id", nullable = false, updatable = false)
    private UUID draftId;

    @Column(name = "draft_version", nullable = false, updatable = false)
    private long draftVersion;

    @Column(name = "unit_price_minor", nullable = false, updatable = false)
    private long unitPriceMinor;

    @Column(name = "currency_code", length = 3, nullable = false, updatable = false)
    private String currencyCode;

    @Column(name = "minor_digits", nullable = false, updatable = false)
    private int minorDigits;

    @Column(name = "unit_code", length = 16, nullable = false, updatable = false)
    private String unitCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "tax_treatment", length = 12, nullable = false, updatable = false)
    private TaxTreatment taxTreatment;

    @Enumerated(EnumType.STRING)
    @Column(name = "tax_rounding", length = 12, nullable = false, updatable = false)
    private TaxRounding taxRounding;

    @Column(name = "tax_basis_points", nullable = false, updatable = false)
    private int taxBasisPoints;

    @Column(name = "proposed_valid_from", nullable = false, updatable = false)
    private Instant proposedValidFrom;

    @Column(name = "proposed_valid_until", nullable = false, updatable = false)
    private Instant proposedValidUntil;

    @Enumerated(EnumType.STRING)
    @Column(name = "state", length = 12, nullable = false, updatable = false)
    private State state;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected InternalPriceReviewProposal() {}

    public InternalPriceReviewProposal(UUID id, UUID merchantId, UUID storeId, UUID draftId,
            long draftVersion, long unitPriceMinor, String currencyCode, int minorDigits,
            String unitCode, TaxTreatment taxTreatment, TaxRounding taxRounding,
            int taxBasisPoints, Instant proposedValidFrom, Instant proposedValidUntil,
            Instant createdAt) {
        this.id = Objects.requireNonNull(id);
        this.merchantId = Objects.requireNonNull(merchantId);
        this.storeId = Objects.requireNonNull(storeId);
        this.draftId = Objects.requireNonNull(draftId);
        if (draftVersion < 0 || unitPriceMinor <= 0 || currencyCode == null
                || !currencyCode.matches("[A-Z]{3}") || minorDigits < 0 || minorDigits > 3
                || unitCode == null || !unitCode.matches("[A-Z][A-Z0-9_]{0,15}")
                || taxBasisPoints < 0 || taxBasisPoints > 10_000) {
            throw new IllegalArgumentException("Invalid unapproved review snapshot");
        }
        this.draftVersion = draftVersion;
        this.unitPriceMinor = unitPriceMinor;
        this.currencyCode = currencyCode;
        this.minorDigits = minorDigits;
        this.unitCode = unitCode;
        this.taxTreatment = Objects.requireNonNull(taxTreatment);
        this.taxRounding = Objects.requireNonNull(taxRounding);
        this.taxBasisPoints = taxBasisPoints;
        this.proposedValidFrom = Objects.requireNonNull(proposedValidFrom);
        this.proposedValidUntil = Objects.requireNonNull(proposedValidUntil);
        if (!proposedValidUntil.isAfter(proposedValidFrom)) {
            throw new IllegalArgumentException("Invalid proposed validity interval");
        }
        this.state = State.PROPOSED;
        this.createdAt = Objects.requireNonNull(createdAt);
    }

    public UUID getId() { return id; }
    public UUID getMerchantId() { return merchantId; }
    public UUID getStoreId() { return storeId; }
    public UUID getDraftId() { return draftId; }
    public long getDraftVersion() { return draftVersion; }
    public long getUnitPriceMinor() { return unitPriceMinor; }
    public String getCurrencyCode() { return currencyCode; }
    public int getMinorDigits() { return minorDigits; }
    public String getUnitCode() { return unitCode; }
    public TaxTreatment getTaxTreatment() { return taxTreatment; }
    public TaxRounding getTaxRounding() { return taxRounding; }
    public int getTaxBasisPoints() { return taxBasisPoints; }
    public Instant getProposedValidFrom() { return proposedValidFrom; }
    public Instant getProposedValidUntil() { return proposedValidUntil; }
    public State getState() { return state; }
}
