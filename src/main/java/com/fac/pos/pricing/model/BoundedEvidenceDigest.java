package com.fac.pos.pricing.model;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Content integrity primitive ONLY. No source authentication, document storage,
 * independent legal/tax approval or sellable price authority.
 */
public final class BoundedEvidenceDigest {
    public static final int MAX_BYTES = 2 * 1024 * 1024;

    private BoundedEvidenceDigest() {}

    /**
     * The raw bytes are ephemeral caller-owned data. Reject empty/oversized
     * content and NEVER persist or log it. The lowercase fingerprint is NOT an
     * issuer signature or trusted evidence receipt.
     */
    public static String sha256(byte[] contents) {
        if (contents == null || contents.length == 0 || contents.length > MAX_BYTES) {
            throw new IllegalArgumentException("Invalid bounded evidence bytes");
        }
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(contents));
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException("Required SHA-256 digest unavailable", error);
        }
    }

    /** Timing-independent comparison of exactly two canonical SHA-256 digests. */
    public static boolean matches(String submittedFingerprint, String observedFingerprint) {
        if (submittedFingerprint == null || observedFingerprint == null
                || !submittedFingerprint.matches("[0-9a-f]{64}")
                || !observedFingerprint.matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException("Invalid evidence fingerprint");
        }
        return MessageDigest.isEqual(
            HexFormat.of().parseHex(submittedFingerprint),
            HexFormat.of().parseHex(observedFingerprint));
    }
}
