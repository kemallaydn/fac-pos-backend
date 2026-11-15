package com.fac.pos.synchronization.port;

/**
 * Read-only TMS status probe. This is a separate fact from acquiring status.
 * Adapter must validate the TMS reference and authenticated provider result.
 * Never submit or resubmit a transaction from this interface.
 */
public interface TmsStatusProbe {
    enum Observation { RECORDED, REJECTED, PENDING, UNKNOWN }
    Observation lookup(ReconciliationProbeContext context);
}
