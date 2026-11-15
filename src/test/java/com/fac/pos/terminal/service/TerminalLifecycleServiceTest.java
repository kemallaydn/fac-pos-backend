package com.fac.pos.terminal.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.terminal.entity.Terminal;
import com.fac.pos.terminal.entity.TerminalStatus;
import com.fac.pos.terminal.entity.TerminalCredentialRevocation;
import com.fac.pos.terminal.entity.TrustedTerminalDeviceKey;
import com.fac.pos.terminal.repository.TerminalRepository;
import com.fac.pos.terminal.repository.TrustedTerminalDeviceKeyRepository;
import com.fac.pos.terminal.repository.TerminalCredentialRevocationRepository;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

class TerminalLifecycleServiceTest {
    private final UUID merchant = UUID.randomUUID();
    private final UUID store = UUID.randomUUID();
    private final UUID actor = UUID.randomUUID();
    private final TerminalRepository terminals = mock(TerminalRepository.class);
    private final TrustedTerminalDeviceKeyRepository keys =
        mock(TrustedTerminalDeviceKeyRepository.class);
    private final TerminalCredentialRevocationRepository revocations =
        mock(TerminalCredentialRevocationRepository.class);
    private final PosAuthorizationService authorization = mock(PosAuthorizationService.class);
    private final PosAuditService audit = mock(PosAuditService.class);
    private final TerminalLifecycleService service = new TerminalLifecycleService(
        terminals, keys, revocations, authorization, audit);

    private void authorize() {
        when(authorization.requireStorePermission("owner-identity", merchant, store,
            PosPermission.MANAGE_TERMINALS))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(
                actor, merchant, store, MerchantRole.OWNER));
    }

    @Test
    void registeringTerminalAlwaysStartsPendingAndAudits() {
        authorize();
        when(terminals.save(any(Terminal.class))).thenAnswer(i -> i.getArgument(0));
        UUID id = service.registerPending("owner-identity", merchant, store, "POS-01");

        var capture = org.mockito.ArgumentCaptor.forClass(Terminal.class);
        verify(terminals).save(capture.capture());
        assertEquals(TerminalStatus.PENDING, capture.getValue().getStatus());
        assertEquals(id, capture.getValue().getId());
        verify(audit).record(eq(merchant), eq(store), eq(id), eq(actor),
            eq("TERMINAL_REGISTERED"), eq(id), isNull());
    }

    @Test
    void revocationIsPermanentAndScoped() {
        authorize();
        UUID id = UUID.randomUUID();
        Terminal terminal = new Terminal(id, merchant, store, "POS-02", Instant.now());
        when(terminals.lockByIdAndMerchantIdAndStoreId(id, merchant, store))
            .thenReturn(Optional.of(terminal));
        service.revoke("owner-identity", merchant, store, id);
        assertEquals(TerminalStatus.REVOKED, terminal.getStatus());
        var intent = org.mockito.ArgumentCaptor.forClass(TerminalCredentialRevocation.class);
        verify(revocations).saveAndFlush(intent.capture());
        assertEquals(id, intent.getValue().getTerminalId());
        assertEquals(merchant, intent.getValue().getMerchantId());
        assertEquals(TerminalCredentialRevocation.Status.PENDING, intent.getValue().getStatus());
        assertThrows(IllegalStateException.class, () ->
            service.revoke("owner-identity", merchant, store, id));
        verify(audit, times(1)).record(eq(merchant), eq(store), eq(id), eq(actor),
            eq("TERMINAL_REVOKED"), eq(id), isNull());
    }

    @Test
    void cannotRevokeAnotherStoresTerminal() {
        authorize();
        UUID id = UUID.randomUUID();
        assertThrows(AccessDeniedException.class, () ->
            service.revoke("owner-identity", merchant, store, id));
        verifyNoInteractions(audit, keys, revocations);
    }

    @Test
    void revokingTerminalAlsoRevokesTrustedKeyAndQueuesRemoteCleanup() {
        authorize();
        UUID id = UUID.randomUUID();
        var terminal = new Terminal(id, merchant, store, "POS-02", Instant.now().minusSeconds(5));
        when(terminals.lockByIdAndMerchantIdAndStoreId(id, merchant, store))
            .thenReturn(Optional.of(terminal));
        var key = new TrustedTerminalDeviceKey(UUID.randomUUID(), merchant, store, id,
            "MCowBQYDK2VwAyEA", "a".repeat(64), "TEST_ISSUER", "b".repeat(64),
            actor, Instant.now().minusSeconds(120), Instant.now().plusSeconds(300),
            Instant.now().minusSeconds(5));
        when(keys.findByMerchantIdAndStoreIdAndTerminalIdAndRevokedAtIsNull(
            merchant, store, id)).thenReturn(Optional.of(key));

        service.revoke("owner-identity", merchant, store, id);

        assertEquals(TerminalStatus.REVOKED, terminal.getStatus());
        org.junit.jupiter.api.Assertions.assertNotNull(key.getRevokedAt());
        verify(revocations).saveAndFlush(any(TerminalCredentialRevocation.class));
        verify(audit).record(eq(merchant), eq(store), eq(id), eq(actor),
            eq("DEVICE_KEY_REVOKED"), eq(id), isNull());
        verify(audit).record(eq(merchant), eq(store), eq(id), eq(actor),
            eq("TERMINAL_REVOKED"), eq(id), isNull());
    }

    @Test
    void malformedCodeIsRejected() {
        assertThrows(IllegalArgumentException.class, () ->
            service.registerPending("owner-identity", merchant, store, "POS-01 | dangerous"));
        verifyNoInteractions(terminals, keys, revocations, audit);
    }
}
