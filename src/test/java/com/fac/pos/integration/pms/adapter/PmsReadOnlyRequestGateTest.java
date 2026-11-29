package com.fac.pos.integration.pms.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class PmsReadOnlyRequestGateTest {
    private static final long SECOND_NANOS = 1_000_000_000L;

    @Test
    void acceptsOnlyBoundedStartsInMonotonicWindowAndRefillsAtExactBoundary() {
        var clock = new AtomicLong(0);
        var gate = new PmsReadOnlyRequestGate(2, 2, clock::get);

        var first = gate.tryAcquire();
        var second = gate.tryAcquire();
        assertNotNull(first);
        assertNotNull(second);
        assertNull(gate.tryAcquire());
        first.close();
        second.close();
        assertNull(gate.tryAcquire()); // A completed call still counts towards rate.

        clock.set(SECOND_NANOS - 1);
        assertNull(gate.tryAcquire());
        clock.set(SECOND_NANOS);
        var accepted = gate.tryAcquire();
        assertNotNull(accepted);
        accepted.close();
    }

    @Test
    void concurrencyRejectDoesNotConsumeRateAndPermitCloseIsIdempotent() {
        var gate = new PmsReadOnlyRequestGate(1, 3, () -> 0L);
        var first = gate.tryAcquire();
        assertNotNull(first);
        assertNull(gate.tryAcquire()); // Concurrent limit, before the rate limit.
        first.close();
        first.close(); // Double close cannot free another in-flight request.
        var second = gate.tryAcquire();
        assertNotNull(second);
        assertNull(gate.tryAcquire());
        second.close();
        var third = gate.tryAcquire();
        assertNotNull(third);
        third.close();
        assertNull(gate.tryAcquire()); // Exactly 3 starts in the second.
    }

    @Test
    void preInterruptedThreadIsDeniedWithoutClearingInterruptOrConsumingQuota() {
        var gate = new PmsReadOnlyRequestGate(1, 1, () -> 0L);
        assertFalse(Thread.currentThread().isInterrupted());
        Thread.currentThread().interrupt();
        try {
            assertNull(gate.tryAcquire());
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            Thread.interrupted(); // Do not leak test cancellation to JUnit worker.
        }
        try (var accepted = gate.tryAcquire()) {
            assertNotNull(accepted);
        }
        assertNull(gate.tryAcquire());
    }

    @Test
    void refusesInvalidLimitsAndAbsentMonotonicClock() {
        assertThrows(IllegalArgumentException.class,
            () -> new PmsReadOnlyRequestGate(0, 1, System::nanoTime));
        assertThrows(IllegalArgumentException.class,
            () -> new PmsReadOnlyRequestGate(1, 0, System::nanoTime));
        assertThrows(NullPointerException.class,
            () -> new PmsReadOnlyRequestGate(1, 1, null));
    }

    @Test
    void clockRollbackResetsWindowConservativelyAndKeepsConcurrencyCap() {
        var clock = new AtomicLong(SECOND_NANOS);
        var gate = new PmsReadOnlyRequestGate(1, 1, clock::get);
        var first = gate.tryAcquire();
        assertNotNull(first);
        clock.set(0);
        assertNull(gate.tryAcquire()); // Even a clock reset cannot bypass active cap.
        first.close();
        var next = gate.tryAcquire();
        assertNotNull(next);
        next.close();
        assertNull(gate.tryAcquire());
    }

    @Test
    void noCrossThreadReleaseIsRequiredForNormalClose() {
        var gate = new PmsReadOnlyRequestGate(1, 2, () -> 0L);
        var lease = gate.tryAcquire();
        assertNotNull(lease);
        lease.close();
        assertNotNull(gate.tryAcquire());
    }
}
