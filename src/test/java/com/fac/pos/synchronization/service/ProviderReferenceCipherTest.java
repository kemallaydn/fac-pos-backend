package com.fac.pos.synchronization.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fac.pos.synchronization.entity.SaleProviderReferenceBinding;
import com.fac.pos.synchronization.port.ProviderReferenceAttestation.Kind;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ProviderReferenceCipherTest {
    private static final String TEST_KEY = Base64.getEncoder().encodeToString(
        "32-byte-test-vault-key-material!!".getBytes(StandardCharsets.UTF_8));
    private final ProviderReferenceCipher cipher = new ProviderReferenceCipher(TEST_KEY);

    private static SaleProviderReferenceBinding binding(UUID id, UUID merchant) {
        SaleProviderReferenceBinding b = mock(SaleProviderReferenceBinding.class);
        when(b.getId()).thenReturn(id);
        when(b.getMerchantId()).thenReturn(merchant);
        when(b.getStoreId()).thenReturn(UUID.fromString("12345678-0000-0000-0000-000000000001"));
        when(b.getTerminalId()).thenReturn(UUID.fromString("12345678-0000-0000-0000-000000000002"));
        when(b.getSaleKeyId()).thenReturn(UUID.fromString("12345678-0000-0000-0000-000000000003"));
        when(b.getProviderKind()).thenReturn(Kind.TMS);
        when(b.getProviderIssuer()).thenReturn("VERIFIED_TEST_ISSUER");
        when(b.getReferenceHmacSha256()).thenReturn("f".repeat(64));
        return b;
    }

    @Test
    void encryptsWithoutPlaintextAndDecryptsOnlyForExactBinding() {
        var b = binding(UUID.randomUUID(), UUID.randomUUID());
        String ref = "PROVIDER-SALE-000000017";
        var encrypted = cipher.seal(b, ref);
        assertEquals(12, encrypted.nonce().length);
        assertTrue(encrypted.ciphertext().length > ref.length());
        assertFalse(new String(encrypted.ciphertext(), StandardCharsets.ISO_8859_1).contains(ref));
        assertEquals(ref, cipher.open(b, encrypted));
    }

    @Test
    void independentEncryptionUsesFreshNoncesAndCiphertext() {
        var b = binding(UUID.randomUUID(), UUID.randomUUID());
        var first = cipher.seal(b, "VENDOR-REF");
        var second = cipher.seal(b, "VENDOR-REF");
        assertFalse(Arrays.equals(first.nonce(), second.nonce()));
        assertFalse(Arrays.equals(first.ciphertext(), second.ciphertext()));
    }

    @Test
    void tamperingCiphertextOrNonceFailsClosed() {
        var b = binding(UUID.randomUUID(), UUID.randomUUID());
        var data = cipher.seal(b, "TEST-REFERENCE");
        var tampered = data.ciphertext().clone();
        tampered[0] ^= 0x10;
        assertThrows(IllegalStateException.class, () -> cipher.open(b,
            new ProviderReferenceCipher.Sealed(data.nonce(), tampered)));
        var tamperedNonce = data.nonce().clone();
        tamperedNonce[0] ^= 0x10;
        assertThrows(IllegalStateException.class, () -> cipher.open(b,
            new ProviderReferenceCipher.Sealed(tamperedNonce, data.ciphertext())));
    }

    @Test
    void copyingCiphertextAcrossMerchantOrBindingFailsAuthentication() {
        UUID merchant = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        var owner = binding(id, merchant);
        var data = cipher.seal(owner, "TEST-REFERENCE");
        assertThrows(IllegalStateException.class, () ->
            cipher.open(binding(id, UUID.randomUUID()), data));
        assertThrows(IllegalStateException.class, () ->
            cipher.open(binding(UUID.randomUUID(), merchant), data));
    }

    @Test
    void wrongKeyNeverDecryptsExistingCiphertext() {
        var b = binding(UUID.randomUUID(), UUID.randomUUID());
        var encrypted = cipher.seal(b, "TEST-REFERENCE");
        var otherKey = Base64.getEncoder().encodeToString(
            "another-32-byte-vault-key-material".getBytes(StandardCharsets.UTF_8));
        assertThrows(IllegalStateException.class,
            () -> new ProviderReferenceCipher(otherKey).open(b, encrypted));
    }

    @Test
    void absentAndShortKeyDoNotAllowCryptography() {
        var b = binding(UUID.randomUUID(), UUID.randomUUID());
        var noKey = new ProviderReferenceCipher("");
        assertFalse(noKey.available());
        assertThrows(IllegalStateException.class, () -> noKey.seal(b, "REFERENCE"));
        var shortKey = new ProviderReferenceCipher(Base64.getEncoder()
            .encodeToString("too-short".getBytes(StandardCharsets.UTF_8)));
        assertFalse(shortKey.available());
        assertThrows(IllegalStateException.class, () -> shortKey.seal(b, "REFERENCE"));
    }

    @Test
    void rejectsInvalidReferenceAndBrokenEnvelope() {
        var b = binding(UUID.randomUUID(), UUID.randomUUID());
        assertThrows(IllegalArgumentException.class, () -> cipher.seal(b, " invalid "));
        assertThrows(IllegalArgumentException.class, () -> cipher.seal(b, "x".repeat(513)));
        assertThrows(IllegalArgumentException.class, () -> cipher.seal(b, "bad\nvalue"));
        assertThrows(IllegalStateException.class, () -> cipher.open(b,
            new ProviderReferenceCipher.Sealed(new byte[12], new byte[0])));
    }
}
