package com.fac.pos.user.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "pos_users", uniqueConstraints = @UniqueConstraint(
    name = "uk_pos_users_identity", columnNames = "identity_id"))
public class PosUser {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "identity_id", nullable = false, length = 64, updatable = false)
    private String identityId;

    @Column(name = "display_name", nullable = false, length = 160)
    private String displayName;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected PosUser() {}

    public PosUser(UUID id, String identityId, String displayName, Instant now) {
        this.id = Objects.requireNonNull(id);
        this.identityId = Objects.requireNonNull(identityId);
        this.displayName = Objects.requireNonNull(displayName);
        this.active = true;
        this.createdAt = Objects.requireNonNull(now);
        this.updatedAt = now;
    }

    public UUID getId() { return id; }
    public String getIdentityId() { return identityId; }
    public String getDisplayName() { return displayName; }
    public boolean isActive() { return active; }
}
