package com.fac.pos.terminal.adapter;

import com.fac.pos.terminal.port.DeviceAttestationAuthority;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

/** Default-deny. No vendor root CA/attestation provider has been approved yet. */
@Component
@ConditionalOnProperty(prefix = "fac.pos.terminal.device-trust",
    name = "authority-enabled", havingValue = "false", matchIfMissing = true)
public final class DisabledDeviceAttestationAuthority implements DeviceAttestationAuthority {
    @Override
    public Optional<AttestedPublicKey> verify(UUID merchantId, UUID storeId, UUID terminalId,
                                               byte[] signedAttestationEvidence) {
        return Optional.empty();
    }
}
