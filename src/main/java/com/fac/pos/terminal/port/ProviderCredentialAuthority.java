package com.fac.pos.terminal.port;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Boundary for INDEPENDENT and authoritative provider credential provisioning.
 * Implementations must verify issuer signature/chain, tenant/device/key binding,
 * credential issuance, revocation state and expiry. No self-asserted receipt.
 */
public interface ProviderCredentialAuthority {
    Optional<VerifiedCredentialReceipt> verifyProvisioning(
        UUID merchantId, UUID storeId, UUID terminalId,
        String trustedKeyFingerprint, byte[] signedReceipt);

    record VerifiedCredentialReceipt(String verifiedIssuer, Instant credentialExpiresAt) {}
}
