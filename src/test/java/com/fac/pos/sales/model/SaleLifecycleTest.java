package com.fac.pos.sales.model;

import static com.fac.pos.sales.model.SaleLifecycle.Event.*;
import static com.fac.pos.sales.model.SaleLifecycle.Outcome.*;
import static com.fac.pos.sales.model.SaleLifecycle.Phase.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SaleLifecycleTest {
    private static SaleLifecycle step(SaleLifecycle.Event... events) {
        SaleLifecycle state = SaleLifecycle.initial();
        for (var event : events) state = state.advance(event);
        return state;
    }

    @Test
    void confirmedPaymentIsNotSaleReceiptOrSync() {
        var initial = SaleLifecycle.initial();
        var paid = initial.advance(START_PAYMENT).advance(VERIFIED_FULL_PAYMENT);
        assertEquals(NOT_STARTED, initial.payment());
        assertEquals(CONFIRMED, paid.payment());
        assertEquals(NOT_STARTED, paid.recording());
        assertEquals(AWAITING_RECORDING, paid.phase());
        assertThrows(IllegalStateException.class, () -> paid.advance(START_PAYMENT));
        assertThrows(IllegalStateException.class, () -> paid.advance(START_RECEIPT));
        assertThrows(IllegalStateException.class, () -> paid.advance(START_SYNC));
        var recorded = paid.advance(START_RECORDING).advance(VERIFIED_RECORDED);
        assertEquals(AWAITING_RECEIPT, recorded.phase());
        assertEquals(NOT_STARTED, recorded.receipt());
        var issued = recorded.advance(START_RECEIPT).advance(VERIFIED_RECEIPT_ISSUED);
        assertEquals(AWAITING_SYNC, issued.phase());
        var complete = issued.advance(START_SYNC).advance(VERIFIED_SYNCED);
        assertEquals(COMPLETE, complete.phase());
        for (var event : SaleLifecycle.Event.values()) {
            assertThrows(IllegalStateException.class, () -> complete.advance(event));
        }
    }

    @Test
    void timeoutNeverMeansDeclineOrPermitsAnotherCharge() {
        var unknown = step(START_PAYMENT, PAYMENT_UNKNOWN);
        assertEquals(UNKNOWN, unknown.payment());
        assertEquals(RECONCILIATION_REQUIRED, unknown.phase());
        for (var event : SaleLifecycle.Event.values()) {
            if (event != VERIFIED_FULL_PAYMENT && event != VERIFIED_PAYMENT_DECLINED) {
                assertThrows(IllegalStateException.class, () -> unknown.advance(event));
            }
        }
        assertEquals(AWAITING_RECORDING, unknown.advance(VERIFIED_FULL_PAYMENT).phase());
        var declined = unknown.advance(VERIFIED_PAYMENT_DECLINED);
        assertEquals(PAYMENT_DECLINED, declined.phase());
        assertThrows(IllegalStateException.class, () -> declined.advance(START_PAYMENT));
        assertThrows(IllegalStateException.class, () -> declined.advance(START_RECORDING));
    }

    @Test
    void ambiguousOrRejectedDownstreamOperationsDoNotErasePayment() {
        var unknownRecord = step(START_PAYMENT, VERIFIED_FULL_PAYMENT,
            START_RECORDING, RECORDING_UNKNOWN);
        assertEquals(RECONCILIATION_REQUIRED, unknownRecord.phase());
        assertThrows(IllegalStateException.class, () -> unknownRecord.advance(START_RECORDING));
        assertThrows(IllegalStateException.class, () -> unknownRecord.advance(START_RECEIPT));
        var rejectedRecord = unknownRecord.advance(VERIFIED_RECORDING_REJECTED);
        assertEquals(CONFIRMED, rejectedRecord.payment());
        assertEquals(RECONCILIATION_REQUIRED, rejectedRecord.phase());
        assertThrows(IllegalStateException.class, () -> rejectedRecord.advance(START_RECORDING));
        var receipt = unknownRecord.advance(VERIFIED_RECORDED)
            .advance(START_RECEIPT).advance(RECEIPT_UNKNOWN);
        assertEquals(RECONCILIATION_REQUIRED, receipt.phase());
        assertThrows(IllegalStateException.class, () -> receipt.advance(START_RECEIPT));
        var sync = receipt.advance(VERIFIED_RECEIPT_ISSUED).advance(START_SYNC).advance(SYNC_UNKNOWN);
        assertEquals(RECONCILIATION_REQUIRED, sync.phase());
        assertThrows(IllegalStateException.class, () -> sync.advance(START_SYNC));
        assertEquals(COMPLETE, sync.advance(VERIFIED_SYNCED).phase());
        assertEquals(RECONCILIATION_REQUIRED, sync.advance(VERIFIED_SYNC_REJECTED).phase());
    }

    @Test
    void exhaustiveReachableStateGraphPreservesStageOrderingAndNoRestart() {
        var queue = new ArrayDeque<SaleLifecycle>();
        Set<String> seen = new HashSet<>();
        queue.add(SaleLifecycle.initial());
        while (!queue.isEmpty()) {
            var state = queue.remove();
            String key = state.payment() + ":" + state.recording() + ":" + state.receipt() + ":" + state.sync();
            if (!seen.add(key)) continue;
            if (state.recording() != NOT_STARTED) assertEquals(CONFIRMED, state.payment());
            if (state.receipt() != NOT_STARTED) assertEquals(CONFIRMED, state.recording());
            if (state.sync() != NOT_STARTED) assertEquals(CONFIRMED, state.receipt());
            assertEquals(state.payment() == CONFIRMED && state.recording() == CONFIRMED
                && state.receipt() == CONFIRMED && state.sync() == CONFIRMED, state.phase() == COMPLETE);
            if (state.payment() != NOT_STARTED) {
                assertThrows(IllegalStateException.class, () -> state.advance(START_PAYMENT));
            }
            for (var event : SaleLifecycle.Event.values()) {
                try {
                    queue.add(state.advance(event));
                } catch (IllegalStateException expected) {
                    // Illegal event cannot alter the immutable original state.
                }
            }
        }
        assertEquals(17, seen.size());
    }
}
