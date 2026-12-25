package com.fac.pos.authorization.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "pos_store_assignments", uniqueConstraints = @UniqueConstraint(
    name = "uk_pos_store_assignments", columnNames = {"merchant_id", "store_id", "user_id"}))
public class StoreAssignment {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "merchant_id", nullable = false, updatable = false)
    private UUID merchantId;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected StoreAssignment() {}

    public StoreAssignment(UUID id, UUID merchantId, UUID storeId, UUID userId, Instant now) {
        this.id = Objects.requireNonNull(id);
        this.merchantId = Objects.requireNonNull(merchantId);
        this.storeId = Objects.requireNonNull(storeId);
        this.userId = Objects.requireNonNull(userId);
        this.active = true;
        this.createdAt = Objects.requireNonNull(now);
        this.updatedAt = now;
    }

    public UUID getMerchantId() { return merchantId; }
    public boolean isActive() { return active; }
    public UUID getUserId() { return userId; }
    public UUID getStoreId() { return storeId; }
}
