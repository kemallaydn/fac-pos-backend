package com.fac.pos.synchronization.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** A recorded need for independent reconciliation, NOT a payment result. */
@Entity
@Table(name = "pos_sale_reconciliation_cases")
public class SaleReconciliationCase {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;
    @Column(name = "merchant_id", nullable = false, updatable = false)
    private UUID merchantId;
    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;
    @Column(name = "terminal_id", nullable = false, updatable = false)
    private UUID terminalId;
    @Column(name = "sale_key_id", nullable = false, updatable = false)
    private UUID saleKeyId;
    @Column(name = "opened_by_user_id", nullable = false, updatable = false)
    private UUID openedByUserId;
    @Enumerated(EnumType.STRING)
    @Column(name = "reason_code", nullable = false, length = 32, updatable = false)
    private Reason reason;
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 24)
    private Status status;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected SaleReconciliationCase() {}

    public enum Reason {
        PAYMENT_UNCERTAIN, TMS_UNCERTAIN, TMS_REJECTED, LOCAL_ACK_LOST, DEVICE_RECOVERY,
        RECEIPT_UNCERTAIN, RECEIPT_REJECTED, SYNC_UNCERTAIN, SYNC_REJECTED
    }
    public enum Status { OPEN }

    public UUID getId() { return id; }
    public UUID getMerchantId() { return merchantId; }
    public UUID getStoreId() { return storeId; }
    public UUID getTerminalId() { return terminalId; }
    public UUID getSaleKeyId() { return saleKeyId; }
    public UUID getOpenedByUserId() { return openedByUserId; }
    public Reason getReason() { return reason; }
    public Status getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
}
