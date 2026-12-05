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
 * Immutable operator-proposed merchant category. No approval, price/stock or
 * sale authority and no external ERP classification inferred from the code.
 */
@Entity
@Table(name = "pos_internal_category_proposals")
public class InternalCategoryProposal {
    public enum Status { PROPOSED_UNVERIFIED }

    @Id @Column(nullable = false, updatable = false)
    private UUID id;
    @Column(name = "merchant_id", nullable = false, updatable = false)
    private UUID merchantId;
    @Column(name = "origin_store_id", nullable = false, updatable = false)
    private UUID originStoreId;
    @Column(name = "category_code", length = 32, nullable = false, updatable = false)
    private String categoryCode;
    @Column(name = "display_name", length = 120, nullable = false, updatable = false)
    private String displayName;
    @Column(name = "proposed_by", nullable = false, updatable = false)
    private UUID proposedBy;
    @Enumerated(EnumType.STRING)
    @Column(length = 24, nullable = false, updatable = false)
    private Status status;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected InternalCategoryProposal() {}

    public InternalCategoryProposal(UUID id, UUID merchantId, UUID originStoreId,
            String categoryCode, String displayName, UUID proposedBy, Instant createdAt) {
        this.id = Objects.requireNonNull(id);
        this.merchantId = Objects.requireNonNull(merchantId);
        this.originStoreId = Objects.requireNonNull(originStoreId);
        if (categoryCode == null || !categoryCode.matches("[A-Z][A-Z0-9_-]{0,31}")
                || displayName == null || displayName.length() < 1
                || displayName.length() > 120 || displayName.isBlank()
                || !displayName.equals(displayName.strip())
                || displayName.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Invalid category proposal");
        }
        this.categoryCode = categoryCode;
        this.displayName = displayName;
        this.proposedBy = Objects.requireNonNull(proposedBy);
        this.createdAt = Objects.requireNonNull(createdAt);
        this.status = Status.PROPOSED_UNVERIFIED;
    }
    public UUID getId() { return id; }
    public UUID getMerchantId() { return merchantId; }
    public UUID getOriginStoreId() { return originStoreId; }
    public String getCategoryCode() { return categoryCode; }
    public String getDisplayName() { return displayName; }
    public UUID getProposedBy() { return proposedBy; }
    public Instant getCreatedAt() { return createdAt; }
    public Status getStatus() { return status; }
}
