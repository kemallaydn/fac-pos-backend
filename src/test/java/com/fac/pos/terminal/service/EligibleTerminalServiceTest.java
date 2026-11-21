package com.fac.pos.terminal.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.terminal.entity.Terminal;
import com.fac.pos.terminal.entity.TerminalStatus;
import com.fac.pos.terminal.repository.TerminalRepository;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

class EligibleTerminalServiceTest {
    private final PosAuthorizationService authorization = mock(PosAuthorizationService.class);
    private final TerminalRepository terminals = mock(TerminalRepository.class);
    private final EligibleTerminalService service = new EligibleTerminalService(authorization, terminals);
    private final UUID merchant = UUID.randomUUID();
    private final UUID store = UUID.randomUUID();
    private final UUID user = UUID.randomUUID();

    @Test
    void deniesUnauthorizedStoreBeforeTerminalEnumeration() {
        when(authorization.requireStorePermission("user", merchant, store, PosPermission.SELL))
            .thenThrow(new AccessDeniedException("denied"));
        assertThrows(AccessDeniedException.class, () -> service.eligible("user", merchant, store));
        verifyNoInteractions(terminals);
    }

    @Test
    void showsOnlyCurrentTrustedActiveTerminalsInDeterministicRepositoryOrder() {
        UUID allowedId = UUID.randomUUID();
        UUID revokedId = UUID.randomUUID();
        when(authorization.requireStorePermission("user", merchant, store, PosPermission.SELL))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(user, merchant, store, MerchantRole.CASHIER));
        Terminal trusted = mock(Terminal.class);
        when(trusted.getId()).thenReturn(allowedId);
        when(trusted.getCode()).thenReturn("POS-01");
        Terminal revoked = mock(Terminal.class);
        when(revoked.getId()).thenReturn(revokedId);
        when(terminals.findTop100ByMerchantIdAndStoreIdAndStatusOrderByCodeAsc(
            merchant, store, TerminalStatus.ACTIVE)).thenReturn(List.of(trusted, revoked));
        when(authorization.requireActiveTerminalForSale("user", merchant, store, revokedId))
            .thenThrow(new AccessDeniedException("expired/revoked"));

        var result = service.eligible("user", merchant, store);
        assertEquals(1, result.terminals().size());
        assertEquals(allowedId, result.terminals().getFirst().id());
        assertEquals("POS-01", result.terminals().getFirst().code());
        verify(authorization).requireActiveTerminalForSale("user", merchant, store, allowedId);
        verify(authorization).requireActiveTerminalForSale("user", merchant, store, revokedId);
    }

    @Test
    void returnsEmptyWhenAuthorizedStoreHasNoEligibleTerminals() {
        when(authorization.requireStorePermission("user", merchant, store, PosPermission.SELL))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(user, merchant, store, MerchantRole.OWNER));
        when(terminals.findTop100ByMerchantIdAndStoreIdAndStatusOrderByCodeAsc(
            merchant, store, TerminalStatus.ACTIVE)).thenReturn(List.of());
        assertTrue(service.eligible("user", merchant, store).terminals().isEmpty());
    }
}
