package com.fac.pos.catalog.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fac.pos.catalog.service.InternalCatalogMasterService;
import com.fac.pos.catalog.service.InternalCatalogMasterService.AdminProduct;
import com.fac.pos.identity.adapter.CurrentPosIdentity;
import java.util.HashMap;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.web.server.ResponseStatusException;

/** Java-only shape and proof boundaries; actual JWT/DB routing tested separately. */
class InternalCatalogMutationControllerTest {
    private final InternalCatalogMasterService catalog = mock(InternalCatalogMasterService.class);
    private final CurrentPosIdentity identity = mock(CurrentPosIdentity.class);
    private final Authentication auth = mock(Authentication.class);
    private final InternalCatalogMutationController api =
        new InternalCatalogMutationController(identity, catalog);
    private final UUID product = UUID.randomUUID();
    private final UUID merchant = UUID.randomUUID();
    private final UUID store = UUID.randomUUID();
    private final AdminProduct active =
        new AdminProduct(product, merchant, "SKU-01", "Elma", true, 8L);

    private Map<String, Object> renameBody() {
        return Map.of("merchantId", merchant.toString(), "storeId", store.toString(),
            "expectedVersion", 8, "description", "Kırmızı Elma");
    }

    private Map<String, Object> disableBody() {
        return Map.of("merchantId", merchant.toString(), "storeId", store.toString(),
            "expectedVersion", 8L);
    }

    @Test
    void verifiedPrincipalIsOnlyActorForVersionedReadEditAndDisable() {
        when(identity.requireIdentityId(auth)).thenReturn("verified-manager");
        when(catalog.readAdminProduct("verified-manager", merchant, store, product))
            .thenReturn(active);
        when(catalog.renameDescription("verified-manager", merchant, store, product,
            8L, "Kırmızı Elma")).thenReturn(active);
        when(catalog.disableProduct("verified-manager", merchant, store, product, 8L))
            .thenReturn(active);
        assertEquals(HttpStatus.OK, api.get(auth, product, merchant, store).getStatusCode());
        assertEquals("no-store", api.get(auth, product, merchant, store)
            .getHeaders().getCacheControl());
        assertEquals("no-store", api.rename(auth, product, renameBody())
            .getHeaders().getCacheControl());
        assertEquals("no-store", api.disable(auth, product, disableBody())
            .getHeaders().getCacheControl());
        verify(catalog, times(2)).readAdminProduct("verified-manager", merchant, store, product);
        verify(catalog).renameDescription("verified-manager", merchant, store, product,
            8L, "Kırmızı Elma");
        verify(catalog).disableProduct("verified-manager", merchant, store, product, 8L);
    }

    @Test
    void rejectsClientActorSkuBarcodeMoneyAndStockBeforeAnyServiceCall() {
        for (String key : new String[]{"actorIdentityId", "userId", "sku", "barcode",
                "price", "stock", "vatRate", "providerId", "unit", "productId"}) {
            var invalid = new HashMap<>(renameBody());
            invalid.put(key, "FORGED");
            assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> api.rename(auth, product, invalid)).getStatusCode().value());
            var alsoInvalid = new HashMap<>(disableBody());
            alsoInvalid.put(key, "FORGED");
            assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> api.disable(auth, product, alsoInvalid)).getStatusCode().value());
        }
        verifyNoInteractions(identity, catalog);
    }

    @Test
    void rejectsMissingInvalidVersionTypesAndMalformedIdentifiers() {
        for (Object version : new Object[]{-1, -1L, 1.1, "8", Boolean.TRUE}) {
            var invalid = new HashMap<>(renameBody());
            invalid.put("expectedVersion", version);
            assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> api.rename(auth, product, invalid)).getStatusCode().value());
        }
        var missing = new HashMap<>(renameBody());
        missing.remove("expectedVersion");
        assertEquals(400, assertThrows(ResponseStatusException.class,
            () -> api.rename(auth, product, missing)).getStatusCode().value());
        var badMerchant = new HashMap<>(renameBody());
        badMerchant.put("merchantId", "not-a-uuid");
        assertEquals(400, assertThrows(ResponseStatusException.class,
            () -> api.rename(auth, product, badMerchant)).getStatusCode().value());
        var numberStore = new HashMap<>(renameBody());
        numberStore.put("storeId", 42);
        assertEquals(400, assertThrows(ResponseStatusException.class,
            () -> api.rename(auth, product, numberStore)).getStatusCode().value());
        verifyNoInteractions(identity, catalog);
    }

    @Test
    void missingIdentityNeverEntersBusinessMutation() {
        when(identity.requireIdentityId(auth)).thenThrow(
            new AuthenticationCredentialsNotFoundException("missing verified actor"));
        assertThrows(AuthenticationCredentialsNotFoundException.class,
            () -> api.rename(auth, product, renameBody()));
        assertThrows(AuthenticationCredentialsNotFoundException.class,
            () -> api.disable(auth, product, disableBody()));
        verifyNoInteractions(catalog);
    }

    @Test
    void missingInactiveAndStaleAreSanitized404And409() {
        when(identity.requireIdentityId(auth)).thenReturn("verified-manager");
        when(catalog.readAdminProduct("verified-manager", merchant, store, product))
            .thenThrow(new NoSuchElementException("secret sku"));
        when(catalog.disableProduct("verified-manager", merchant, store, product, 8L))
            .thenThrow(new OptimisticLockingFailureException("internal table version"));
        var missing = assertThrows(ResponseStatusException.class,
            () -> api.get(auth, product, merchant, store));
        assertEquals(404, missing.getStatusCode().value());
        assertFalse(missing.getReason().contains("secret sku"));
        var conflict = assertThrows(ResponseStatusException.class,
            () -> api.disable(auth, product, disableBody()));
        assertEquals(409, conflict.getStatusCode().value());
        assertFalse(conflict.getReason().contains("internal table"));
    }
    private Map<String, Object> barcodeBody() {
        return Map.of("merchantId", merchant.toString(), "storeId", store.toString(),
            "expectedVersion", 8, "barcode", "0001234567890");
    }

    @Test
    void verifiedManagerCanSubmitOnlyTheExactAdditionalBarcodeShape() {
        when(identity.requireIdentityId(auth)).thenReturn("verified-manager");
        when(catalog.addBarcodeAlias("verified-manager", merchant, store, product,
            8L, "0001234567890")).thenReturn(active);
        var value = api.addBarcode(auth, product, barcodeBody());
        assertEquals(HttpStatus.OK, value.getStatusCode());
        assertEquals("no-store", value.getHeaders().getCacheControl());
        assertEquals(active, value.getBody());
        verify(catalog).addBarcodeAlias("verified-manager", merchant, store, product,
            8L, "0001234567890");
    }

    @Test
    void aliasRejectsMoneyAndUnknownFieldsBeforeIdentityOrServiceCall() {
        for (String key : new String[]{"price", "stock", "actorIdentityId", "sku",
                "productId", "tax", "quantity", "paymentToken"}) {
            var extra = new HashMap<>(barcodeBody());
            extra.put(key, "forged");
            assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> api.addBarcode(auth, product, extra)).getStatusCode().value());
        }
        for (Object version : new Object[]{-1, 1.5, "8", Boolean.TRUE}) {
            var wrong = new HashMap<>(barcodeBody());
            wrong.put("expectedVersion", version);
            assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> api.addBarcode(auth, product, wrong)).getStatusCode().value());
        }
        var missing = new HashMap<>(barcodeBody());
        missing.remove("barcode");
        assertEquals(400, assertThrows(ResponseStatusException.class,
            () -> api.addBarcode(auth, product, missing)).getStatusCode().value());
        verifyNoInteractions(identity, catalog);
    }

    @Test
    void aliasDuplicateAndStaleErrorsAre409WithoutLeakingDatabaseDetails() {
        when(identity.requireIdentityId(auth)).thenReturn("verified-manager");
        when(catalog.addBarcodeAlias("verified-manager", merchant, store, product,
            8L, "0001234567890"))
            .thenThrow(new DataIntegrityViolationException("merchant secret barcode"));
        var conflict = assertThrows(ResponseStatusException.class,
            () -> api.addBarcode(auth, product, barcodeBody()));
        assertEquals(409, conflict.getStatusCode().value());
        assertFalse(conflict.getReason().contains("secret barcode"));
    }


    @Test
    void aliasLimitMapsToSanitizedConflict() {
        when(identity.requireIdentityId(auth)).thenReturn("verified-manager");
        when(catalog.addBarcodeAlias("verified-manager", merchant, store, product,
            8L, "0001234567890"))
            .thenThrow(new InternalCatalogMasterService.BarcodeLimitReached());
        var conflict = assertThrows(ResponseStatusException.class,
            () -> api.addBarcode(auth, product, barcodeBody()));
        assertEquals(409, conflict.getStatusCode().value());
        assertEquals("Internal product barcode limit reached", conflict.getReason());
    }

}
