package com.fac.pos.catalog.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fac.pos.catalog.service.InternalCatalogMasterService;
import com.fac.pos.catalog.service.InternalCatalogMasterService.RegisteredProduct;
import com.fac.pos.identity.adapter.CurrentPosIdentity;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.web.server.ResponseStatusException;

class InternalCatalogAdminControllerTest {
    private final CurrentPosIdentity principal = mock(CurrentPosIdentity.class);
    private final InternalCatalogMasterService master = mock(InternalCatalogMasterService.class);
    private final Authentication authentication = mock(Authentication.class);
    private final InternalCatalogAdminController controller =
        new InternalCatalogAdminController(principal, master);
    private final UUID merchant = UUID.randomUUID();
    private final UUID store = UUID.randomUUID();

    private Map<String, Object> valid() {
        return Map.of("merchantId", merchant.toString(), "storeId", store.toString(),
            "sku", "SKU-1", "description", "Elma", "barcode", "0001234567890");
    }

    @Test
    void validRequestUsesOnlyVerifiedPrincipalAndReturnsUnpricedIdentity() throws Exception {
        when(principal.requireIdentityId(authentication)).thenReturn("verified-owner");
        UUID product = UUID.randomUUID();
        when(master.register("verified-owner", merchant, store, "SKU-1", "Elma", "0001234567890"))
            .thenReturn(new RegisteredProduct(product, merchant, "SKU-1", "Elma", "0001234567890"));
        var response = controller.register(authentication, valid());
        assertEquals(201, response.getStatusCode().value());
        assertEquals("0001234567890", response.getBody().barcode());
        assertEquals(product, response.getBody().id());
        assertEquals("no-store", response.getHeaders().getCacheControl());
        verify(master).register("verified-owner", merchant, store, "SKU-1", "Elma", "0001234567890");
    }

    @Test
    void rejectsPriceTaxStockAndForgedActorFieldsBeforeAnyWrite() throws Exception {
        for (String field : new String[]{"price", "vatRate", "stock", "actorIdentityId",
                "productId", "providerId", "quantity", "unit"}) {
            var body = new HashMap<>(valid());
            body.put(field, "forged");
            assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> controller.register(authentication, body)).getStatusCode().value());
        }
        verifyNoInteractions(principal, master);
    }

    @Test
    void rejectsNonTextFieldsAndMissingIdentity() throws Exception {
        var numeric = new HashMap<>(valid());
        numeric.put("barcode", 123);
        assertEquals(400, assertThrows(ResponseStatusException.class,
            () -> controller.register(authentication, numeric)).getStatusCode().value());
        var missing = new HashMap<>(valid());
        missing.remove("storeId");
        assertEquals(400, assertThrows(ResponseStatusException.class,
            () -> controller.register(authentication, missing)).getStatusCode().value());
        var bogus = new HashMap<>(valid());
        bogus.put("merchantId", "NOT_UUID");
        assertEquals(400, assertThrows(ResponseStatusException.class,
            () -> controller.register(authentication, bogus)).getStatusCode().value());
        verifyNoInteractions(principal, master);
    }

    @Test
    void unverifiedJwtNeverReachesMasterService() throws Exception {
        when(principal.requireIdentityId(authentication)).thenThrow(
            new AuthenticationCredentialsNotFoundException("unverified"));
        assertThrows(AuthenticationCredentialsNotFoundException.class,
            () -> controller.register(authentication, valid()));
        verifyNoInteractions(master);
    }


    @Test
    void optionalSearchPreservesVerifiedPrincipalAndNoStoreResponse() {
        when(principal.requireIdentityId(authentication)).thenReturn("verified-manager");
        when(master.listProducts("verified-manager", merchant, store, 0, 20, "00000123"))
            .thenReturn(new InternalCatalogMasterService.ListedProducts(
                merchant, store, 0, 20, false, java.util.List.of()));
        var response = controller.list(authentication, merchant, store, 0, 20, "00000123");
        assertEquals(200, response.getStatusCode().value());
        assertEquals("no-store", response.getHeaders().getCacheControl());
        assertEquals(0, response.getBody().products().size());
        verify(master).listProducts("verified-manager", merchant, store, 0, 20,
            "00000123");
    }

    @Test
    void invalidSearchAndPageCannotResolveIdentityOrReachCatalog() {
        for (String query : new String[]{" leading", "trailing ", "x".repeat(65),
                "El\ud800ma", "El\udc00ma", "\udc00\ud800", "El\u0080ma"}) {
            assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> controller.list(authentication, merchant, store, 0, 20, query))
                .getStatusCode().value());
        }
        assertEquals(400, assertThrows(ResponseStatusException.class,
            () -> controller.list(authentication, merchant, store, -1, 20, null))
            .getStatusCode().value());
        verifyNoInteractions(principal, master);
    }

    @Test
    void duplicateProductIsConflictWithoutDisclosingSkuOrBarcode() throws Exception {
        when(principal.requireIdentityId(authentication)).thenReturn("verified-owner");
        when(master.register(eq("verified-owner"), eq(merchant), eq(store),
                anyString(), anyString(), anyString())).thenThrow(
            new DataIntegrityViolationException("UNIQUE barcodes"));
        var failure = assertThrows(ResponseStatusException.class,
            () -> controller.register(authentication, valid()));
        assertEquals(409, failure.getStatusCode().value());
        assertFalse(failure.getReason().contains("barcodes"));
    }
}
