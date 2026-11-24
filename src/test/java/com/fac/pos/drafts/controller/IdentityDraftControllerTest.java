package com.fac.pos.drafts.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fac.pos.drafts.model.IdentityDraftCommand;
import com.fac.pos.drafts.service.IdentityDraftService;
import com.fac.pos.identity.adapter.CurrentPosIdentity;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.web.server.ResponseStatusException;

class IdentityDraftControllerTest {
    private final CurrentPosIdentity principal = mock(CurrentPosIdentity.class);
    private final IdentityDraftService service = mock(IdentityDraftService.class);
    private final ObjectMapper mapper = new ObjectMapper();
    private final IdentityDraftController controller = new IdentityDraftController(principal, service, mapper);
    private final Authentication authentication = mock(Authentication.class);
    private final UUID draft = UUID.randomUUID();

    private com.fasterxml.jackson.databind.JsonNode valid() throws Exception {
        return mapper.readTree("""
            {"draftId": "%s", "merchantId": "%s", "storeId": "%s", "terminalId": "%s",
             "items": [{"barcode":"8690123","stockCode":"SKU","description":"Ürün","quantity":2}]}
            """.formatted(draft, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()));
    }

    @Test
    void verifiedUserPassedToServiceOnly() throws Exception {
        when(principal.requireIdentityId(authentication)).thenReturn("verified-user");
        controller.create(authentication, valid());
        verify(service).create(eq("verified-user"), any(IdentityDraftCommand.class));
    }

    @Test
    void forbidsExtraMoneyFieldsAtRootAndLineLevel() throws Exception {
        when(principal.requireIdentityId(authentication)).thenReturn("verified-user");
        var root = valid();
        ((com.fasterxml.jackson.databind.node.ObjectNode) root).put("total", 100);
        assertEquals(400, assertThrows(ResponseStatusException.class,
            () -> controller.create(authentication, root)).getStatusCode().value());
        var nested = valid();
        ((com.fasterxml.jackson.databind.node.ObjectNode) nested.get("items").get(0))
            .put("unitPrice", 100);
        assertEquals(400, assertThrows(ResponseStatusException.class,
            () -> controller.create(authentication, nested)).getStatusCode().value());
        verifyNoInteractions(service);
    }

    @Test
    void cannotRewritePathIdOrSubmitWithoutVerifiedToken() throws Exception {
        when(principal.requireIdentityId(authentication)).thenReturn("verified-user");
        assertEquals(400, assertThrows(ResponseStatusException.class,
            () -> controller.update(authentication, UUID.randomUUID(), valid())).getStatusCode().value());
        verifyNoInteractions(service);

        when(principal.requireIdentityId(authentication))
            .thenThrow(new AuthenticationCredentialsNotFoundException("verified JWT required"));
        assertThrows(AuthenticationCredentialsNotFoundException.class,
            () -> controller.create(authentication, valid()));
        verifyNoInteractions(service);
    }

    @Test
    void deleteUsesOnlyVerifiedActorAndExactScopeAndVersion() {
        UUID merchant = UUID.randomUUID();
        UUID store = UUID.randomUUID();
        UUID terminal = UUID.randomUUID();
        when(principal.requireIdentityId(authentication)).thenReturn("verified-user");
        controller.delete(authentication, draft, merchant, store, terminal, 4);
        verify(service).delete("verified-user", merchant, store, terminal, draft, 4);
        clearInvocations(service);
        when(principal.requireIdentityId(authentication))
            .thenThrow(new AuthenticationCredentialsNotFoundException("JWT required"));
        assertThrows(AuthenticationCredentialsNotFoundException.class,
            () -> controller.delete(authentication, draft, merchant, store, terminal, 4));
        verifyNoInteractions(service);
    }

    @Test
    void historyPageUsesVerifiedActorAndPairedCursor() {
        UUID merchant = UUID.randomUUID(), store = UUID.randomUUID(), terminal = UUID.randomUUID();
        when(principal.requireIdentityId(authentication)).thenReturn("verified-user");
        controller.historyPage(authentication, merchant, store, terminal, 10,
            "2026-11-21T11:00:00Z", draft);
        verify(service).historyBefore("verified-user", merchant, store, terminal, 10,
            "2026-11-21T11:00:00Z", draft);
        controller.historyPage(authentication, merchant, store, terminal, 10, null, null);
        verify(service).history("verified-user", merchant, store, terminal, 10);
    }

    @Test
    void listHistoryUsesOnlyVerifiedUserAndNeverQueriesForForgedIdentity() {
        UUID merchant = UUID.randomUUID();
        UUID store = UUID.randomUUID();
        UUID terminal = UUID.randomUUID();
        when(principal.requireIdentityId(authentication)).thenReturn("verified-user");
        controller.history(authentication, merchant, store, terminal, 10);
        verify(service).history("verified-user", merchant, store, terminal, 10);

        clearInvocations(service);
        when(principal.requireIdentityId(authentication))
            .thenThrow(new AuthenticationCredentialsNotFoundException("missing JWT"));
        assertThrows(AuthenticationCredentialsNotFoundException.class,
            () -> controller.history(authentication, merchant, store, terminal, 10));
        verifyNoInteractions(service);
    }
}
