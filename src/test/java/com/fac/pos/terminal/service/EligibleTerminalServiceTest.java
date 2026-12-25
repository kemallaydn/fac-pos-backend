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
        when(trusted.getMerchantId()).thenReturn(merchant);
        when(trusted.getStoreId()).thenReturn(store);
        when(trusted.getStatus()).thenReturn(TerminalStatus.ACTIVE);
        when(trusted.getCode()).thenReturn("POS-01");
        Terminal revoked = mock(Terminal.class);
        when(revoked.getId()).thenReturn(revokedId);
        when(revoked.getMerchantId()).thenReturn(merchant);
        when(revoked.getStoreId()).thenReturn(store);
        when(revoked.getStatus()).thenReturn(TerminalStatus.ACTIVE);
        when(revoked.getCode()).thenReturn("POS-02");
        when(terminals.findTop100ByMerchantIdAndStoreIdAndStatusOrderByCodeAsc(
            merchant, store, TerminalStatus.ACTIVE)).thenReturn(List.of(trusted, revoked));
        when(authorization.requireActiveTerminalForSale("user", merchant, store, allowedId))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(user, merchant, store, MerchantRole.CASHIER));
        when(authorization.requireActiveTerminalForSale("user", merchant, store, revokedId))
            .thenThrow(new AccessDeniedException("expired/revoked"));

        var result = service.eligible("user", merchant, store);
        assertEquals(1, result.terminals().size());
        assertEquals(allowedId, result.terminals().getFirst().id());
        assertEquals("POS-01", result.terminals().getFirst().code());
        verify(authorization).requireActiveTerminalForSale("user", merchant, store, allowedId);
        verify(authorization).requireActiveTerminalForSale("user", merchant, store, revokedId);
    }

    private Terminal active(UUID id, String code, UUID scopedStore) {
        var terminal = mock(Terminal.class);
        when(terminal.getId()).thenReturn(id);
        when(terminal.getMerchantId()).thenReturn(merchant);
        when(terminal.getStoreId()).thenReturn(scopedStore);
        when(terminal.getStatus()).thenReturn(TerminalStatus.ACTIVE);
        when(terminal.getCode()).thenReturn(code);
        return terminal;
    }

    @Test
    void malformedReturnedPageIsRejectedBeforeAnyTrustProbe() {
        when(authorization.requireStorePermission("user", merchant, store, PosPermission.SELL))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(user, merchant, store, MerchantRole.CASHIER));
        var first = active(UUID.randomUUID(),"POS-01",store);
        var repeatedCode = active(UUID.randomUUID(),"POS-01",store);
        var foreign = active(UUID.randomUUID(),"POS-02",UUID.randomUUID());
        var oversized = java.util.stream.IntStream.range(0,101)
            .mapToObj(i -> active(UUID.randomUUID(),"POS-"+i,store)).toList();
        for (var invalid : List.of(List.of(first,first),List.of(first,repeatedCode),List.of(foreign),oversized)) {
            when(terminals.findTop100ByMerchantIdAndStoreIdAndStatusOrderByCodeAsc(merchant,store,TerminalStatus.ACTIVE))
                .thenReturn(invalid);
            assertThrows(IllegalStateException.class, () -> service.eligible("user",merchant,store));
        }
        verify(authorization, never()).requireActiveTerminalForSale(any(),any(),any(),any());
    }

    @Test
    void exactCodeCaseVariantsRemainDistinctAndChangedScopeIsRejected() {
        var scope = new PosAuthorizationService.AuthorizedStore(user,merchant,store,MerchantRole.CASHIER);
        when(authorization.requireStorePermission("user",merchant,store,PosPermission.SELL)).thenReturn(scope);
        var first = active(UUID.randomUUID(),"POS-01",store);
        var second = active(UUID.randomUUID(),"pos-01",store);
        when(terminals.findTop100ByMerchantIdAndStoreIdAndStatusOrderByCodeAsc(merchant,store,TerminalStatus.ACTIVE))
            .thenReturn(List.of(first,second));
        when(authorization.requireActiveTerminalForSale("user",merchant,store,first.getId())).thenReturn(scope);
        when(authorization.requireActiveTerminalForSale("user",merchant,store,second.getId())).thenReturn(scope);
        assertEquals(List.of("POS-01","pos-01"),service.eligible("user",merchant,store).terminals().stream().map(t->t.code()).toList());
        when(authorization.requireActiveTerminalForSale("user",merchant,store,second.getId())).thenReturn(
            new PosAuthorizationService.AuthorizedStore(UUID.randomUUID(),merchant,store,MerchantRole.CASHIER));
        assertThrows(IllegalStateException.class, () -> service.eligible("user",merchant,store));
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
