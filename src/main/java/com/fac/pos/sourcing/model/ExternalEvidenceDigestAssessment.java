package com.fac.pos.sourcing.model;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Bounded, no-persistence SHA-256 check over real bytes from a backend port.
 * MATCH means bytes matched a caller-DECLARED hash: not signed/trusted
 * provider origin, legal evidence, external readiness, quote or activation.
 */
public final class ExternalEvidenceDigestAssessment {
    private ExternalEvidenceDigestAssessment() {}

    public static final long MAX_CONTENT_BYTES = 1024L * 1024L;
    private static final int BUFFER_BYTES = 8192;
    private static final int MAX_ZERO_READS = 3;

    public enum Outcome {
        CONTENT_HASH_MATCHED_UNATTESTED,
        DIGEST_MISMATCH,
        LENGTH_MISMATCH,
        EMPTY_ARTIFACT,
        SIZE_LIMIT_EXCEEDED,
        READ_FAILED
    }

    /** Always closes the stream and returns no content, digest or secret. */
    public static Outcome compare(InputStream bytes, String declaredSha256) {
        return compareInternal(bytes, declaredSha256, -1);
    }

    /** Assert actual streamed length matches independently observed storage metadata. */
    public static Outcome compareExactLength(InputStream bytes, String declaredSha256,
            long expectedLength) {
        if (expectedLength <= 0 || expectedLength > MAX_CONTENT_BYTES) {
            throw new IllegalArgumentException("Invalid storage content length");
        }
        return compareInternal(bytes, declaredSha256, expectedLength);
    }

    private static Outcome compareInternal(InputStream bytes, String declaredSha256,
            long expectedLength) {
        if (bytes == null || declaredSha256 == null
                || !declaredSha256.matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException("Invalid artifact stream or digest declaration");
        }
        try (InputStream in = bytes) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            long total = 0;
            int zeroReads = 0;
            byte[] buffer = new byte[BUFFER_BYTES];
            while (true) {
                int count = in.read(buffer);
                if (count == -1) {
                    break;
                }
                if (count == 0) {
                    if (++zeroReads > MAX_ZERO_READS) {
                        return Outcome.READ_FAILED;
                    }
                    continue;
                }
                zeroReads = 0;
                total += count;
                if (total > MAX_CONTENT_BYTES) {
                    return Outcome.SIZE_LIMIT_EXCEEDED;
                }
                digest.update(buffer, 0, count);
            }
            if (total == 0) {
                return Outcome.EMPTY_ARTIFACT;
            }
            if (expectedLength >= 0 && total != expectedLength) {
                return Outcome.LENGTH_MISMATCH;
            }
            byte[] declared = HexFormat.of().parseHex(declaredSha256);
            return MessageDigest.isEqual(digest.digest(), declared)
                ? Outcome.CONTENT_HASH_MATCHED_UNATTESTED : Outcome.DIGEST_MISMATCH;
        } catch (IOException | UncheckedIOException failure) {
            return Outcome.READ_FAILED;
        } catch (NoSuchAlgorithmException unavailableSha256) {
            throw new IllegalStateException("JVM SHA-256 implementation unavailable",
                unavailableSha256);
        }
    }
}
