package com.fac.pos.synchronization.port;

/**
 * Read-only acquiring status probe. Implementations MUST independently verify
 * merchant, terminal, provider transaction correlation and provider authenticity.
 * A timeout, missing reference or unrecognized provider response is UNKNOWN.
 * Must never initiate, reverse or retry a card payment.
 */
public interface AcquirerStatusProbe {
    enum Observation { CAPTURED, DECLINED, PENDING, UNKNOWN }
    Observation lookup(ReconciliationProbeContext context);
}
