package com.fac.pos.synchronization.port;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Only a separately authenticated provider authority may attest a reference.
 * A mobile request, local receipt or unsigned callback is NEVER sufficient.
 *
 * The opaque evidence bytes are accepted only by an independently verified
 * implementation. No provider protocol exists in this repository today.
 */
public interface ProviderReferenceAttestation {
    enum Kind { ACQUIRER, TMS }

    Optional<VerifiedReference> verify(ReferenceScope expected, Kind kind, String opaqueEvidence);

    record ReferenceScope(UUID merchantId, UUID storeId, UUID terminalId,
                          UUID clientTransactionId, UUID saleReservationId) {
        public ReferenceScope {
            Objects.requireNonNull(merchantId);
            Objects.requireNonNull(storeId);
            Objects.requireNonNull(terminalId);
            Objects.requireNonNull(clientTransactionId);
            Objects.requireNonNull(saleReservationId);
        }
    }

    /**
     * Implementations MUST produce claims bound to a VERIFIED provider-signed
     * response (or authenticated out-of-band source), never caller-provided text.
     */
    record VerifiedReference(ReferenceScope scope, Kind kind, String issuer,
                             String reference, String evidenceSha256,
                             Instant verifiedAt) {}
}
