package com.fac.pos.audit.service;

import com.fac.pos.audit.entity.PosAuditEvent;
import com.fac.pos.audit.repository.PosAuditEventRepository;
import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class PosAuditService {
    private final PosAuditEventRepository events;
    private final Clock clock;

    public PosAuditService(PosAuditEventRepository events) {
        this(events, Clock.systemUTC());
    }

    PosAuditService(PosAuditEventRepository events, Clock clock) {
        this.events = events;
        this.clock = clock;
    }

    /** Call from the same transaction as the business mutation; failures roll it back. */
    public void record(UUID merchantId, UUID storeId, UUID terminalId, UUID actorUserId,
            String action, UUID subjectId, String approvalReference) {
        events.save(new PosAuditEvent(UUID.randomUUID(), merchantId, storeId, terminalId,
            actorUserId, action, subjectId, approvalReference, clock.instant()));
    }
}
