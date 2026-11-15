package com.fac.pos.synchronization.port;

import java.util.Objects;
import java.util.UUID;

/**
 * Server-resolved scope only. This is NOT a provider lookup ID or payment proof.
 * A future adapter needs independently verified, tenant-bound provider references.
 */
public record ReconciliationProbeContext(
        UUID merchantId, UUID storeId, UUID terminalId,
        UUID clientTransactionId, UUID saleReservationId) {
    public ReconciliationProbeContext {
        Objects.requireNonNull(merchantId);
        Objects.requireNonNull(storeId);
        Objects.requireNonNull(terminalId);
        Objects.requireNonNull(clientTransactionId);
        Objects.requireNonNull(saleReservationId);
    }
}
