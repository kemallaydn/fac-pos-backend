package com.fac.pos.catalog.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fac.pos.catalog.model.CatalogItemSnapshot;
import com.fac.pos.catalog.model.CatalogLookupResult;
import com.fac.pos.catalog.model.CatalogLookupStatus;
import com.fac.pos.catalog.service.PmsCatalogLookupService;
import com.fac.pos.identity.adapter.CurrentPosIdentity;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;

class CatalogLookupControllerTest {
    private final CurrentPosIdentity identity = mock(CurrentPosIdentity.class);
    private final PmsCatalogLookupService service = mock(PmsCatalogLookupService.class);
    private final CatalogLookupController controller = new CatalogLookupController(identity, service);
    private final Authentication authentication = mock(Authentication.class);
    private final UUID merchant = UUID.randomUUID();
    private final UUID store = UUID.randomUUID();
    private final UUID terminal = UUID.randomUUID();

    @Test
    void derivesCallerFromVerifiedPrincipalBeforeProviderLookup() {
        when(identity.requireIdentityId(authentication)).thenReturn("verified-server-actor");
        var found = CatalogLookupResult.found(
            new CatalogItemSnapshot("8690123", "STOCK-17", "Sample item"));
        when(service.lookup("verified-server-actor", merchant, store, terminal, "8690123"))
            .thenReturn(found);
        assertSame(found, controller.lookup(authentication, merchant, store, terminal, "8690123"));
        verify(service).lookup("verified-server-actor", merchant, store, terminal, "8690123");
        verifyNoMoreInteractions(service);
    }

    @Test
    void rejectsMissingOrUnverifiedPrincipalBeforeAnyLookup() {
        when(identity.requireIdentityId(authentication))
            .thenThrow(new AuthenticationCredentialsNotFoundException("verified principal required"));
        assertThrows(AuthenticationCredentialsNotFoundException.class,
            () -> controller.lookup(authentication, merchant, store, terminal, "8690123"));
        verifyNoInteractions(service);
    }

    @Test
    void unknownPmsResultCannotBeTreatedAsFoundOrFreeProduct() {
        when(identity.requireIdentityId(authentication)).thenReturn("verified-server-actor");
        when(service.lookup("verified-server-actor", merchant, store, terminal, "8690123"))
            .thenReturn(CatalogLookupResult.unknown());
        var result = controller.lookup(authentication, merchant, store, terminal, "8690123");
        assertEquals(CatalogLookupStatus.UNKNOWN, result.status());
        assertNull(result.item());
        assertEquals(3, CatalogItemSnapshot.class.getRecordComponents().length,
            "No price/tax/inventory fields are verified in the source PMS mapping");
    }
}
