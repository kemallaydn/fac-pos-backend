package com.fac.pos.synchronization.service;

import com.fac.pos.synchronization.entity.SaleProviderReferenceBinding;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Separate 256-bit secret AND AAD domain from legacy V1. No fallback keys. */
@Component
public final class ProviderReferenceCipherV2 {
    private final ProviderReferenceCipher delegate;

    public ProviderReferenceCipherV2(
            @Value("${fac.pos.sales.provider-reference-vault-key-v2:}") String keyBase64) {
        this.delegate = ProviderReferenceCipher.forVersionTwo(keyBase64);
    }

    public boolean available() { return delegate.available(); }

    public ProviderReferenceCipher.Sealed seal(SaleProviderReferenceBinding binding, String reference) {
        return delegate.seal(binding, reference);
    }

    public String open(SaleProviderReferenceBinding binding, ProviderReferenceCipher.Sealed sealed) {
        return delegate.open(binding, sealed);
    }
}
