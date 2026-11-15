package com.fac.pos.terminal.adapter;

import com.fac.pos.terminal.port.TrustedTerminalKeyResolver;
import java.security.PublicKey;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

/**
 * Fail-closed production default until the approved device PKI is integrated.
 * A valid signature from a self-selected key is NOT device attestation.
 */
@Component
@ConditionalOnProperty(prefix = "fac.pos.terminal.device-trust",
    name = "registry-enabled", havingValue = "false", matchIfMissing = true)
public final class DisabledTrustedTerminalKeyResolver implements TrustedTerminalKeyResolver {
    @Override
    public Optional<PublicKey> resolve(UUID merchantId, UUID storeId, UUID terminalId) {
        return Optional.empty();
    }
}
