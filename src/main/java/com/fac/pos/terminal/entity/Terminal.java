package com.fac.pos.terminal.entity;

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
@Table(name = "pos_terminals", uniqueConstraints = @UniqueConstraint(
    name = "uk_pos_terminals_store_code", columnNames = {"merchant_id", "store_id", "code"}))
public class Terminal {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "merchant_id", nullable = false, updatable = false)
    private UUID merchantId;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    @Column(name = "code", nullable = false, length = 40)
    private String code;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private TerminalStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Terminal() {}

    public Terminal(UUID id, UUID merchantId, UUID storeId, String code, Instant now) {
        this.id = Objects.requireNonNull(id);
        this.merchantId = Objects.requireNonNull(merchantId);
        this.storeId = Objects.requireNonNull(storeId);
        this.code = Objects.requireNonNull(code);
        this.status = TerminalStatus.PENDING;
        this.createdAt = Objects.requireNonNull(now);
        this.updatedAt = now;
    }

    /**
     * Internal state transition. The caller MUST be TerminalActivationService
     * after verified proof + trusted key + provider receipt. Not an HTTP API.
     */
    public void activateAfterVerifiedEnrollment(Instant now) {
        if (status != TerminalStatus.PENDING) {
            throw new IllegalStateException("Only PENDING terminal may be activated");
        }
        this.status = TerminalStatus.ACTIVE;
        this.updatedAt = Objects.requireNonNull(now);
    }

    public void suspend(Instant now) {
        if (status != TerminalStatus.ACTIVE) {
            throw new IllegalStateException("Only active terminals can be suspended");
        }
        this.status = TerminalStatus.SUSPENDED;
        this.updatedAt = Objects.requireNonNull(now);
    }

    public void revoke(Instant now) {
        if (status == TerminalStatus.REVOKED) {
            throw new IllegalStateException("Terminal already revoked");
        }
        this.status = TerminalStatus.REVOKED;
        this.updatedAt = Objects.requireNonNull(now);
    }

    public UUID getId() { return id; }
    public UUID getMerchantId() { return merchantId; }
    public UUID getStoreId() { return storeId; }
    public String getCode() { return code; }
    public TerminalStatus getStatus() { return status; }
}
