package com.fac.pos.sourcing.model;

import static org.junit.jupiter.api.Assertions.*;

import com.fac.pos.sourcing.model.ExternalEvidenceDigestAssessment.Outcome;
import java.io.ByteArrayInputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;

class ExternalEvidenceDigestAssessmentTest {
    private static final byte[] CONTENT = "FAC-POS-test-only-unverified-fixture"
        .getBytes(StandardCharsets.UTF_8);

    private String digest(byte[] bytes) throws Exception {
        return HexFormat.of().formatHex(
            MessageDigest.getInstance("SHA-256").digest(bytes));
    }

    @Test void digestMatchMeansUnattestedOnlyAndStreamAlwaysCloses() throws Exception {
        class Tracked extends FilterInputStream {
            boolean closed;
            Tracked() { super(new ByteArrayInputStream(CONTENT)); }
            @Override public void close() throws IOException {
                closed = true;
                super.close();
            }
        }
        var stream = new Tracked();
        assertEquals(Outcome.CONTENT_HASH_MATCHED_UNATTESTED,
            ExternalEvidenceDigestAssessment.compare(stream, digest(CONTENT)));
        assertTrue(stream.closed);
    }

    @Test void wrongDeclaredHashOrDifferentContentCanNeverMatch() throws Exception {
        assertEquals(Outcome.DIGEST_MISMATCH,
            ExternalEvidenceDigestAssessment.compare(
                new ByteArrayInputStream(CONTENT), "0".repeat(64)));
        assertEquals(Outcome.DIGEST_MISMATCH,
            ExternalEvidenceDigestAssessment.compare(
                new ByteArrayInputStream("different".getBytes(StandardCharsets.UTF_8)),
                digest(CONTENT)));
    }

    @Test void zeroByteAndOversizedArtifactsFailClosed() throws Exception {
        assertEquals(Outcome.EMPTY_ARTIFACT,
            ExternalEvidenceDigestAssessment.compare(
                new ByteArrayInputStream(new byte[0]), digest(new byte[0])));
        byte[] exactlyMax = new byte[(int) ExternalEvidenceDigestAssessment.MAX_CONTENT_BYTES];
        assertEquals(Outcome.CONTENT_HASH_MATCHED_UNATTESTED,
            ExternalEvidenceDigestAssessment.compare(
                new ByteArrayInputStream(exactlyMax), digest(exactlyMax)));
        assertEquals(Outcome.SIZE_LIMIT_EXCEEDED,
            ExternalEvidenceDigestAssessment.compare(
                new ByteArrayInputStream(new byte[exactlyMax.length + 1]),
                digest(exactlyMax)));
    }

    @Test void partialReadOrRepeatedZeroReadIsNotEvidence() throws Exception {
        byte[] bytes = CONTENT.clone();
        InputStream broken = new ByteArrayInputStream(bytes) {
            private boolean first = true;
            @Override public synchronized int read(byte[] target, int off, int len) {
                if (first) {
                    first = false;
                    return super.read(target, off, Math.min(len, 3));
                }
                throw new java.io.UncheckedIOException(new IOException("transport broke"));
            }
        };
        // An unchecked storage failure must not be converted to a digest match.
        assertThrows(java.io.UncheckedIOException.class, () ->
            ExternalEvidenceDigestAssessment.compare(broken, digest(bytes)));
        InputStream ioBroken = new InputStream() {
            @Override public int read() throws IOException { throw new IOException("interrupted"); }
        };
        assertEquals(Outcome.READ_FAILED, ExternalEvidenceDigestAssessment.compare(
            ioBroken, digest(CONTENT)));
        InputStream zeroRead = new ByteArrayInputStream(CONTENT) {
            @Override public synchronized int read(byte[] b, int off, int len) {
                return 0;
            }
        };
        assertEquals(Outcome.READ_FAILED,
            ExternalEvidenceDigestAssessment.compare(zeroRead, digest(CONTENT)));
    }

    @Test void incorrectDeclaredDigestFormRejectedBeforeReading() {
        for (String bad : new String[]{"", "f".repeat(63), "A".repeat(64),
                "http://host", null}) {
            assertThrows(IllegalArgumentException.class, () ->
                ExternalEvidenceDigestAssessment.compare(
                    new ByteArrayInputStream(CONTENT), bad));
        }
        assertThrows(IllegalArgumentException.class, () ->
            ExternalEvidenceDigestAssessment.compare(null, "a".repeat(64)));
    }
}
