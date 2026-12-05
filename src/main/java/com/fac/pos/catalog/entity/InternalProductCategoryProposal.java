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

/** Append-only proposed product-category association, not a sellable tag. */
@Entity
@Table(name = "pos_internal_product_category_proposals")
public class InternalProductCategoryProposal {
    public enum Status { PROPOSED_UNVERIFIED }

    @Id @Column(nullable = false, updatable = false)
    private UUID id;
    @Column(name = "merchant_id", nullable = false, updatable = false)
    private UUID merchantId;
    @Column(name = "origin_store_id", nullable = false, updatable = false)
    private UUID originStoreId;
    @Column(name = "product_id", nullable = false, updatable = false)
    private UUID productId;
    @Column(name = "category_id", nullable = false, updatable = false)
    private UUID categoryId;
    @Column(name = "proposed_by", nullable = false, updatable = false)
    private UUID proposedBy;
    @Enumerated(EnumType.STRING)
    @Column(length = 24, nullable = false, updatable = false)
    private Status status;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected InternalProductCategoryProposal() {}

    public InternalProductCategoryProposal(UUID id, UUID merchantId, UUID originStoreId,
            UUID productId, UUID categoryId, UUID proposedBy, Instant createdAt) {
        this.id = Objects.requireNonNull(id);
        this.merchantId = Objects.requireNonNull(merchantId);
        this.originStoreId = Objects.requireNonNull(originStoreId);
        this.productId = Objects.requireNonNull(productId);
        this.categoryId = Objects.requireNonNull(categoryId);
        this.proposedBy = Objects.requireNonNull(proposedBy);
        this.createdAt = Objects.requireNonNull(createdAt);
        this.status = Status.PROPOSED_UNVERIFIED;
    }
    public UUID getId() { return id; }
    public UUID getMerchantId() { return merchantId; }
    public UUID getOriginStoreId() { return originStoreId; }
    public UUID getProductId() { return productId; }
    public UUID getCategoryId() { return categoryId; }
    public UUID getProposedBy() { return proposedBy; }
    public Instant getCreatedAt() { return createdAt; }
    public Status getStatus() { return status; }
}
