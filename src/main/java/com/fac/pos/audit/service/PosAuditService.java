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
    // Closed vocabulary: each code is a reviewed fixed producer literal.
    // Adding a business action requires a source change, not user/provider text.
    private static final Set<String> ACTION_CODES = Set.of(
        "OWNER_BOOTSTRAPPED",
        "OPERATOR_PROVISIONED",
        "MEMBERSHIP_GRANTED",
        "MEMBERSHIP_ROLE_CHANGED",
        "MEMBERSHIP_DEACTIVATED",
        "STORE_ASSIGNED",
        "TERMINAL_REGISTERED",
        "TERMINAL_SUSPENDED",
        "TERMINAL_REVOKED",
        "TERMINAL_ACTIVATED",
        "DEVICE_KEY_ADMITTED",
        "DEVICE_KEY_REVOKED",
        "DEVICE_PROOF_ISSUED",
        "DEVICE_PROOF_VERIFIED",
        "INTERNAL_PRICE_DRAFT_CREATED",
        "INTERNAL_PRICE_DRAFT_REVISED",
        "INTERNAL_CATALOG_PRODUCT_CREATED",
        "INTERNAL_CATALOG_PRODUCT_UPDATED",
        "INTERNAL_CATALOG_BARCODE_ADDED",
        "INTERNAL_CATALOG_PRODUCT_DISABLED",
        "PROVIDER_REFERENCE_REWRAPPED_V2",
        "SALE_RECONCILIATION_OPENED",
        "INTERNAL_PRICE_EVIDENCE_ENCRYPTED",
        "INTERNAL_UNIT_DEFINITION_PROPOSED",
        "INTERNAL_PRICE_REVIEW_PROPOSED",
        "INTERNAL_PRICE_EVIDENCE_SUBMITTED",
        "INTERNAL_CATEGORY_REVIEW_RECORDED",
        "INTERNAL_CATEGORY_PROPOSED",
        "INTERNAL_PRODUCT_CATEGORY_PROPOSED",
        "PROVIDER_REFERENCE_ATTESTED",
        "PROVIDER_REFERENCE_VAULTED",
        "INTERNAL_PRICE_INTEGRITY_CHECKED",
        "INTERNAL_UNIT_CONVERSION_PROPOSED",
        "INTERNAL_STOCK_COUNT_PROPOSED"
    );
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
        if (action == null || !ACTION_CODES.contains(action)) {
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
