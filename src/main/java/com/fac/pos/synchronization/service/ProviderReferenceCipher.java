package com.fac.pos.synchronization.service;

import com.fac.pos.synchronization.entity.SaleProviderReferenceBinding;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Application-local AES-256-GCM envelope. The key is server-owned, NEVER in
 * client/mobile code. A future deployment should use KMS envelope keys.
 * No encryption/decryption is permitted if the v1 key is absent or malformed.
 */
@Component
public class ProviderReferenceCipher {
    private static final int KEY_BYTES = 32;
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final int MAX_REFERENCE_BYTES = 512;
    private static final String DOMAIN_V1 = "fac-pos-provider-reference-vault-v1";
    private static final String DOMAIN_V2 = "fac-pos-provider-reference-vault-v2";
    private final String domain;
    private final SecretKey key;
    private final SecureRandom random = new SecureRandom();

    @Autowired
    public ProviderReferenceCipher(
            @Value("${fac.pos.sales.provider-reference-vault-key-v1:}") String keyBase64) {
        this(keyBase64, DOMAIN_V1);
    }

    static ProviderReferenceCipher forVersionTwo(String keyBase64) {
        return new ProviderReferenceCipher(keyBase64, DOMAIN_V2);
    }

    private ProviderReferenceCipher(String keyBase64, String domain) {
        this.domain = domain;
        byte[] decoded = null;
        try {
            decoded = keyBase64 == null || keyBase64.isBlank()
                ? new byte[0] : Base64.getDecoder().decode(keyBase64);
            this.key = decoded.length == KEY_BYTES
                ? new SecretKeySpec(decoded, "AES") : null;
        } catch (IllegalArgumentException error) {
            throw new IllegalStateException("Invalid provider vault key encoding");
        } finally {
            if (decoded != null) Arrays.fill(decoded, (byte) 0);
        }
    }

    public boolean available() {
        return key != null;
    }

    public Sealed seal(SaleProviderReferenceBinding binding, String reference) {
        checkKey();
        if (reference == null || reference.isBlank()
                || !reference.equals(reference.strip())
                || reference.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Invalid provider reference");
        }
        byte[] bytes = reference.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_REFERENCE_BYTES) {
            Arrays.fill(bytes, (byte) 0);
            throw new IllegalArgumentException("Provider reference too long");
        }
        byte[] nonce = new byte[NONCE_BYTES];
        random.nextBytes(nonce);
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, nonce));
            cipher.updateAAD(aad(binding));
            return new Sealed(nonce, cipher.doFinal(bytes));
        } catch (GeneralSecurityException error) {
            throw new IllegalStateException("Provider vault encryption unavailable");
        } finally {
            Arrays.fill(bytes, (byte) 0);
        }
    }

    public String open(SaleProviderReferenceBinding binding, Sealed sealed) {
        checkKey();
        if (sealed == null || sealed.nonce() == null
                || sealed.nonce().length != NONCE_BYTES
                || sealed.ciphertext() == null
                || sealed.ciphertext().length < 17
                || sealed.ciphertext().length > MAX_REFERENCE_BYTES + 16) {
            throw new IllegalStateException("Invalid provider vault envelope");
        }
        byte[] plaintext = null;
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key,
                new GCMParameterSpec(TAG_BITS, sealed.nonce()));
            cipher.updateAAD(aad(binding));
            plaintext = cipher.doFinal(sealed.ciphertext());
            if (plaintext.length > MAX_REFERENCE_BYTES) {
                throw new IllegalStateException("Provider vault decrypted length invalid");
            }
            return new String(plaintext, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException error) {
            // Deliberately suppress vendor references and cryptographic internals.
            throw new IllegalStateException("Provider vault integrity verification failed");
        } finally {
            if (plaintext != null) Arrays.fill(plaintext, (byte) 0);
        }
    }

    private void checkKey() {
        if (!available()) {
            throw new IllegalStateException("Provider vault key unavailable");
        }
    }

    private byte[] aad(SaleProviderReferenceBinding binding) {
        if (binding == null || binding.getId() == null
                || binding.getMerchantId() == null || binding.getStoreId() == null
                || binding.getTerminalId() == null || binding.getSaleKeyId() == null
                || binding.getProviderKind() == null || binding.getProviderIssuer() == null
                || binding.getReferenceHmacSha256() == null) {
            throw new IllegalStateException("Provider vault scope incomplete");
        }
        try {
            var buffer = new ByteArrayOutputStream();
            var data = new DataOutputStream(buffer);
            for (String segment : new String[] { domain, binding.getId().toString(),
                    binding.getMerchantId().toString(), binding.getStoreId().toString(),
                    binding.getTerminalId().toString(), binding.getSaleKeyId().toString(),
                    binding.getProviderKind().name(), binding.getProviderIssuer(),
                    binding.getReferenceHmacSha256() }) {
                byte[] bytes = segment.getBytes(StandardCharsets.UTF_8);
                data.writeInt(bytes.length);
                data.write(bytes);
            }
            data.flush();
            return buffer.toByteArray();
        } catch (java.io.IOException impossible) {
            throw new IllegalStateException("Provider vault scope encoding failed");
        }
    }

    /** Copies are intentionally not exposed as a DTO through any REST API. */
    public record Sealed(byte[] nonce, byte[] ciphertext) {}
}
