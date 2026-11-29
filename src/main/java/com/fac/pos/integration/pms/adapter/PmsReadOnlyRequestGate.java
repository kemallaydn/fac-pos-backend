package com.fac.pos.integration.pms.adapter;

import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.LongSupplier;

/**
 * Per-connector, in-memory admission limit for read-only PMS catalog requests.
 * It never queues, sleeps or retries an external call. A denied admission is
 * UNKNOWN, not a NOT_FOUND product and never a financial/provider outcome.
 *
 * This limits one JVM / configured PMS source, NOT an entire deployment,
 * and must not be reused as proof of distributed throttling or PSP safety.
 */
final class PmsReadOnlyRequestGate {
    private static final long WINDOW_NANOS = Duration.ofSeconds(1).toNanos();
    private static final int DEFAULT_MAX_IN_FLIGHT = 4;
    private static final int DEFAULT_STARTS_PER_SECOND = 32;

    private final int maxInFlight;
    private final int maxStartsPerSecond;
    private final LongSupplier monotonicNanos;
    private boolean initialized;
    private long windowStartNanos;
    private int startsInWindow;
    private int inFlight;

    PmsReadOnlyRequestGate() {
        this(DEFAULT_MAX_IN_FLIGHT, DEFAULT_STARTS_PER_SECOND, System::nanoTime);
    }

    /** Package-visible clock and limits allow deterministic boundary tests. */
    PmsReadOnlyRequestGate(int maxInFlight, int maxStartsPerSecond, LongSupplier monotonicNanos) {
        if (maxInFlight < 1 || maxStartsPerSecond < 1) {
            throw new IllegalArgumentException("PMS read-only admission limits must be positive");
        }
        this.maxInFlight = maxInFlight;
        this.maxStartsPerSecond = maxStartsPerSecond;
        this.monotonicNanos = Objects.requireNonNull(monotonicNanos);
    }

    synchronized Permit tryAcquire() {
        // Preserve an existing cancellation; do not call a provider from a
        // thread whose caller has already abandoned the request.
        if (Thread.currentThread().isInterrupted()) return null;

        long now = monotonicNanos.getAsLong();
        long elapsed = now - windowStartNanos;
        if (!initialized || elapsed < 0 || elapsed >= WINDOW_NANOS) {
            windowStartNanos = now;
            startsInWindow = 0;
            initialized = true;
        }

        // Reject immediately. In particular an in-flight rejection does not
        // burn a rate slot, and a failed/expired call is never sent again.
        if (inFlight >= maxInFlight || startsInWindow >= maxStartsPerSecond) {
            return null;
        }
        inFlight++;
        startsInWindow++;
        return new Permit(this);
    }

    private synchronized void release() {
        inFlight--;
    }

    static final class Permit implements AutoCloseable {
        private final PmsReadOnlyRequestGate gate;
        private final AtomicBoolean returned = new AtomicBoolean();

        private Permit(PmsReadOnlyRequestGate gate) {
            this.gate = gate;
        }

        @Override
        public void close() {
            if (returned.compareAndSet(false, true)) gate.release();
        }
    }
}
