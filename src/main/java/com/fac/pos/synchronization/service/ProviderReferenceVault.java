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
    private final ProviderReferenceCipherV2 cipherV2;
    private final ProviderReferenceVaultRepository repository;
    private final boolean enabled;
    private final int writeVersion;
    private final Clock clock;

    @Autowired
    public ProviderReferenceVault(ProviderReferenceCipher cipher,
            ProviderReferenceCipherV2 cipherV2,
            ProviderReferenceVaultRepository repository,
            @Value("${fac.pos.sales.provider-reference-vault-enabled:false}") boolean enabled,
            @Value("${fac.pos.sales.provider-reference-vault-write-version:1}") int writeVersion) {
        this(cipher, cipherV2, repository, enabled, writeVersion, Clock.systemUTC());
    }

    // Legacy unit fixtures exercise the deliberately unchanged V1 behavior.
    ProviderReferenceVault(ProviderReferenceCipher cipher,
            ProviderReferenceVaultRepository repository, boolean enabled, Clock clock) {
        this(cipher, new ProviderReferenceCipherV2(""), repository, enabled, 1, clock);
    }

    ProviderReferenceVault(ProviderReferenceCipher cipher,
            ProviderReferenceCipherV2 cipherV2,
            ProviderReferenceVaultRepository repository, boolean enabled, Clock clock) {
        this(cipher, cipherV2, repository, enabled, 1, clock);
    }

    ProviderReferenceVault(ProviderReferenceCipher cipher,
            ProviderReferenceCipherV2 cipherV2,
            ProviderReferenceVaultRepository repository, boolean enabled,
            int writeVersion, Clock clock) {
        if (writeVersion != 1 && writeVersion != 2) {
            throw new IllegalStateException("Unsupported provider vault write version");
        }
        this.writeVersion = writeVersion;
        this.cipher = Objects.requireNonNull(cipher);
        this.cipherV2 = Objects.requireNonNull(cipherV2);
        this.repository = Objects.requireNonNull(repository);
        this.enabled = enabled;
        this.clock = Objects.requireNonNull(clock);
    }

    public boolean available() {
        return enabled && (cipher.available() || cipherV2.available());
    }

    /**
     * Invoked in SAME transaction as verified V10 reference insert and audit.
     * Optional vault OFF means no ciphertext is created; callers MUST NOT
     * treat an HMAC-only record as a resolvable provider reference.
     */
    boolean storeIfEnabled(SaleProviderReferenceBinding binding, String verifiedReference) {
        // Kept only for V1 fixtures and trusted legacy callers. V2 requires
        // the independently authenticated actor ID for immutable audit fields.
        return storeIfEnabled(binding, verifiedReference, null);
    }

    boolean storeIfEnabled(SaleProviderReferenceBinding binding, String verifiedReference,
            java.util.UUID verifiedActorUserId) {
        if (!enabled) return false;
        // Fail before any repository access when no decryption key is
        // available. V2 writes always require the V2 key, even if V1 exists.
        if (!cipher.available() && !cipherV2.available()) {
            throw new IllegalStateException("Provider vault key unavailable");
        }
        if (writeVersion == 2 && !cipherV2.available()) {
            throw new IllegalStateException("Provider vault V2 key unavailable");
        }
        requireValidBinding(binding);

        // Check V2 FIRST regardless of write mode. Rolling back configuration
        // must never bypass a corrupt V2 envelope by inserting/reading V1.
        var v2 = repository.findVersionTwoScoped(binding.getId(), binding.getMerchantId(),
            binding.getStoreId(), binding.getTerminalId(), binding.getSaleKeyId(),
            binding.getProviderKind());
        if (v2.isPresent()) {
            if (!cipherV2.available()) {
                throw new IllegalStateException("Provider vault V2 key unavailable");
            }
            verifyV2Matches(binding, v2.get(), verifiedReference);
            return false;
        }

        if (writeVersion == 2) {
            if (!cipherV2.available()) {
                throw new IllegalStateException("Provider vault V2 key unavailable");
            }
            if (verifiedActorUserId == null) {
                throw new IllegalStateException("Verified actor required for V2 escrow");
            }

            // For a historic V1-only binding, the trusted reference must
            // equal the original before a V2 row can be appended.
            var oldV1 = repository.findScoped(binding.getId(), binding.getMerchantId(),
                binding.getStoreId(), binding.getTerminalId(), binding.getSaleKeyId(),
                binding.getProviderKind());
            if (oldV1.isPresent()) {
                if (!cipher.available()) {
                    throw new IllegalStateException("V1 key required for existing reference upgrade");
                }
                assertSameReference(binding, oldV1.get(), verifiedReference);
            }

            var sealedV2 = cipherV2.seal(binding, verifiedReference);
            int insertedV2 = repository.insertVersionTwoIfAbsent(binding.getId(),
                binding.getMerchantId(), binding.getStoreId(), binding.getTerminalId(),
                binding.getSaleKeyId(), binding.getProviderKind(), sealedV2,
                verifiedActorUserId, clock.instant());
            if (insertedV2 != 0 && insertedV2 != 1) {
                throw new IllegalStateException("Provider V2 escrow persistence failed");
            }
            var persistedV2 = repository.findVersionTwoScoped(binding.getId(),
                binding.getMerchantId(), binding.getStoreId(), binding.getTerminalId(),
                binding.getSaleKeyId(), binding.getProviderKind()).orElseThrow(
                    () -> new IllegalStateException("Provider V2 escrow record missing"));
            verifyV2Matches(binding, persistedV2, verifiedReference);
            return insertedV2 == 1;
        }

        if (!cipher.available()) {
            throw new IllegalStateException("Provider vault V1 key unavailable");
        }
        var oldV1 = repository.findScoped(binding.getId(), binding.getMerchantId(),
            binding.getStoreId(), binding.getTerminalId(), binding.getSaleKeyId(),
            binding.getProviderKind());
        if (oldV1.isPresent()) {
            assertSameReference(binding, oldV1.get(), verifiedReference);
            return false;
        }

        var sealedV1 = cipher.seal(binding, verifiedReference);
        int insertedV1 = repository.insertIfAbsent(binding.getId(), binding.getMerchantId(),
            binding.getStoreId(), binding.getTerminalId(), binding.getSaleKeyId(),
            binding.getProviderKind(), sealedV1, clock.instant());
        if (insertedV1 != 0 && insertedV1 != 1) {
            throw new IllegalStateException("Provider V1 escrow persistence failed");
        }
        var persistedV1 = repository.findScoped(binding.getId(), binding.getMerchantId(),
            binding.getStoreId(), binding.getTerminalId(), binding.getSaleKeyId(),
            binding.getProviderKind()).orElseThrow(
                () -> new IllegalStateException("Provider V1 escrow record missing"));
        assertSameReference(binding, persistedV1, verifiedReference);
        return insertedV1 == 1;
    }

    /**
     * Restricted to trusted server-internal services. Never expose via REST,
     * logs, tracing, or a customer/operator DTO.
     */
    String resolveForTrustedInquiry(SaleProviderReferenceBinding binding) {
        if (!available()) throw new IllegalStateException("Provider vault unavailable");
        requireValidBinding(binding);
        var v2 = repository.findVersionTwoScoped(binding.getId(), binding.getMerchantId(),
            binding.getStoreId(), binding.getTerminalId(), binding.getSaleKeyId(),
            binding.getProviderKind());
        if (v2.isPresent()) {
            // Never fall back to V1 if a V2 row is corrupted, unreadable or
            // the V2 key has been lost: that would hide integrity problems.
            if (v2.get().keyVersion() != 2 || !cipherV2.available()) {
                throw new IllegalStateException("Provider vault V2 unavailable");
            }
            return cipherV2.open(binding, v2.get().sealed());
        }

        var v1 = repository.findScoped(binding.getId(), binding.getMerchantId(),
            binding.getStoreId(), binding.getTerminalId(), binding.getSaleKeyId(),
            binding.getProviderKind()).orElseThrow(
                () -> new IllegalStateException("Provider vault record not found"));
        if (v1.keyVersion() != 1) throw new IllegalStateException("Unknown provider vault key version");
        return cipher.open(binding, v1.sealed());
    }

    /**
     * Server-internal, owner-authorized, atomic append-only V1 -> V2 rewrap.
     * Never modifies the original V1 row or the HMAC attestation binding.
     * The caller MUST audit a successful append in the same transaction.
     */
    boolean rewrapVersionTwo(SaleProviderReferenceBinding binding,
            java.util.UUID authorizedActorId) {
        if (!enabled || !cipher.available() || !cipherV2.available()) {
            throw new IllegalStateException("Both provider vault keys are required for rewrap");
        }
        requireValidBinding(binding);
        Objects.requireNonNull(authorizedActorId, "Authorized actor required");
        var v1 = repository.findScoped(binding.getId(), binding.getMerchantId(),
            binding.getStoreId(), binding.getTerminalId(), binding.getSaleKeyId(),
            binding.getProviderKind()).orElseThrow(
                () -> new IllegalStateException("Original V1 escrow record is required"));
        if (v1.keyVersion() != 1) throw new IllegalStateException("Unexpected V1 key version");
        String original = cipher.open(binding, v1.sealed());

        var existing = repository.findVersionTwoScoped(binding.getId(), binding.getMerchantId(),
            binding.getStoreId(), binding.getTerminalId(), binding.getSaleKeyId(),
            binding.getProviderKind());
        if (existing.isPresent()) {
            verifyV2Matches(binding, existing.get(), original);
            return false;
        }

        var rewrapped = cipherV2.seal(binding, original);
        int inserted = repository.insertVersionTwoIfAbsent(binding.getId(),
            binding.getMerchantId(), binding.getStoreId(), binding.getTerminalId(),
            binding.getSaleKeyId(), binding.getProviderKind(), rewrapped,
            authorizedActorId, clock.instant());
        if (inserted != 0 && inserted != 1) {
            throw new IllegalStateException("Provider V2 rewrap persistence failed");
        }
        var persisted = repository.findVersionTwoScoped(binding.getId(),
            binding.getMerchantId(), binding.getStoreId(), binding.getTerminalId(),
            binding.getSaleKeyId(), binding.getProviderKind()).orElseThrow(
                () -> new IllegalStateException("V2 rewrap record missing"));
        verifyV2Matches(binding, persisted, original);
        return inserted == 1;
    }

    private void verifyV2Matches(SaleProviderReferenceBinding binding,
            ProviderReferenceVaultRepository.Envelope v2, String original) {
        if (v2.keyVersion() != 2) {
            throw new IllegalStateException("Unexpected provider vault V2 key version");
        }
        String actual = cipherV2.open(binding, v2.sealed());
        if (!MessageDigest.isEqual(digest(actual), digest(original))) {
            throw new ProviderReferenceConflictException();
        }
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
