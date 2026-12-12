package com.fac.pos.catalog.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fac.pos.catalog.model.CatalogItemSnapshot;
import com.fac.pos.catalog.model.CatalogLookupResult;
import com.fac.pos.catalog.model.CatalogLookupStatus;
import com.fac.pos.catalog.service.InternalCatalogMasterService;
import com.fac.pos.identity.adapter.CurrentPosIdentity;
import java.util.UUID;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.web.server.ResponseStatusException;

class InternalCatalogIdentityLookupControllerTest {
    private final CurrentPosIdentity identity = mock(CurrentPosIdentity.class);
    private final InternalCatalogMasterService catalog = mock(InternalCatalogMasterService.class);
    private final Authentication authentication = mock(Authentication.class);
    private final InternalCatalogIdentityLookupController controller =
        new InternalCatalogIdentityLookupController(identity, catalog);
    private final UUID merchant = UUID.randomUUID(), store = UUID.randomUUID(),
        terminal = UUID.randomUUID();

    @Test
    void returnsOnlyUnpricedFoundIdentityWithNoStoreFromVerifiedActor() {
        when(identity.requireIdentityId(authentication)).thenReturn("cashier");
        var found = CatalogLookupResult.found(
            new CatalogItemSnapshot("0000123", "SKU-1", "Elma"));
        when(catalog.lookupForAttestedTerminal(
            "cashier", merchant, store, terminal, "0000123")).thenReturn(found);
        var response = controller.lookup(authentication, merchant, store, terminal, "0000123");
        assertEquals(200, response.getStatusCode().value());
        assertEquals("no-store", response.getHeaders().getCacheControl());
        assertSame(found, response.getBody());
        assertEquals("0000123", response.getBody().item().barcode());
        assertEquals(3, CatalogItemSnapshot.class.getRecordComponents().length);
        verify(catalog).lookupForAttestedTerminal(
            "cashier", merchant, store, terminal, "0000123");
    }

    @Test
    void absenceIsAnExplicitNotFoundIdentityWithoutFallbackOrPrice() {
        when(identity.requireIdentityId(authentication)).thenReturn("cashier");
        when(catalog.lookupForAttestedTerminal(
            "cashier", merchant, store, terminal, "MISSING"))
            .thenReturn(CatalogLookupResult.notFound());
        var response = controller.lookup(authentication, merchant, store, terminal, "MISSING");
        assertEquals(CatalogLookupStatus.NOT_FOUND, response.getBody().status());
        assertNull(response.getBody().item());
        assertEquals("no-store", response.getHeaders().getCacheControl());
    }

    @Test
    void invalidBarcodeNeverResolvesIdentityOrTouchesCatalog() {
        for (String raw : new String[] {"", " 0000123", "AB%CD", "AB/12",
                "AB\\n12", "é", "X".repeat(65)}) {
            var failure = assertThrows(ResponseStatusException.class,
                () -> controller.lookup(authentication, merchant, store, terminal, raw));
            assertEquals(400, failure.getStatusCode().value());
        }
        verifyNoInteractions(identity, catalog);
    }

    @Test
    void unverifiedIdentityCannotReadInternalCatalog() {
        when(identity.requireIdentityId(authentication))
            .thenThrow(new AuthenticationCredentialsNotFoundException("missing"));
        assertThrows(AuthenticationCredentialsNotFoundException.class, () ->
            controller.lookup(authentication, merchant, store, terminal, "0000123"));
        verifyNoInteractions(catalog);
    }
    @Test
    void searchResponseContainsOnlyBoundedUnpricedIdentity() {
        when(identity.requireIdentityId(authentication)).thenReturn("cashier");
        var row = new InternalCatalogMasterService.ListedProduct(
            UUID.randomUUID(), "SKU-1", "Elma", List.of("0000123"));
        var found = new InternalCatalogMasterService.ListedProducts(
            merchant, store, 0, 20, false, List.of(row));
        when(catalog.searchForAttestedTerminal(
            "cashier", merchant, store, terminal, "Elma", 0, 20))
            .thenReturn(found);
        var response = controller.search(
            authentication, merchant, store, terminal, "Elma", 0, 20);
        assertEquals(200, response.getStatusCode().value());
        assertEquals("no-store", response.getHeaders().getCacheControl());
        assertEquals(found, response.getBody());
        assertEquals(List.of("0000123"), response.getBody().products().getFirst().barcodes());
        verify(catalog).searchForAttestedTerminal(
            "cashier", merchant, store, terminal, "Elma", 0, 20);
    }

    @Test
    void invalidSearchNeverUsesIdentityOrCatalog() {
        for (String query : List.of("", "a", " Elma", "Elma ", "El\nma",
                "X".repeat(65), "El\ud800ma", "El\udc00ma", "\udc00\ud800", "El\u0080ma")) {
            var failure = assertThrows(ResponseStatusException.class, () ->
                controller.search(authentication, merchant, store, terminal, query, 0, 20));
            assertEquals(400, failure.getStatusCode().value());
        }
        for (int[] invalid : new int[][]{{-1, 20}, {1001, 20}, {0, 0}, {0, 21}}) {
            assertEquals(400, assertThrows(ResponseStatusException.class, () ->
                controller.search(authentication, merchant, store, terminal, "Elma",
                    invalid[0], invalid[1])).getStatusCode().value());
        }
        verifyNoInteractions(identity, catalog);
    }

}
