package com.fac.pos.pricing.model;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/** SHA-256 byte consistency, never proof of an issuer or tax/price approval. */
class BoundedEvidenceDigestTest {
    @Test
    void computesCanonicalSha256AndMatchesInConstantTime() {
        var digest = BoundedEvidenceDigest.sha256("abc".getBytes(StandardCharsets.UTF_8));
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            digest);
        assertTrue(BoundedEvidenceDigest.matches(digest, digest));
        assertFalse(BoundedEvidenceDigest.matches(digest, "0".repeat(64)));
    }

    @Test
    void failsClosedOnMalformedOrUnboundedContents() {
        assertThrows(IllegalArgumentException.class,
            () -> BoundedEvidenceDigest.sha256(null));
        assertThrows(IllegalArgumentException.class,
            () -> BoundedEvidenceDigest.sha256(new byte[0]));
        assertThrows(IllegalArgumentException.class,
            () -> BoundedEvidenceDigest.sha256(
                new byte[BoundedEvidenceDigest.MAX_BYTES + 1]));
        assertEquals(64, BoundedEvidenceDigest.sha256(
            new byte[BoundedEvidenceDigest.MAX_BYTES]).length());
        for (String bad : java.util.List.of("A".repeat(64), "x".repeat(64), "a".repeat(63))) {
            assertThrows(IllegalArgumentException.class,
                () -> BoundedEvidenceDigest.matches(bad, "f".repeat(64)));
        }
    }
}
