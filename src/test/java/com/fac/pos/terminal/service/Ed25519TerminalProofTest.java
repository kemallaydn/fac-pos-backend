package com.fac.pos.terminal.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.security.KeyPairGenerator;
import java.security.Signature;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class Ed25519TerminalProofTest {
    @Test
    void domainSeparatedScopeAndExpiryCannotBeSwapped() throws Exception {
        var pair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        UUID merchant = UUID.randomUUID();
        UUID store = UUID.randomUUID();
        UUID device = UUID.randomUUID();
        UUID challenge = UUID.randomUUID();
        String nonce = Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[32]);
        Instant expiry = Instant.parse("2026-11-15T12:02:00Z");
        byte[] payload = Ed25519TerminalProof.payload(
            merchant, store, device, challenge, nonce, expiry);
        Signature signer = Signature.getInstance("Ed25519");
        signer.initSign(pair.getPrivate());
        signer.update(payload);
        String signature = Base64.getUrlEncoder().withoutPadding().encodeToString(signer.sign());

        assertTrue(Ed25519TerminalProof.verify(pair.getPublic(), payload, signature));
        assertFalse(Ed25519TerminalProof.verify(pair.getPublic(),
            Ed25519TerminalProof.payload(merchant, store, UUID.randomUUID(), challenge, nonce, expiry),
            signature));
        assertFalse(Ed25519TerminalProof.verify(pair.getPublic(),
            Ed25519TerminalProof.payload(merchant, store, device, challenge, nonce, expiry.plusSeconds(1)),
            signature));
        assertFalse(Ed25519TerminalProof.verify(pair.getPublic(), payload, "!!invalid!!"));
        assertFalse(Ed25519TerminalProof.verify(null, payload, signature));
    }

    @Test
    void rejectsNonCanonicalNonce() {
        assertThrows(IllegalArgumentException.class, () -> Ed25519TerminalProof.sha256("short"));
        assertThrows(IllegalArgumentException.class, () -> Ed25519TerminalProof.sha256("a".repeat(43)));
    }
}
