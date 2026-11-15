package com.fac.pos.terminal.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.PublicKey;
import java.security.Signature;
import java.security.GeneralSecurityException;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Strict domain-separated device proof of possession.
 * This cryptographic check is NOT manufacturer hardware attestation by itself.
 */
public final class Ed25519TerminalProof {
    private Ed25519TerminalProof() {}

    public static String sha256(String nonce) {
        byte[] bytes = decodeNonce(nonce);
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    public static byte[] payload(UUID merchantId, UUID storeId, UUID terminalId,
            UUID challengeId, String nonce, Instant expiresAt) {
        // UUID and expiry are canonical. Never change signing bytes within v1.
        if (merchantId == null || storeId == null || terminalId == null
                || challengeId == null || expiresAt == null) {
            throw new IllegalArgumentException("Missing proof scope");
        }
        decodeNonce(nonce);
        return ("FAC_POS_DEVICE_PROOF_V1\n" + merchantId + "\n" + storeId + "\n"
            + terminalId + "\n" + challengeId + "\n" + nonce + "\n"
            + expiresAt.toEpochMilli()).getBytes(StandardCharsets.UTF_8);
    }

    public static boolean verify(PublicKey key, byte[] signedPayload, String signatureBase64Url) {
        if (key == null || !("EdDSA".equalsIgnoreCase(key.getAlgorithm())
                || "Ed25519".equalsIgnoreCase(key.getAlgorithm()))
                || signedPayload == null || signatureBase64Url == null
                || signatureBase64Url.length() > 100) {
            return false;
        }
        try {
            byte[] signature = Base64.getUrlDecoder().decode(signatureBase64Url);
            if (signature.length != 64) return false;
            Signature verifier = Signature.getInstance("Ed25519");
            verifier.initVerify(key);
            verifier.update(signedPayload);
            return verifier.verify(signature);
        } catch (IllegalArgumentException | GeneralSecurityException ex) {
            return false;
        }
    }

    private static byte[] decodeNonce(String nonce) {
        if (nonce == null || !nonce.matches("[A-Za-z0-9_-]{43}")) {
            throw new IllegalArgumentException("Expected 32-byte base64url nonce");
        }
        byte[] bytes;
        try {
            bytes = Base64.getUrlDecoder().decode(nonce);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Invalid nonce", ex);
        }
        if (bytes.length != 32 || !Base64.getUrlEncoder().withoutPadding().encodeToString(bytes).equals(nonce)) {
            throw new IllegalArgumentException("Noncanonical challenge nonce");
        }
        return bytes;
    }
}
