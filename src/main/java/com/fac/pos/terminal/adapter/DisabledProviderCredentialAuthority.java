package com.fac.pos.terminal.adapter;

import com.fac.pos.terminal.port.ProviderCredentialAuthority;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Production default: no vendor root/contract, so no activation approval. */
@Component
public final class DisabledProviderCredentialAuthority implements ProviderCredentialAuthority {
    @Override
    public Optional<VerifiedCredentialReceipt> verifyProvisioning(UUID merchantId,
            UUID storeId, UUID terminalId, String trustedKeyFingerprint, byte[] signedReceipt) {
        return Optional.empty();
    }
}
