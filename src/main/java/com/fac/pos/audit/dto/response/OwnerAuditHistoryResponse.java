package com.fac.pos.audit.dto.response;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Deliberately omits raw approvalReference and all provider/financial metadata. */
public record OwnerAuditHistoryResponse(UUID merchantId, List<Entry> events,
        Instant nextBeforeAt, UUID nextBeforeId) {
    public OwnerAuditHistoryResponse {
        events = List.copyOf(events);
    }

    public record Entry(UUID eventId, String action, Instant occurredAt,
            UUID actorUserId, UUID subjectId, UUID storeId, UUID terminalId) {}
}
