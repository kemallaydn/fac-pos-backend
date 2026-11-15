package com.fac.pos.terminal.adapter;

import com.fac.pos.terminal.port.DeviceAttestationAuthority;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Default-deny. No vendor root CA/attestation provider has been approved yet. */
@Component
public final class DisabledDeviceAttestationAuthority implements DeviceAttestationAuthority {
    @Override
    public Optional<AttestedPublicKey> verify(UUID merchantId, UUID storeId, UUID terminalId,
                                               byte[] signedAttestationEvidence) {
        return Optional.empty();
    }
}
