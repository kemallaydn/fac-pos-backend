package com.fac.pos.audit.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "pos_audit_events")
public class PosAuditEvent {
    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "merchant_id", nullable = false, updatable = false)
    private UUID merchantId;

    @Column(name = "store_id", updatable = false)
    private UUID storeId;

    @Column(name = "terminal_id", updatable = false)
    private UUID terminalId;

    @Column(name = "actor_user_id", updatable = false)
    private UUID actorUserId;

    @Column(nullable = false, length = 48, updatable = false)
    private String action;

    @Column(name = "subject_id", nullable = false, updatable = false)
    private UUID subjectId;

    @Column(name = "approval_reference", length = 128, updatable = false)
    private String approvalReference;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected PosAuditEvent() {}

    public PosAuditEvent(UUID id, UUID merchantId, UUID storeId, UUID terminalId,
            UUID actorUserId, String action, UUID subjectId, String approvalReference, Instant createdAt) {
        this.id = Objects.requireNonNull(id);
        this.merchantId = Objects.requireNonNull(merchantId);
        this.storeId = storeId;
        this.terminalId = terminalId;
        this.actorUserId = actorUserId;
        this.action = Objects.requireNonNull(action);
        this.subjectId = Objects.requireNonNull(subjectId);
        this.approvalReference = approvalReference;
        this.createdAt = Objects.requireNonNull(createdAt);
    }

    public UUID getId() { return id; }
    public UUID getMerchantId() { return merchantId; }
    public UUID getStoreId() { return storeId; }
    public UUID getTerminalId() { return terminalId; }
    public UUID getActorUserId() { return actorUserId; }
    public String getAction() { return action; }
    public UUID getSubjectId() { return subjectId; }
    public String getApprovalReference() { return approvalReference; }
    public Instant getCreatedAt() { return createdAt; }
}
