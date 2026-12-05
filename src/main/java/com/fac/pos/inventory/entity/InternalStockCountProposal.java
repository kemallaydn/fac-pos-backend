package com.fac.pos.inventory.entity;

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
 * Append-only, store-scoped count observation. Neither a stock balance nor an
 * approved quantity/unit. Observations never authorize a sale or reservation.
 */
@Entity
@Table(name = "pos_internal_stock_count_proposals")
public class InternalStockCountProposal {
    public enum Status { PROPOSED_UNVERIFIED }
    public static final long MAX_QUANTITY_ATOMS = 1_000_000_000_000L;

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "merchant_id", nullable = false, updatable = false)
    private UUID merchantId;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    @Column(name = "product_id", nullable = false, updatable = false)
    private UUID productId;

    @Column(name = "unit_proposal_id", nullable = false, updatable = false)
    private UUID unitProposalId;

    @Column(name = "quantity_atoms", nullable = false, updatable = false)
    private long quantityAtoms;

    @Column(name = "observed_by", nullable = false, updatable = false)
    private UUID observedBy;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24, updatable = false)
    private Status status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected InternalStockCountProposal() {}

    public InternalStockCountProposal(UUID id, UUID merchantId, UUID storeId,
            UUID productId, UUID unitProposalId, long quantityAtoms,
            UUID observedBy, Instant createdAt) {
        this.id = Objects.requireNonNull(id);
        this.merchantId = Objects.requireNonNull(merchantId);
        this.storeId = Objects.requireNonNull(storeId);
        this.productId = Objects.requireNonNull(productId);
        this.unitProposalId = Objects.requireNonNull(unitProposalId);
        if (quantityAtoms < 0 || quantityAtoms > MAX_QUANTITY_ATOMS) {
            throw new IllegalArgumentException("Invalid unverified stock count atoms");
        }
        this.quantityAtoms = quantityAtoms;
        this.observedBy = Objects.requireNonNull(observedBy);
        this.createdAt = Objects.requireNonNull(createdAt);
        this.status = Status.PROPOSED_UNVERIFIED;
    }

    public UUID getId() { return id; }
    public UUID getMerchantId() { return merchantId; }
    public UUID getStoreId() { return storeId; }
    public UUID getProductId() { return productId; }
    public UUID getUnitProposalId() { return unitProposalId; }
    public long getQuantityAtoms() { return quantityAtoms; }
    public UUID getObservedBy() { return observedBy; }
    public Status getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
}
