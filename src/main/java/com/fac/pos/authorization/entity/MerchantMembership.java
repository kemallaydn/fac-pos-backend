package com.fac.pos.authorization.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "pos_merchant_memberships", uniqueConstraints = @UniqueConstraint(
    name = "uk_pos_memberships_merchant_user", columnNames = {"merchant_id", "user_id"}))
public class MerchantMembership {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "merchant_id", nullable = false, updatable = false)
    private UUID merchantId;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 20)
    private MerchantRole role;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected MerchantMembership() {}

    public MerchantMembership(UUID id, UUID merchantId, UUID userId, MerchantRole role, Instant now) {
        this.id = Objects.requireNonNull(id);
        this.merchantId = Objects.requireNonNull(merchantId);
        this.userId = Objects.requireNonNull(userId);
        this.role = Objects.requireNonNull(role);
        this.active = true;
        this.createdAt = Objects.requireNonNull(now);
        this.updatedAt = now;
    }

    public void changeRole(MerchantRole newRole, Instant now) {
        if (!active) throw new IllegalStateException("Cannot change an inactive membership");
        this.role = Objects.requireNonNull(newRole);
        this.updatedAt = Objects.requireNonNull(now);
    }

    public void deactivate(Instant now) {
        if (!active) throw new IllegalStateException("Membership already inactive");
        this.active = false;
        this.updatedAt = Objects.requireNonNull(now);
    }

    public UUID getId() { return id; }
    public MerchantRole getRole() { return role; }
    public UUID getMerchantId() { return merchantId; }
    public UUID getUserId() { return userId; }
    public boolean isActive() { return active; }
}
