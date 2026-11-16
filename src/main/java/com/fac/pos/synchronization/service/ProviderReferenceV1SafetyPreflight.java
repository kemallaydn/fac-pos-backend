package com.fac.pos.synchronization.service;

import com.fac.pos.synchronization.repository.ProviderReferenceVaultRepository;
import java.util.Objects;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Optional STARTUP SAFETY GUARD, not an approval for destroying a V1 key.
 *
 * If requested by an operations-owned deployment, application readiness fails
 * unless the DB-wide V1 INSERT fence is closed and no V1-only records remain.
 * This prevents mistakenly running a V1 writer when operators believe the
 * deployment is V2-only. Never changes the database policy or deletes keys.
 */
@Component
public final class ProviderReferenceV1SafetyPreflight implements ApplicationRunner {
    private final ProviderReferenceVaultRepository repository;
    private final ProviderReferenceCipherV2 cipherV2;
    private final boolean enabled;
    private final boolean vaultEnabled;
    private final int writeVersion;

    @Autowired
    public ProviderReferenceV1SafetyPreflight(
            ProviderReferenceVaultRepository repository,
            ProviderReferenceCipherV2 cipherV2,
            @Value("${fac.pos.sales.provider-v1-safety-preflight-enabled:false}") boolean enabled,
            @Value("${fac.pos.sales.provider-reference-vault-enabled:false}") boolean vaultEnabled,
            @Value("${fac.pos.sales.provider-reference-vault-write-version:1}") int writeVersion) {
        this.repository = Objects.requireNonNull(repository);
        this.cipherV2 = Objects.requireNonNull(cipherV2);
        this.enabled = enabled;
        this.vaultEnabled = vaultEnabled;
        this.writeVersion = writeVersion;
    }

    @Override
    public void run(ApplicationArguments args) {
        verify();
    }

    void verify() {
        if (!enabled) return;
        if (!vaultEnabled || writeVersion != 2 || !cipherV2.available()) {
            throw new IllegalStateException("Provider V1 safety preflight: V2-only writer/key required");
        }

        var snapshot = repository.globalCutoverSnapshot();
        if (snapshot.v1WritesAllowed() || snapshot.v1OnlyReferences() != 0) {
            // Never include tenant IDs or raw provider data in error messages.
            throw new IllegalStateException("Provider V1 safety preflight: global V1 write fence or migration incomplete");
        }

        // Passing this check is ONLY evidence of this database snapshot and
        // process configuration. It is NOT a cross-deployment deployment
        // attestation, key-revocation approval, KMS backup or DR rehearsal.
    }
}
