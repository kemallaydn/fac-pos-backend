package com.fac.pos.integration.legacy;

import java.util.Map;

/**
 * Parses only observed legacy response conventions. Missing or unfamiliar data
 * fails closed to UNKNOWN, not SUCCESS/REJECTED. This class never initiates payment.
 */
public final class LegacyStatusInterpreter {
    public LegacyOutcome interpret(LegacyProtocol protocol, Map<String, ?> body) {
        if (protocol == null || body == null) return LegacyOutcome.UNKNOWN;
        return switch (protocol) {
            case LOGIN -> booleanStatus(field(body, "responseHeader", "status", "successful"));
            case PMS -> pmsStatus(field(body, "responseHeader", "errorCode"));
            case TMS -> tmsStatus(field(body, "responseHeader", "status", "code"));
            case PAYMENT_START -> booleanStatus(field(body, "responseHeader", "responseStatus", "successful"));
            case PAYMENT_STATUS -> paymentStatus(field(body, "processStatus"));
        };
    }

    private static Object field(Map<String, ?> root, String... path) {
        Object value = root;
        for (String key : path) {
            if (!(value instanceof Map<?, ?> current)) return null;
            value = current.get(key);
        }
        return value;
    }

    private static LegacyOutcome booleanStatus(Object value) {
        if (Boolean.TRUE.equals(value)) return LegacyOutcome.SUCCESS;
        if (Boolean.FALSE.equals(value)) return LegacyOutcome.REJECTED;
        return LegacyOutcome.UNKNOWN;
    }

    private static LegacyOutcome pmsStatus(Object value) {
        if (!(value instanceof String code) || code.isBlank()) return LegacyOutcome.UNKNOWN;
        // The legacy client rejects any non-SUCCESSFUL errorCode, but the
        // domain meaning of other provider codes is undocumented.
        // We cannot assert whether an operation actually failed.
        return "SUCCESSFUL".equals(code) ? LegacyOutcome.SUCCESS : LegacyOutcome.UNKNOWN;
    }

    private static LegacyOutcome tmsStatus(Object value) {
        if (!(value instanceof String code)) return LegacyOutcome.UNKNOWN;
        return switch (code) {
            case "TMS_0000", "TMS-0000" -> LegacyOutcome.SUCCESS;
            // TMS_0001 may be synthesized by the legacy client when its
            // provider response has the literal code "null"; not evidence
            // that the provider definitively rejected the transaction.
            case "TMS_0001" -> LegacyOutcome.UNKNOWN;
            default -> LegacyOutcome.UNKNOWN;
        };
    }

    private static LegacyOutcome paymentStatus(Object value) {
        if (!(value instanceof String status)) return LegacyOutcome.UNKNOWN;
        return switch (status) {
            case "SUCCESSFUL" -> LegacyOutcome.SUCCESS;
            case "FAILED" -> LegacyOutcome.REJECTED;
            case "PENDING" -> LegacyOutcome.PENDING;
            default -> LegacyOutcome.UNKNOWN;
        };
    }
}
