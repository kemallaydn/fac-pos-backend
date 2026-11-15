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
import com.fac.pos.terminal.repository.TerminalRepository;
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
    private final PosAuthorizationService authorization = mock(PosAuthorizationService.class);
    private final PosAuditService audit = mock(PosAuditService.class);
    private final TerminalLifecycleService service = new TerminalLifecycleService(
        terminals, authorization, audit);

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
        assertThrows(IllegalStateException.class, () ->
            terminal.activateAfterVerifiedAttestation(Instant.now()));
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
        verifyNoInteractions(audit);
    }

    @Test
    void malformedCodeIsRejected() {
        assertThrows(IllegalArgumentException.class, () ->
            service.registerPending("owner-identity", merchant, store, "POS-01 | dangerous"));
        verifyNoInteractions(terminals, audit);
    }
}
