package com.fac.pos.terminal.entity;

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
 * Persistent remote-credential revocation obligation.
 * No ACK method yet: provider contract and signed callback are not available.
 */
@Entity
@Table(name = "pos_terminal_credential_revocations")
public class TerminalCredentialRevocation {
    public enum Status { PENDING, ACKNOWLEDGED }

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "merchant_id", nullable = false, updatable = false)
    private UUID merchantId;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    @Column(name = "terminal_id", nullable = false, updatable = false)
    private UUID terminalId;

    @Column(name = "requested_by_user_id", nullable = false, updatable = false)
    private UUID requestedByUserId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status;

    @Column(name = "requested_at", nullable = false, updatable = false)
    private Instant requestedAt;

    @Column(name = "acknowledged_at")
    private Instant acknowledgedAt;

    protected TerminalCredentialRevocation() {}

    public TerminalCredentialRevocation(UUID id, UUID merchantId, UUID storeId,
            UUID terminalId, UUID requestedByUserId, Instant requestedAt) {
        this.id = Objects.requireNonNull(id);
        this.merchantId = Objects.requireNonNull(merchantId);
        this.storeId = Objects.requireNonNull(storeId);
        this.terminalId = Objects.requireNonNull(terminalId);
        this.requestedByUserId = Objects.requireNonNull(requestedByUserId);
        this.requestedAt = Objects.requireNonNull(requestedAt);
        this.status = Status.PENDING;
    }

    public UUID getId() { return id; }
    public UUID getMerchantId() { return merchantId; }
    public UUID getStoreId() { return storeId; }
    public UUID getTerminalId() { return terminalId; }
    public UUID getRequestedByUserId() { return requestedByUserId; }
    public Status getStatus() { return status; }
    public Instant getRequestedAt() { return requestedAt; }
    public Instant getAcknowledgedAt() { return acknowledgedAt; }
}
