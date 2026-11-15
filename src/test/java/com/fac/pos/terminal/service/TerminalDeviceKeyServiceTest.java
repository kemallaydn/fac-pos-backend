package com.fac.pos.terminal.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.terminal.entity.Terminal;
import com.fac.pos.terminal.entity.TrustedTerminalDeviceKey;
import com.fac.pos.terminal.port.DeviceAttestationAuthority;
import com.fac.pos.terminal.repository.TerminalRepository;
import com.fac.pos.terminal.repository.TrustedTerminalDeviceKeyRepository;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.AccessDeniedException;

class TerminalDeviceKeyServiceTest {
    private final UUID merchant = UUID.randomUUID();
    private final UUID store = UUID.randomUUID();
    private final UUID terminal = UUID.randomUUID();
    private final UUID actor = UUID.randomUUID();
    private final PosAuthorizationService auth = mock(PosAuthorizationService.class);
    private final TerminalRepository terminals = mock(TerminalRepository.class);
    private final TrustedTerminalDeviceKeyRepository keys = mock(TrustedTerminalDeviceKeyRepository.class);
    private final DeviceAttestationAuthority authority = mock(DeviceAttestationAuthority.class);
    private final PosAuditService audit = mock(PosAuditService.class);
    private final TerminalDeviceKeyService service =
        new TerminalDeviceKeyService(auth, terminals, keys, authority, audit);
    private final String signedEvidence = Base64.getUrlEncoder().withoutPadding()
        .encodeToString(new byte[64]);

    private void allow(MerchantRole role) {
        when(auth.requireStorePermission("actor-identity", merchant, store,
            PosPermission.MANAGE_TERMINALS)).thenReturn(
                new PosAuthorizationService.AuthorizedStore(actor, merchant, store, role));
        Terminal pending = new Terminal(terminal, merchant, store, "POS-001", Instant.now());
        when(terminals.lockByIdAndMerchantIdAndStoreId(terminal, merchant, store))
            .thenReturn(Optional.of(pending));
    }

    private void approvedEvidence() throws Exception {
        String spki = Base64.getEncoder().encodeToString(
            KeyPairGenerator.getInstance("Ed25519").generateKeyPair().getPublic().getEncoded());
        when(authority.verify(eq(merchant), eq(store), eq(terminal), any(byte[].class)))
            .thenReturn(Optional.of(new DeviceAttestationAuthority.AttestedPublicKey(
                spki, "TRUSTED_MOCK_ISSUER", Instant.now().minusSeconds(60),
                Instant.now().plusSeconds(3600))));
    }

    @Test
    void onlyExternallyApprovedKeyCanBeAdmittedAndAudited() throws Exception {
        allow(MerchantRole.OWNER);
        approvedEvidence();
        UUID keyId = service.admit("actor-identity", merchant, store, terminal, signedEvidence);
        ArgumentCaptor<TrustedTerminalDeviceKey> capture =
            ArgumentCaptor.forClass(TrustedTerminalDeviceKey.class);
        verify(keys).saveAndFlush(capture.capture());
        assertEquals(keyId, capture.getValue().getId());
        assertEquals(64, capture.getValue().getKeyFingerprintSha256().length());
        assertEquals("TRUSTED_MOCK_ISSUER", capture.getValue().getAttestationIssuer());
        verify(audit).record(eq(merchant), eq(store), eq(terminal), eq(actor),
            eq("DEVICE_KEY_ADMITTED"), eq(terminal), isNull());
    }

    @Test
    void defaultDenyAttestationCannotRegisterSelfSelectedKey() {
        allow(MerchantRole.OWNER);
        assertThrows(AccessDeniedException.class,
            () -> service.admit("actor-identity", merchant, store, terminal, signedEvidence));
        verify(keys, never()).saveAndFlush(any());
        verifyNoInteractions(audit);
    }

    @Test
    void managerCannotAdmitKeyEvenWithExternalProof() throws Exception {
        allow(MerchantRole.MANAGER);
        approvedEvidence();
        assertThrows(AccessDeniedException.class,
            () -> service.admit("actor-identity", merchant, store, terminal, signedEvidence));
        verifyNoInteractions(authority, keys, audit);
    }

    @Test
    void existingActiveKeyCannotBeReplacedWithoutRevocation() throws Exception {
        allow(MerchantRole.OWNER);
        var existing = mock(TrustedTerminalDeviceKey.class);
        when(keys.findByMerchantIdAndStoreIdAndTerminalIdAndRevokedAtIsNull(merchant, store, terminal))
            .thenReturn(Optional.of(existing));
        assertThrows(AccessDeniedException.class,
            () -> service.admit("actor-identity", merchant, store, terminal, signedEvidence));
        verifyNoInteractions(authority);
        verify(keys, never()).saveAndFlush(any());
    }

    @Test
    void revokedTerminalCannotAdmitTrustKey() {
        allow(MerchantRole.OWNER);
        Terminal revoked = new Terminal(terminal, merchant, store, "POS-001", Instant.now());
        revoked.revoke(Instant.now());
        when(terminals.lockByIdAndMerchantIdAndStoreId(terminal, merchant, store))
            .thenReturn(Optional.of(revoked));
        assertThrows(AccessDeniedException.class,
            () -> service.admit("actor-identity", merchant, store, terminal, signedEvidence));
        verifyNoInteractions(authority);
    }

    @Test
    void revocationImmediatelyInvalidatesBindingAndWritesAudit() throws Exception {
        allow(MerchantRole.OWNER);
        approvedEvidence();
        service.admit("actor-identity", merchant, store, terminal, signedEvidence);
        ArgumentCaptor<TrustedTerminalDeviceKey> capture =
            ArgumentCaptor.forClass(TrustedTerminalDeviceKey.class);
        verify(keys).saveAndFlush(capture.capture());
        var persisted = capture.getValue();
        when(keys.findByMerchantIdAndStoreIdAndTerminalIdAndRevokedAtIsNull(merchant, store, terminal))
            .thenReturn(Optional.of(persisted), Optional.empty());
        assertTrue(service.revoke("actor-identity", merchant, store, terminal));
        assertTrue(persisted.getRevokedAt() != null);
        assertFalse(service.revoke("actor-identity", merchant, store, terminal));
        verify(audit).record(eq(merchant), eq(store), eq(terminal), eq(actor),
            eq("DEVICE_KEY_REVOKED"), eq(terminal), isNull());
    }

    @Test
    void invalidAttestationMetadataIsRejected() throws Exception {
        allow(MerchantRole.OWNER);
        String spki = Base64.getEncoder().encodeToString(
            KeyPairGenerator.getInstance("Ed25519").generateKeyPair().getPublic().getEncoded());
        when(authority.verify(eq(merchant), eq(store), eq(terminal), any(byte[].class)))
            .thenReturn(Optional.of(new DeviceAttestationAuthority.AttestedPublicKey(
                spki, "untrusted issuer with spaces", Instant.now().minusSeconds(30),
                Instant.now().plusSeconds(60))));
        assertThrows(AccessDeniedException.class,
            () -> service.admit("actor-identity", merchant, store, terminal, signedEvidence));
        verify(keys, never()).saveAndFlush(any());
    }
}
