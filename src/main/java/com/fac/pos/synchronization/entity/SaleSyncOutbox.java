package com.fac.pos.synchronization.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Durable, minimal metadata-only event. There is NO worker or publisher. */
@Entity
@Table(name = "pos_sale_sync_outbox")
public class SaleSyncOutbox {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;
    @Column(name = "merchant_id", nullable = false, updatable = false)
    private UUID merchantId;
    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;
    @Column(name = "terminal_id", nullable = false, updatable = false)
    private UUID terminalId;
    @Column(name = "reconciliation_case_id", nullable = false, updatable = false)
    private UUID reconciliationCaseId;
    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, updatable = false, length = 48)
    private EventType eventType;
    @Enumerated(EnumType.STRING)
    @Column(name = "delivery_state", nullable = false, length = 24)
    private DeliveryState deliveryState;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected SaleSyncOutbox() {}
    public enum EventType { RECONCILIATION_REQUESTED }
    public enum DeliveryState { PENDING }

    public UUID getId() { return id; }
    public UUID getMerchantId() { return merchantId; }
    public UUID getStoreId() { return storeId; }
    public UUID getTerminalId() { return terminalId; }
    public UUID getReconciliationCaseId() { return reconciliationCaseId; }
    public EventType getEventType() { return eventType; }
    public DeliveryState getDeliveryState() { return deliveryState; }
    public Instant getCreatedAt() { return createdAt; }
}
