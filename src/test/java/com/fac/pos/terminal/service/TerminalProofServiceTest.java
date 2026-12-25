package com.fac.pos.terminal.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.terminal.entity.Terminal;
import com.fac.pos.terminal.entity.TerminalEnrollmentChallenge;
import com.fac.pos.terminal.entity.TerminalStatus;
import com.fac.pos.terminal.port.TrustedTerminalKeyResolver;
import com.fac.pos.terminal.repository.TerminalEnrollmentChallengeRepository;
import com.fac.pos.terminal.repository.TerminalRepository;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.security.Signature;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.AccessDeniedException;

class TerminalProofServiceTest {
    private final UUID merchantId = UUID.randomUUID();
    private final UUID storeId = UUID.randomUUID();
    private final UUID terminalId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();
    private final Instant now = Instant.parse("2026-11-15T12:00:00Z");
    private final PosAuthorizationService auth = mock(PosAuthorizationService.class);
    private final TerminalRepository terminals = mock(TerminalRepository.class);
    private final TerminalEnrollmentChallengeRepository challenges =
        mock(TerminalEnrollmentChallengeRepository.class);
    private final TrustedTerminalKeyResolver keys = mock(TrustedTerminalKeyResolver.class);
    private final PosAuditService audit = mock(PosAuditService.class);
    private final TerminalProofService service = new TerminalProofService(
        auth, terminals, challenges, keys, audit,
        Clock.fixed(now, ZoneOffset.UTC), new SecureRandom());

    private Terminal pending() {
        Terminal terminal = new Terminal(terminalId, merchantId, storeId, "POS-1", now);
        when(terminals.lockByIdAndMerchantIdAndStoreId(terminalId, merchantId, storeId))
            .thenReturn(Optional.of(terminal));
        return terminal;
    }

    private TerminalProofService.IssuedChallenge issue() {
        when(auth.requireStorePermission("owner-identity", merchantId, storeId,
            PosPermission.MANAGE_TERMINALS)).thenReturn(
                new PosAuthorizationService.AuthorizedStore(
                    userId, merchantId, storeId, MerchantRole.OWNER));
        return service.issue("owner-identity", merchantId, storeId, terminalId);
    }

    private TerminalEnrollmentChallenge savedChallenge() {
        ArgumentCaptor<TerminalEnrollmentChallenge> capture =
            ArgumentCaptor.forClass(TerminalEnrollmentChallenge.class);
        verify(challenges).saveAndFlush(capture.capture());
        var challenge = capture.getValue();
        when(challenges.lockScoped(challenge.getId(), merchantId, storeId, terminalId))
            .thenReturn(Optional.of(challenge));
        return challenge;
    }

    private static KeyPair keyPair() throws Exception {
        return KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
    }

    private static String sign(KeyPair kp, byte[] payload) throws Exception {
        Signature signer = Signature.getInstance("Ed25519");
        signer.initSign(kp.getPrivate());
        signer.update(payload);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(signer.sign());
    }

    @Test
    void oneTimeTrustedProofSucceedsWithoutActivatingTerminal() throws Exception {
        Terminal terminal = pending();
        var issued = issue();
        var stored = savedChallenge();
        assertNotNull(stored.getNonceSha256());
        assertEquals(64, stored.getNonceSha256().length());
        assertEquals(now.plusSeconds(120), issued.expiresAt());
        assertEquals(stored.getNonceSha256(), Ed25519TerminalProof.sha256(issued.nonceBase64Url()));

        KeyPair kp = keyPair();
        when(keys.resolve(merchantId, storeId, terminalId)).thenReturn(Optional.of(kp.getPublic()));
        String signature = sign(kp, Ed25519TerminalProof.payload(
            merchantId, storeId, terminalId, issued.id(), issued.nonceBase64Url(), issued.expiresAt()));

        var verified = service.verify(merchantId, storeId, terminalId, issued.id(),
            issued.nonceBase64Url(), signature);
        assertEquals(terminalId, verified.terminalId());
        assertEquals(now, stored.getConsumedAt());
        assertEquals(64, stored.getVerifiedKeyFingerprintSha256().length());
        assertEquals(TerminalStatus.PENDING, terminal.getStatus(),
            "Proof of possession must NOT automatically activate the terminal");
        verify(audit).record(eq(merchantId), eq(storeId), eq(terminalId), isNull(),
            eq("DEVICE_PROOF_VERIFIED"), eq(terminalId), isNull());

        assertThrows(AccessDeniedException.class, () ->
            service.verify(merchantId, storeId, terminalId, issued.id(),
                issued.nonceBase64Url(), signature));
    }

    @Test
    void issueCanonicalizesDatabasePrecisionWithoutChangingV1SignedExpiry() throws Exception {
        var boundary = Instant.parse("2026-11-15T12:00:00.999999999Z");
        var precisionSafe = new TerminalProofService(auth, terminals, challenges, keys, audit,
            Clock.fixed(boundary, ZoneOffset.UTC), new SecureRandom());
        pending();
        when(auth.requireStorePermission("owner-identity", merchantId, storeId, PosPermission.MANAGE_TERMINALS))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(userId, merchantId, storeId, MerchantRole.OWNER));
        var issued = precisionSafe.issue("owner-identity", merchantId, storeId, terminalId);
        var stored = savedChallenge();
        assertEquals(Instant.parse("2026-11-15T12:02:00.999999Z"), issued.expiresAt());
        assertEquals(issued.expiresAt(), stored.getExpiresAt());
        assertEquals(boundary.truncatedTo(java.time.temporal.ChronoUnit.MICROS), stored.getIssuedAt());
        KeyPair pair = keyPair();
        when(keys.resolve(merchantId, storeId, terminalId)).thenReturn(Optional.of(pair.getPublic()));
        String signature = sign(pair, Ed25519TerminalProof.payload(merchantId, storeId,
            terminalId, issued.id(), issued.nonceBase64Url(), issued.expiresAt()));
        var verified = precisionSafe.verify(merchantId, storeId, terminalId, issued.id(), issued.nonceBase64Url(), signature);
        assertEquals(boundary.truncatedTo(java.time.temporal.ChronoUnit.MICROS), verified.verifiedAt());
        assertEquals(verified.verifiedAt(), stored.getConsumedAt());
    }

    @Test
    void wrongStoredChallengeScopeAndMalformedDigestCannotReachTrustedKeyResolver() {
        pending();
        var issued = issue();
        var stored = savedChallenge();
        clearInvocations(audit);
        for (String field : new String[]{"id","merchantId","storeId","terminalId"}) {
            var original = org.springframework.test.util.ReflectionTestUtils.getField(stored, field);
            org.springframework.test.util.ReflectionTestUtils.setField(stored, field, UUID.randomUUID());
            assertThrows(AccessDeniedException.class, () -> service.verify(merchantId, storeId, terminalId,
                issued.id(), issued.nonceBase64Url(), "bad"));
            org.springframework.test.util.ReflectionTestUtils.setField(stored, field, original);
        }
        org.springframework.test.util.ReflectionTestUtils.setField(stored, "nonceSha256", "not-hex");
        assertThrows(AccessDeniedException.class, () -> service.verify(merchantId, storeId, terminalId,
            issued.id(), issued.nonceBase64Url(), "bad"));
        assertNull(stored.getConsumedAt());
        verifyNoInteractions(keys, audit);
    }

    @Test
    void untrustedKeyAndWrongSignatureFailClosed() throws Exception {
        pending();
        var issued = issue();
        var stored = savedChallenge();
        KeyPair kp = keyPair();
        String signature = sign(kp, Ed25519TerminalProof.payload(
            merchantId, storeId, terminalId, issued.id(), issued.nonceBase64Url(), issued.expiresAt()));
        assertThrows(AccessDeniedException.class, () ->
            service.verify(merchantId, storeId, terminalId, issued.id(),
                issued.nonceBase64Url(), signature));
        assertNull(stored.getConsumedAt());

        when(keys.resolve(merchantId, storeId, terminalId))
            .thenReturn(Optional.of(keyPair().getPublic()));
        assertThrows(AccessDeniedException.class, () ->
            service.verify(merchantId, storeId, terminalId, issued.id(),
                issued.nonceBase64Url(), signature));
        assertNull(stored.getConsumedAt());
        verify(audit, never()).record(eq(merchantId), eq(storeId), eq(terminalId),
            isNull(), eq("DEVICE_PROOF_VERIFIED"), eq(terminalId), isNull());
    }

    @Test
    void wrongNonceAndCrossTenantScopeCannotConsume() throws Exception {
        pending();
        var issued = issue();
        var stored = savedChallenge();
        String wrongNonce = Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[32]);
        assertThrows(AccessDeniedException.class, () ->
            service.verify(merchantId, storeId, terminalId, issued.id(), wrongNonce, "bad"));
        assertThrows(AccessDeniedException.class, () ->
            service.verify(UUID.randomUUID(), storeId, terminalId, issued.id(),
                issued.nonceBase64Url(), "bad"));
        assertNull(stored.getConsumedAt());
        verifyNoInteractions(keys);
    }

    @Test
    void expiredChallengeIsRejectedBeforeSignatureVerification() {
        pending();
        UUID id = UUID.randomUUID();
        String nonce = Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[32]);
        var expired = new TerminalEnrollmentChallenge(id, merchantId, storeId, terminalId,
            userId, Ed25519TerminalProof.sha256(nonce), now.minusSeconds(200),
            now.minusSeconds(80));
        when(challenges.lockScoped(id, merchantId, storeId, terminalId))
            .thenReturn(Optional.of(expired));
        assertThrows(AccessDeniedException.class, () ->
            service.verify(merchantId, storeId, terminalId, id, nonce, "signature"));
        verifyNoInteractions(keys, audit);
    }

    @Test
    void revokedTerminalCannotIssueNewChallenge() {
        Terminal revoked = new Terminal(terminalId, merchantId, storeId, "POS-1", now);
        revoked.revoke(now);
        when(terminals.lockByIdAndMerchantIdAndStoreId(terminalId, merchantId, storeId))
            .thenReturn(Optional.of(revoked));
        when(auth.requireStorePermission("owner-identity", merchantId, storeId,
            PosPermission.MANAGE_TERMINALS)).thenReturn(
                new PosAuthorizationService.AuthorizedStore(
                    userId, merchantId, storeId, MerchantRole.OWNER));
        assertThrows(AccessDeniedException.class, () ->
            service.issue("owner-identity", merchantId, storeId, terminalId));
        verifyNoInteractions(challenges, audit);
    }

    @Test
    void unauthorizedActorCannotIssueChallenge() {
        when(auth.requireStorePermission("other-identity", merchantId, storeId,
            PosPermission.MANAGE_TERMINALS)).thenThrow(
                new AccessDeniedException("POS access denied"));
        assertThrows(AccessDeniedException.class, () ->
            service.issue("other-identity", merchantId, storeId, terminalId));
        verifyNoInteractions(terminals, challenges, audit);
    }
}
