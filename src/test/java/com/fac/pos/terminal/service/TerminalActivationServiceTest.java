package com.fac.pos.terminal.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.terminal.entity.Terminal;
import com.fac.pos.terminal.entity.TerminalActivationRecord;
import com.fac.pos.terminal.entity.TerminalEnrollmentChallenge;
import com.fac.pos.terminal.entity.TerminalStatus;
import com.fac.pos.terminal.entity.TrustedTerminalDeviceKey;
import com.fac.pos.terminal.port.ProviderCredentialAuthority;
import com.fac.pos.terminal.port.TrustedTerminalKeyResolver;
import com.fac.pos.terminal.repository.TerminalActivationRepository;
import com.fac.pos.terminal.repository.TerminalEnrollmentChallengeRepository;
import com.fac.pos.terminal.repository.TerminalRepository;
import com.fac.pos.terminal.repository.TrustedTerminalDeviceKeyRepository;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.AccessDeniedException;

class TerminalActivationServiceTest {
    private final Instant now = Instant.parse("2026-11-15T12:00:00Z");
    private final Clock clock = Clock.fixed(now, ZoneOffset.UTC);
    private final UUID merchant = UUID.randomUUID();
    private final UUID store = UUID.randomUUID();
    private final UUID terminalId = UUID.randomUUID();
    private final UUID challengeId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();
    private final PosAuthorizationService auth = mock(PosAuthorizationService.class);
    private final TerminalRepository terminals = mock(TerminalRepository.class);
    private final TerminalEnrollmentChallengeRepository challenges =
        mock(TerminalEnrollmentChallengeRepository.class);
    private final TrustedTerminalDeviceKeyRepository keys =
        mock(TrustedTerminalDeviceKeyRepository.class);
    private final TerminalActivationRepository activations =
        mock(TerminalActivationRepository.class);
    private final TrustedTerminalKeyResolver keyResolver =
        mock(TrustedTerminalKeyResolver.class);
    private final ProviderCredentialAuthority provider =
        mock(ProviderCredentialAuthority.class);
    private final PosAuditService audit = mock(PosAuditService.class);

    private final String receipt = Base64.getUrlEncoder().withoutPadding()
        .encodeToString(new byte[64]);
    private Terminal terminal;
    private String fingerprint;
    private PublicKey trusted;

    private TerminalActivationService service(boolean enabled) {
        return new TerminalActivationService(auth, terminals, challenges, keys,
            activations, keyResolver, provider, audit, enabled, clock);
    }

    @BeforeEach
    void setup() throws Exception {
        var pair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        trusted = pair.getPublic();
        fingerprint = HexFormat.of().formatHex(
            MessageDigest.getInstance("SHA-256").digest(trusted.getEncoded()));

        when(auth.requireStorePermission("owner", merchant, store,
            PosPermission.MANAGE_TERMINALS))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(
                userId, merchant, store, MerchantRole.OWNER));
        terminal = new Terminal(terminalId, merchant, store, "POS-9", now.minusSeconds(100));
        when(terminals.lockByIdAndMerchantIdAndStoreId(terminalId, merchant, store))
            .thenReturn(Optional.of(terminal));

        var challenge = new TerminalEnrollmentChallenge(
            challengeId, merchant, store, terminalId, userId, "a".repeat(64),
            now.minusSeconds(60), now.plusSeconds(60));
        challenge.consume(now.minusSeconds(20), fingerprint);
        when(challenges.lockScoped(challengeId, merchant, store, terminalId))
            .thenReturn(Optional.of(challenge));

        var key = new TrustedTerminalDeviceKey(
            UUID.randomUUID(), merchant, store, terminalId,
            Base64.getEncoder().encodeToString(trusted.getEncoded()),
            fingerprint, "TEST_TRUSTED_ISSUER", "b".repeat(64), userId,
            now.minusSeconds(100), now.plusSeconds(3600), now.minusSeconds(50));
        when(keys.findByMerchantIdAndStoreIdAndTerminalIdAndRevokedAtIsNull(
            merchant, store, terminalId)).thenReturn(Optional.of(key));
        when(keyResolver.resolve(merchant, store, terminalId)).thenReturn(Optional.of(trusted));
    }

    @Test
    void disabledActivationAlwaysDeniesBeforeAuthorizationAndWrites() {
        assertThrows(AccessDeniedException.class, () ->
            service(false).activate("owner", merchant, store, terminalId, challengeId, receipt));
        assertEquals(TerminalStatus.PENDING, terminal.getStatus());
        verifyNoInteractions(activations, provider, audit);
    }

    @Test
    void defaultProviderDenialKeepsTerminalPending() {
        assertThrows(AccessDeniedException.class, () ->
            service(true).activate("owner", merchant, store, terminalId, challengeId, receipt));
        assertEquals(TerminalStatus.PENDING, terminal.getStatus());
        verify(activations, never()).saveAndFlush(any());
        verifyNoInteractions(audit);
    }

    @Test
    void independentlyVerifiedReceiptEnablesExactlyOneActivationInMockedTrustFixture() {
        when(provider.verifyProvisioning(eq(merchant), eq(store), eq(terminalId),
            eq(fingerprint), any(byte[].class))).thenReturn(Optional.of(
                new ProviderCredentialAuthority.VerifiedCredentialReceipt(
                    "SIGNED_PROVIDER_TEST", now.plusSeconds(600))));
        UUID recordId = service(true).activate("owner", merchant, store, terminalId,
            challengeId, receipt);
        assertNotNull(recordId);
        assertEquals(TerminalStatus.ACTIVE, terminal.getStatus());
        ArgumentCaptor<TerminalActivationRecord> saved =
            ArgumentCaptor.forClass(TerminalActivationRecord.class);
        verify(activations).saveAndFlush(saved.capture());
        assertEquals(recordId, saved.getValue().getId());
        assertEquals(challengeId, saved.getValue().getChallengeId());
        assertEquals(64, fingerprint.length());
        assertEquals("SIGNED_PROVIDER_TEST", saved.getValue().getProviderIssuer());
        assertEquals(64, saved.getValue().getProviderReceiptSha256().length());
        verify(audit).record(eq(merchant), eq(store), eq(terminalId), eq(userId),
            eq("TERMINAL_ACTIVATED"), eq(terminalId), isNull());
        assertThrows(AccessDeniedException.class, () ->
            service(true).activate("owner", merchant, store, terminalId, challengeId, receipt));
        verify(activations, times(1)).saveAndFlush(any());
    }

    @Test
    void wrongOrRotatedPublicKeyBlocksActivationWithoutProviderCall() throws Exception {
        var other = KeyPairGenerator.getInstance("Ed25519").generateKeyPair().getPublic();
        when(keyResolver.resolve(merchant, store, terminalId)).thenReturn(Optional.of(other));
        assertThrows(AccessDeniedException.class, () ->
            service(true).activate("owner", merchant, store, terminalId, challengeId, receipt));
        verifyNoInteractions(provider);
        assertEquals(TerminalStatus.PENDING, terminal.getStatus());
    }

    @Test
    void proofSignedByOldKeyCannotActivateWithNewKey() {
        var challenge = new TerminalEnrollmentChallenge(challengeId, merchant, store,
            terminalId, userId, "a".repeat(64), now.minusSeconds(40), now.plusSeconds(40));
        challenge.consume(now.minusSeconds(10), "c".repeat(64));
        when(challenges.lockScoped(challengeId, merchant, store, terminalId))
            .thenReturn(Optional.of(challenge));
        assertThrows(AccessDeniedException.class, () ->
            service(true).activate("owner", merchant, store, terminalId, challengeId, receipt));
        verifyNoInteractions(provider);
    }

    @Test
    void unconsumedProofIsRejected() {
        var challenge = new TerminalEnrollmentChallenge(challengeId, merchant, store,
            terminalId, userId, "a".repeat(64), now.minusSeconds(40), now.plusSeconds(40));
        when(challenges.lockScoped(challengeId, merchant, store, terminalId))
            .thenReturn(Optional.of(challenge));
        assertThrows(AccessDeniedException.class, () ->
            service(true).activate("owner", merchant, store, terminalId, challengeId, receipt));
        verifyNoInteractions(provider);
    }

    @Test
    void wrongScopeAndExpiredCredentialsAreDenied() {
        when(auth.requireStorePermission(eq("owner"), any(UUID.class), eq(store),
            eq(PosPermission.MANAGE_TERMINALS)))
            .thenAnswer(invocation -> {
                if (!merchant.equals(invocation.getArgument(1))) {
                    throw new AccessDeniedException("Cross tenant denied");
                }
                return new PosAuthorizationService.AuthorizedStore(
                    userId, merchant, store, MerchantRole.OWNER);
            });
        assertThrows(AccessDeniedException.class, () ->
            service(true).activate("owner", UUID.randomUUID(), store, terminalId,
                challengeId, receipt));
        when(provider.verifyProvisioning(eq(merchant), eq(store), eq(terminalId),
            eq(fingerprint), any(byte[].class))).thenReturn(Optional.of(
                new ProviderCredentialAuthority.VerifiedCredentialReceipt(
                    "PROVIDER", now.minusSeconds(1))));
        assertThrows(AccessDeniedException.class, () ->
            service(true).activate("owner", merchant, store, terminalId, challengeId, receipt));
        assertEquals(TerminalStatus.PENDING, terminal.getStatus());
    }

    @Test
    void inconsistentAuthorizedOwnerOrLockedTerminalNeverReachesProvider() {
        when(auth.requireStorePermission("owner", merchant, store, PosPermission.MANAGE_TERMINALS))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(userId, merchant, UUID.randomUUID(), MerchantRole.OWNER));
        assertThrows(AccessDeniedException.class, () ->
            service(true).activate("owner", merchant, store, terminalId, challengeId, receipt));
        when(auth.requireStorePermission("owner", merchant, store, PosPermission.MANAGE_TERMINALS))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(userId, merchant, store, MerchantRole.OWNER));
        for (String field : new String[]{"id","merchantId","storeId"}) {
            var original = org.springframework.test.util.ReflectionTestUtils.getField(terminal, field);
            org.springframework.test.util.ReflectionTestUtils.setField(terminal, field, UUID.randomUUID());
            assertThrows(AccessDeniedException.class, () ->
                service(true).activate("owner", merchant, store, terminalId, challengeId, receipt));
            org.springframework.test.util.ReflectionTestUtils.setField(terminal, field, original);
        }
        assertEquals(TerminalStatus.PENDING, terminal.getStatus());
        verifyNoInteractions(provider, audit);
        verify(activations, never()).saveAndFlush(any());
    }

    @Test
    void mismatchedConsumedChallengeAndImpossibleTimelineCannotActivate() {
        var challenge = challenges.lockScoped(challengeId, merchant, store, terminalId).orElseThrow();
        for (String field : new String[]{"id","merchantId","storeId","terminalId"}) {
            var original = org.springframework.test.util.ReflectionTestUtils.getField(challenge, field);
            org.springframework.test.util.ReflectionTestUtils.setField(challenge, field, UUID.randomUUID());
            assertThrows(AccessDeniedException.class, () ->
                service(true).activate("owner", merchant, store, terminalId, challengeId, receipt));
            org.springframework.test.util.ReflectionTestUtils.setField(challenge, field, original);
        }
        org.springframework.test.util.ReflectionTestUtils.setField(challenge, "issuedAt", now.minusSeconds(10));
        assertThrows(AccessDeniedException.class, () ->
            service(true).activate("owner", merchant, store, terminalId, challengeId, receipt));
        assertEquals(TerminalStatus.PENDING, terminal.getStatus());
        verifyNoInteractions(provider, audit);
        verify(activations, never()).saveAndFlush(any());
    }

    @Test
    void mismatchedOrRevokedTrustedKeyCannotActivateEvenWhenFingerprintMatches() {
        var key = keys.findByMerchantIdAndStoreIdAndTerminalIdAndRevokedAtIsNull(
            merchant, store, terminalId).orElseThrow();
        for (String field : new String[]{"merchantId","storeId","terminalId"}) {
            var original = org.springframework.test.util.ReflectionTestUtils.getField(key, field);
            org.springframework.test.util.ReflectionTestUtils.setField(key, field, UUID.randomUUID());
            assertThrows(AccessDeniedException.class, () ->
                service(true).activate("owner", merchant, store, terminalId, challengeId, receipt));
            org.springframework.test.util.ReflectionTestUtils.setField(key, field, original);
        }
        org.springframework.test.util.ReflectionTestUtils.setField(key, "revokedAt", now.minusSeconds(1));
        assertThrows(AccessDeniedException.class, () ->
            service(true).activate("owner", merchant, store, terminalId, challengeId, receipt));
        assertEquals(TerminalStatus.PENDING, terminal.getStatus());
        verifyNoInteractions(keyResolver, provider, audit);
        verify(activations, never()).saveAndFlush(any());
    }

    @Test
    void ownerRoleRequiredRegardlessOfManagerTerminalPermission() {
        when(auth.requireStorePermission("owner", merchant, store,
            PosPermission.MANAGE_TERMINALS))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(
                userId, merchant, store, MerchantRole.MANAGER));
        assertThrows(AccessDeniedException.class, () ->
            service(true).activate("owner", merchant, store, terminalId, challengeId, receipt));
        verifyNoInteractions(provider);
        assertEquals(TerminalStatus.PENDING, terminal.getStatus());
    }
}
