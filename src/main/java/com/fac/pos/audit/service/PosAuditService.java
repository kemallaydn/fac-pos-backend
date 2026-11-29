package com.fac.pos.audit.service;

import com.fac.pos.audit.entity.PosAuditEvent;
import com.fac.pos.audit.repository.PosAuditEventRepository;
import java.time.Clock;
import java.util.UUID;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

@Service
public class PosAuditService {
    private static final Pattern ACTION_CODE = Pattern.compile("[A-Z][A-Z0-9_]{0,47}");
    private static final Pattern APPROVAL_TICKET =
        Pattern.compile("[A-Za-z0-9][A-Za-z0-9._:/-]{0,127}");
    private static final Set<String> ACTIONS_WITH_APPROVAL_TICKET =
        Set.of("OWNER_BOOTSTRAPPED", "OPERATOR_PROVISIONED");
    private final PosAuditEventRepository events;
    private final Clock clock;

    public PosAuditService(PosAuditEventRepository events) {
        this.events = events;
        this.clock = Clock.systemUTC();
    }

    /** Call from the same transaction as the business mutation; failures roll it back. */
    public void record(UUID merchantId, UUID storeId, UUID terminalId, UUID actorUserId,
            String action, UUID subjectId, String approvalReference) {
        // Audit actions are internal programmatic codes, not raw HTTP/provider text.
        // Reject unsafe data before it is saved; never echo rejected input in an error.
        if (action == null || !ACTION_CODE.matcher(action).matches()) {
            throw new IllegalArgumentException("Invalid audit action code");
        }
        if (approvalReference != null && !validApprovalTicket(action, approvalReference)) {
            throw new IllegalArgumentException("Invalid audit approval tracking reference");
        }
        events.save(new PosAuditEvent(UUID.randomUUID(), merchantId, storeId, terminalId,
            actorUserId, action, subjectId, approvalReference, clock.instant()));
    }

    /**
     * Tracking references are not identity proofs or secrets. This syntactic
     * fence cannot detect every secret; callers must supply approved non-PII IDs.
     */
    private static boolean validApprovalTicket(String action, String reference) {
        if (!ACTIONS_WITH_APPROVAL_TICKET.contains(action)
                || !APPROVAL_TICKET.matcher(reference).matches()
                || reference.contains("://")
                || reference.regionMatches(true, 0, "Bearer", 0, 6)
                || reference.regionMatches(true, 0, "Basic", 0, 5)
                || reference.regionMatches(true, 0, "eyJ", 0, 3)
                || reference.matches("[0-9]{11,}")) {
            return false;
        }
        return true;
    }
}
