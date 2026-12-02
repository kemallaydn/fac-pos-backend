package com.fac.pos.pricing.service;

import static org.junit.jupiter.api.Assertions.*;

import com.fac.pos.pricing.model.BoundedEvidenceDigest;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** 256-bit AES GCM, unique nonce, strict AAD and no plaintext persistence. */
class InternalEvidenceVaultCipherTest {
    private static final String KEY = Base64.getEncoder().encodeToString(
        "0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8));
    private static final byte[] BYTES = "unverified-price-evidence-test".getBytes(
        StandardCharsets.UTF_8);

    private static InternalEvidenceVaultCipher.Scope scope() {
        return new InternalEvidenceVaultCipher.Scope(UUID.randomUUID(), UUID.randomUUID(),
            UUID.randomUUID(), 4, BoundedEvidenceDigest.sha256(BYTES));
    }

    @Test
    void encryptsWithRandomNonceAndDecryptsOnlyForSameScopeAndKey() {
        var cipher = new InternalEvidenceVaultCipher(KEY);
        var binding = scope();
        var first = cipher.seal(binding, BYTES);
        var second = cipher.seal(binding, BYTES);
        assertEquals(12, first.nonce().length);
        assertEquals(BYTES.length + 16, first.ciphertext().length);
        assertFalse(Arrays.equals(first.nonce(), second.nonce()));
        assertFalse(Arrays.equals(first.ciphertext(), BYTES));
        byte[] opened = cipher.open(binding, first);
        try { assertArrayEquals(BYTES, opened); }
        finally { Arrays.fill(opened, (byte) 0); }
        assertArrayEquals(BYTES, cipher.open(binding, second));
        var otherMerchant = new InternalEvidenceVaultCipher.Scope(
            UUID.randomUUID(), binding.storeId(), binding.claimId(),
            binding.claimVersion(), binding.claimFingerprint());
        assertThrows(IllegalStateException.class, () -> cipher.open(otherMerchant, first));
        var otherClaim = new InternalEvidenceVaultCipher.Scope(
            binding.merchantId(), binding.storeId(), UUID.randomUUID(),
            binding.claimVersion(), binding.claimFingerprint());
        assertThrows(IllegalStateException.class, () -> cipher.open(otherClaim, first));
        var staleVersion = new InternalEvidenceVaultCipher.Scope(
            binding.merchantId(), binding.storeId(), binding.claimId(),
            binding.claimVersion() + 1, binding.claimFingerprint());
        assertThrows(IllegalStateException.class, () -> cipher.open(staleVersion, first));
        assertThrows(IllegalStateException.class,
            () -> new InternalEvidenceVaultCipher(
                Base64.getEncoder().encodeToString(new byte[32])).open(binding, first));
    }

    @Test
    void ciphertextAndNonceTamperAreRejectedWithoutPlaintext() {
        var cipher = new InternalEvidenceVaultCipher(KEY);
        var binding = scope();
        var first = cipher.seal(binding, BYTES);
        byte[] damaged = first.ciphertext();
        damaged[0] ^= 1;
        assertThrows(IllegalStateException.class, () ->
            cipher.open(binding, new InternalEvidenceVaultCipher.Sealed(
                first.nonce(), damaged)));
        byte[] nonce = first.nonce();
        nonce[0] ^= 1;
        assertThrows(IllegalStateException.class, () ->
            cipher.open(binding, new InternalEvidenceVaultCipher.Sealed(
                nonce, first.ciphertext())));
        // Accessors expose copies, so tampering with returned arrays cannot mutate original.
        assertArrayEquals(BYTES, cipher.open(binding, first));
    }

    @Test
    void missingOrInvalidKeysAndOversizedEvidenceFailClosed() {
        var missing = new InternalEvidenceVaultCipher("");
        assertFalse(missing.available());
        assertThrows(IllegalStateException.class,
            () -> missing.seal(scope(), BYTES));
        assertThrows(IllegalStateException.class,
            () -> new InternalEvidenceVaultCipher("not-base64@@"));
        assertThrows(IllegalStateException.class,
            () -> new InternalEvidenceVaultCipher(Base64.getEncoder()
                .encodeToString(new byte[24])));
        var cipher = new InternalEvidenceVaultCipher(KEY);
        assertThrows(IllegalArgumentException.class, () -> cipher.seal(scope(), null));
        assertThrows(IllegalArgumentException.class,
            () -> cipher.seal(scope(), new byte[0]));
        assertThrows(IllegalArgumentException.class,
            () -> cipher.seal(scope(), new byte[BoundedEvidenceDigest.MAX_BYTES + 1]));
        var max = new byte[BoundedEvidenceDigest.MAX_BYTES];
        assertEquals(max.length + 16, cipher.seal(scope(), max).ciphertext().length);
    }
}
