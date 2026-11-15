package com.fac.pos.sales.entity;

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
 * Only a durable idempotency reservation; NEVER proof of payment, TMS recording
 * or fiscal receipt issuance. The original transaction identifier and digest
 * must remain immutable to prevent a conflicting retry from being accepted.
 */
@Entity
@Table(name = "pos_sale_idempotency_keys")
public class SaleIdempotencyKey {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "merchant_id", nullable = false, updatable = false)
    private UUID merchantId;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    @Column(name = "terminal_id", nullable = false, updatable = false)
    private UUID terminalId;

    @Column(name = "client_transaction_id", nullable = false, updatable = false)
    private UUID clientTransactionId;

    @Column(name = "payload_sha256", nullable = false, updatable = false, length = 64)
    private String payloadSha256;

    @Column(name = "created_by_user_id", nullable = false, updatable = false)
    private UUID createdByUserId;

    @Enumerated(EnumType.STRING)
    @Column(name = "state", nullable = false, length = 32)
    private SaleReservationState state;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected SaleIdempotencyKey() {}

    public UUID getId() { return id; }
    public UUID getMerchantId() { return merchantId; }
    public UUID getStoreId() { return storeId; }
    public UUID getTerminalId() { return terminalId; }
    public UUID getClientTransactionId() { return clientTransactionId; }
    public String getPayloadSha256() { return payloadSha256; }
    public UUID getCreatedByUserId() { return createdByUserId; }
    public SaleReservationState getState() { return state; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
