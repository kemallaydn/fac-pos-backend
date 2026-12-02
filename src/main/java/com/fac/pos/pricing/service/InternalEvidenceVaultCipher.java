package com.fac.pos.pricing.service;

import com.fac.pos.pricing.model.BoundedEvidenceDigest;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.UUID;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Independent AES-256-GCM document vault encryption. This protects only
 * confidentiality/integrity at rest, NOT issuer, originality or VAT approval.
 */
@Component
public class InternalEvidenceVaultCipher {
    private static final int KEY_BYTES = 32;
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final String DOMAIN = "fac-pos-internal-evidence-vault-v1";
    private final SecretKey key;
    private final SecureRandom random = new SecureRandom();

    @Autowired
    public InternalEvidenceVaultCipher(
            @Value("${fac.pos.pricing.internal-evidence-vault-key-v1:}") String keyBase64) {
        byte[] secret = null;
        try {
            secret = keyBase64 == null || keyBase64.isBlank()
                ? new byte[0] : Base64.getDecoder().decode(keyBase64);
            if (secret.length != 0 && secret.length != KEY_BYTES) {
                throw new IllegalStateException("Invalid evidence vault key length");
            }
            key = secret.length == KEY_BYTES
                ? new SecretKeySpec(secret, "AES") : null;
        } catch (IllegalArgumentException invalid) {
            throw new IllegalStateException("Invalid evidence vault key encoding");
        } finally {
            if (secret != null) Arrays.fill(secret, (byte) 0);
        }
    }

    public boolean available() { return key != null; }

    public record Scope(UUID merchantId, UUID storeId, UUID claimId,
            long claimVersion, String claimFingerprint) {
        public Scope {
            if (merchantId == null || storeId == null || claimId == null
                    || claimVersion < 0 || claimFingerprint == null
                    || !claimFingerprint.matches("[0-9a-f]{64}")) {
                throw new IllegalArgumentException("Invalid encrypted evidence scope");
            }
        }
    }

    /** Only ciphertext and nonce leave the cipher. Never return raw key material. */
    public record Sealed(byte[] nonce, byte[] ciphertext) {
        public Sealed {
            nonce = nonce == null ? null : nonce.clone();
            ciphertext = ciphertext == null ? null : ciphertext.clone();
        }
        @Override public byte[] nonce() { return nonce == null ? null : nonce.clone(); }
        @Override public byte[] ciphertext() {
            return ciphertext == null ? null : ciphertext.clone();
        }
    }

    public Sealed seal(Scope scope, byte[] bytes) {
        checkKey();
        checkBytes(bytes);
        byte[] nonce = new byte[NONCE_BYTES];
        random.nextBytes(nonce);
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, nonce));
            cipher.updateAAD(aad(scope));
            return new Sealed(nonce, cipher.doFinal(bytes));
        } catch (GeneralSecurityException failure) {
            throw new IllegalStateException("Evidence encryption unavailable");
        }
    }

    /**
     * Trusted internal callers MUST wipe returned plaintext in finally.
     * Authentication failure never returns partial plaintext.
     */
    public byte[] open(Scope scope, Sealed envelope) {
        checkKey();
        if (envelope == null || envelope.nonce() == null
                || envelope.nonce().length != NONCE_BYTES
                || envelope.ciphertext() == null
                || envelope.ciphertext().length < 17
                || envelope.ciphertext().length > BoundedEvidenceDigest.MAX_BYTES + 16) {
            throw new IllegalStateException("Invalid encrypted evidence envelope");
        }
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key,
                new GCMParameterSpec(TAG_BITS, envelope.nonce()));
            cipher.updateAAD(aad(scope));
            byte[] contents = cipher.doFinal(envelope.ciphertext());
            if (contents.length == 0 || contents.length > BoundedEvidenceDigest.MAX_BYTES) {
                Arrays.fill(contents, (byte) 0);
                throw new IllegalStateException("Invalid decrypted evidence length");
            }
            return contents;
        } catch (GeneralSecurityException invalid) {
            throw new IllegalStateException("Evidence vault authentication failed");
        }
    }

    private void checkKey() {
        if (key == null) throw new IllegalStateException("Evidence vault key unavailable");
    }

    private static void checkBytes(byte[] bytes) {
        if (bytes == null || bytes.length == 0
                || bytes.length > BoundedEvidenceDigest.MAX_BYTES) {
            throw new IllegalArgumentException("Invalid bounded evidence bytes");
        }
    }

    private static byte[] aad(Scope scope) {
        if (scope == null) throw new IllegalArgumentException("Evidence scope missing");
        try {
            var buffer = new ByteArrayOutputStream();
            var writer = new DataOutputStream(buffer);
            for (String part : new String[]{DOMAIN, scope.merchantId().toString(),
                    scope.storeId().toString(), scope.claimId().toString(),
                    Long.toString(scope.claimVersion()), scope.claimFingerprint()}) {
                byte[] raw = part.getBytes(java.nio.charset.StandardCharsets.UTF_8);
                writer.writeInt(raw.length);
                writer.write(raw);
            }
            writer.flush();
            return buffer.toByteArray();
        } catch (IOException impossible) {
            throw new IllegalStateException("Evidence binding encoding failed");
        }
    }
}
