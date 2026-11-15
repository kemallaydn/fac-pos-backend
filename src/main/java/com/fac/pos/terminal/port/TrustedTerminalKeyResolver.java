package com.fac.pos.terminal.port;

import java.security.PublicKey;
import java.util.Optional;
import java.util.UUID;

/**
 * Only an external APPROVED manufacturer/operator key enrollment authority can
 * supply trusted keys. Unverified client-supplied public keys must never be used.
 */
public interface TrustedTerminalKeyResolver {
    Optional<PublicKey> resolve(UUID merchantId, UUID storeId, UUID terminalId);
}
