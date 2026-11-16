package com.fac.pos.synchronization.service;

import com.fac.pos.synchronization.entity.SaleProviderReferenceBinding;
import com.fac.pos.synchronization.repository.ProviderReferenceVaultRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.util.Objects;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * No external I/O. Caller must independently verify the provider-signed
 * reference BEFORE storing and ensure transactional case/actor authorization.
 * Fail-closed on missing key, tampering, unexpected scope or key version.
 */
@Component
public class ProviderReferenceVault {
    private final ProviderReferenceCipher cipher;
    private final ProviderReferenceVaultRepository repository;
    private final boolean enabled;
    private final Clock clock;

    @Autowired
    public ProviderReferenceVault(ProviderReferenceCipher cipher,
            ProviderReferenceVaultRepository repository,
            @Value("${fac.pos.sales.provider-reference-vault-enabled:false}") boolean enabled) {
        this(cipher, repository, enabled, Clock.systemUTC());
    }

    ProviderReferenceVault(ProviderReferenceCipher cipher,
            ProviderReferenceVaultRepository repository, boolean enabled, Clock clock) {
        this.cipher = Objects.requireNonNull(cipher);
        this.repository = Objects.requireNonNull(repository);
        this.enabled = enabled;
        this.clock = Objects.requireNonNull(clock);
    }

    public boolean available() {
        return enabled && cipher.available();
    }

    /**
     * Invoked in SAME transaction as verified V10 reference insert and audit.
     * Optional vault OFF means no ciphertext is created; callers MUST NOT
     * treat an HMAC-only record as a resolvable provider reference.
     */
    boolean storeIfEnabled(SaleProviderReferenceBinding binding, String verifiedReference) {
        if (!enabled) return false;
        if (!cipher.available()) throw new IllegalStateException("Provider vault key unavailable");
        requireValidBinding(binding);

        var old = repository.findScoped(binding.getId(), binding.getMerchantId(),
            binding.getStoreId(), binding.getTerminalId(), binding.getSaleKeyId(),
            binding.getProviderKind());
        if (old.isPresent()) {
            assertSameReference(binding, old.get(), verifiedReference);
            return false;
        }

        var sealed = cipher.seal(binding, verifiedReference);
        int inserted = repository.insertIfAbsent(binding.getId(), binding.getMerchantId(),
            binding.getStoreId(), binding.getTerminalId(), binding.getSaleKeyId(),
            binding.getProviderKind(), sealed, clock.instant());
        if (inserted != 0 && inserted != 1) {
            throw new IllegalStateException("Provider vault persistence failed");
        }

        // Check the committed row (including in a concurrent registration).
        var persisted = repository.findScoped(binding.getId(), binding.getMerchantId(),
            binding.getStoreId(), binding.getTerminalId(), binding.getSaleKeyId(),
            binding.getProviderKind()).orElseThrow(
                () -> new IllegalStateException("Provider vault record not found"));
        assertSameReference(binding, persisted, verifiedReference);
        return inserted == 1;
    }

    /**
     * Restricted to trusted server-internal services. Never expose via REST,
     * logs, tracing, or a customer/operator DTO.
     */
    String resolveForTrustedInquiry(SaleProviderReferenceBinding binding) {
        if (!available()) throw new IllegalStateException("Provider vault unavailable");
        requireValidBinding(binding);
        var entry = repository.findScoped(binding.getId(), binding.getMerchantId(),
            binding.getStoreId(), binding.getTerminalId(), binding.getSaleKeyId(),
            binding.getProviderKind()).orElseThrow(
                () -> new IllegalStateException("Provider vault record not found"));
        if (entry.keyVersion() != 1) throw new IllegalStateException("Unknown provider vault key version");
        return cipher.open(binding, entry.sealed());
    }

    private void assertSameReference(SaleProviderReferenceBinding binding,
            ProviderReferenceVaultRepository.Envelope persisted, String verifiedReference) {
        if (persisted.keyVersion() != 1) {
            throw new IllegalStateException("Unknown provider vault key version");
        }
        String actual = cipher.open(binding, persisted.sealed());
        // Constant-time equality over fixed hashes, not variable-length raw IDs.
        byte[] left = digest(actual);
        byte[] right = digest(verifiedReference);
        if (!MessageDigest.isEqual(left, right)) {
            throw new ProviderReferenceConflictException();
        }
    }

    private static byte[] digest(String value) {
        if (value == null) throw new ProviderReferenceConflictException();
        try {
            return MessageDigest.getInstance("SHA-256").digest(
                value.getBytes(StandardCharsets.UTF_8));
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 unavailable");
        }
    }

    private static void requireValidBinding(SaleProviderReferenceBinding binding) {
        if (binding == null || binding.getId() == null || binding.getMerchantId() == null
                || binding.getStoreId() == null || binding.getTerminalId() == null
                || binding.getSaleKeyId() == null || binding.getProviderKind() == null) {
            throw new IllegalArgumentException("Verified binding is required");
        }
    }
}
