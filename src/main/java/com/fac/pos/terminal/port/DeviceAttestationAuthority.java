package com.fac.pos.terminal.port;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * External independent trust boundary. Implementation must cryptographically
 * verify manufacturer/operator provenance, device scope and certificate status.
 * Merely parsing device-submitted JSON or trusting its public key is NOT enough.
 */
public interface DeviceAttestationAuthority {
    Optional<AttestedPublicKey> verify(UUID merchantId, UUID storeId, UUID terminalId,
                                     byte[] signedAttestationEvidence);

    record AttestedPublicKey(String publicKeySpkiBase64, String verifiedIssuer,
                             Instant issuedAt, Instant expiresAt) {}
}
