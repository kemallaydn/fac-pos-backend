package com.fac.pos.integration.legacy;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import org.junit.jupiter.api.Test;

class LegacyStatusInterpreterTest {
    private final LegacyStatusInterpreter interpreter = new LegacyStatusInterpreter();

    @Test
    void parsesLoginStatusWithoutCoercingStringToBoolean() {
        assertEquals(LegacyOutcome.SUCCESS, interpreter.interpret(LegacyProtocol.LOGIN,
            Map.of("responseHeader", Map.of("status", Map.of("successful", true)))));
        assertEquals(LegacyOutcome.REJECTED, interpreter.interpret(LegacyProtocol.LOGIN,
            Map.of("responseHeader", Map.of("status", Map.of("successful", false)))));
        assertEquals(LegacyOutcome.UNKNOWN, interpreter.interpret(LegacyProtocol.LOGIN,
            Map.of("responseHeader", Map.of("status", Map.of("successful", "true")))));
    }

    @Test
    void understandsPmsSuccessfulCodeButNotMissingHeader() {
        assertEquals(LegacyOutcome.SUCCESS, interpreter.interpret(LegacyProtocol.PMS,
            Map.of("responseHeader", Map.of("errorCode", "SUCCESSFUL"))));
        assertEquals(LegacyOutcome.UNKNOWN, interpreter.interpret(LegacyProtocol.PMS,
            Map.of("responseHeader", Map.of("errorCode", "ITEM_NOT_FOUND"))));
        assertEquals(LegacyOutcome.UNKNOWN, interpreter.interpret(LegacyProtocol.PMS,
            Map.of("responseHeader", Map.of("errorCode", "SOME_NEW_VENDOR_CODE"))));
        assertEquals(LegacyOutcome.UNKNOWN, interpreter.interpret(LegacyProtocol.PMS, Map.of()));
    }

    @Test
    void tmsAcceptsBothObservedSuccessCodeSpellings() {
        assertEquals(LegacyOutcome.SUCCESS, interpreter.interpret(LegacyProtocol.TMS,
            Map.of("responseHeader", Map.of("status", Map.of("code", "TMS_0000")))));
        assertEquals(LegacyOutcome.SUCCESS, interpreter.interpret(LegacyProtocol.TMS,
            Map.of("responseHeader", Map.of("status", Map.of("code", "TMS-0000")))));
        assertEquals(LegacyOutcome.REJECTED, interpreter.interpret(LegacyProtocol.TMS,
            Map.of("responseHeader", Map.of("status", Map.of("code", "TMS_0001")))));
        assertEquals(LegacyOutcome.UNKNOWN, interpreter.interpret(LegacyProtocol.TMS,
            Map.of("responseHeader", Map.of("status", Map.of("code", "null")))));
    }

    @Test
    void paymentStartAndPaymentStatusUseDifferentEnvelopes() {
        assertEquals(LegacyOutcome.SUCCESS, interpreter.interpret(LegacyProtocol.PAYMENT_START,
            Map.of("responseHeader", Map.of("responseStatus", Map.of("successful", true)))));
        assertEquals(LegacyOutcome.SUCCESS, interpreter.interpret(LegacyProtocol.PAYMENT_STATUS,
            Map.of("processStatus", "SUCCESSFUL")));
        assertEquals(LegacyOutcome.REJECTED, interpreter.interpret(LegacyProtocol.PAYMENT_STATUS,
            Map.of("processStatus", "FAILED")));
        assertEquals(LegacyOutcome.PENDING, interpreter.interpret(LegacyProtocol.PAYMENT_STATUS,
            Map.of("processStatus", "PENDING")));
        assertEquals(LegacyOutcome.UNKNOWN, interpreter.interpret(LegacyProtocol.PAYMENT_STATUS,
            Map.of("processStatus", "PROCESSING")));
    }

    @Test
    void missingUnrecognizedOrNullResponseRemainsUnknown() {
        assertEquals(LegacyOutcome.UNKNOWN, interpreter.interpret(null, Map.of()));
        assertEquals(LegacyOutcome.UNKNOWN, interpreter.interpret(LegacyProtocol.PAYMENT_STATUS, null));
        assertEquals(LegacyOutcome.UNKNOWN, interpreter.interpret(LegacyProtocol.PAYMENT_STATUS,
            Map.of("responseHeader", Map.of("status", Map.of("successful", true)))));
        assertEquals(LegacyOutcome.UNKNOWN, interpreter.interpret(LegacyProtocol.TMS,
            Map.of("responseHeader", "unexpected-response-type")));
    }
}
