package com.fac.pos.pricing.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fac.pos.identity.adapter.CurrentPosIdentity;
import com.fac.pos.pricing.entity.InternalPriceDraft.State;
import com.fac.pos.pricing.service.InternalPriceDraftService;
import com.fac.pos.pricing.service.InternalPriceDraftService.DraftReceipt;
import java.util.HashMap;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.server.ResponseStatusException;

/** Exact DRAFT-only DTO, no unapproved price or checkout authorization. */
class InternalPriceDraftAdminControllerTest {
    private final CurrentPosIdentity identity = mock(CurrentPosIdentity.class);
    private final InternalPriceDraftService service = mock(InternalPriceDraftService.class);
    private final Authentication auth = mock(Authentication.class);
    private final InternalPriceDraftAdminController api =
        new InternalPriceDraftAdminController(identity, service);
    private final UUID merchantId = UUID.randomUUID();
    private final UUID storeId = UUID.randomUUID();
    private final UUID productId = UUID.randomUUID();
    private final UUID draftId = UUID.randomUUID();
    private final DraftReceipt huge = new DraftReceipt(draftId, merchantId, storeId,
        productId, "TRY", 2, 9_007_199_254_740_993L, 8, State.DRAFT);

    private Map<String, Object> body() {
        return Map.of("merchantId", merchantId.toString(), "storeId", storeId.toString(),
            "productId", productId.toString(), "currencyCode", "TRY", "minorDigits", 2,
            "unitPriceMinor", "9007199254740993");
    }
    private Map<String, Object> patch() {
        return Map.of("merchantId", merchantId.toString(), "storeId", storeId.toString(),
            "expectedVersion", "8", "unitPriceMinor", "9007199254740993");
    }

    @Test
    void createReadAndReviseUseOnlyVerifiedActorAndKeepLongsAsStrings() {
        when(identity.requireIdentityId(auth)).thenReturn("real-manager");
        when(service.createDraft("real-manager", merchantId, storeId, productId,
                "TRY", 2, 9_007_199_254_740_993L)).thenReturn(huge);
        when(service.readDraft("real-manager", merchantId, storeId, draftId))
            .thenReturn(huge);
        when(service.readDraftForProduct(
                "real-manager", merchantId, storeId, productId, "TRY"))
            .thenReturn(huge);
        when(service.reviseDraft("real-manager", merchantId, storeId,
                draftId, 8, 9_007_199_254_740_993L)).thenReturn(huge);
        var created = api.create(auth, body());
        assertEquals(HttpStatus.CREATED, created.getStatusCode());
        assertEquals("no-store", created.getHeaders().getCacheControl());
        assertEquals("9007199254740993", created.getBody().unitPriceMinor());
        assertEquals("8", created.getBody().version());
        assertEquals("DRAFT", created.getBody().state());
        var read = api.get(auth, draftId, merchantId, storeId);
        var lookup = api.findForProduct(auth, merchantId, storeId, productId, "TRY");
        assertEquals(HttpStatus.OK, lookup.getStatusCode());
        assertEquals(draftId, lookup.getBody().id());
        assertEquals(HttpStatus.OK, read.getStatusCode());
        assertEquals("no-store", read.getHeaders().getCacheControl());
        var revised = api.revise(auth, draftId, patch());
        assertEquals(HttpStatus.OK, revised.getStatusCode());
        assertEquals("9007199254740993", revised.getBody().unitPriceMinor());
        verify(service).createDraft("real-manager", merchantId, storeId, productId,
            "TRY", 2, 9_007_199_254_740_993L);
        verify(service).readDraft("real-manager", merchantId, storeId, draftId);
        verify(service).readDraftForProduct(
            "real-manager", merchantId, storeId, productId, "TRY");
        verify(service).reviseDraft("real-manager", merchantId, storeId,
            draftId, 8, 9_007_199_254_740_993L);
    }

    @Test
    void rejectsEveryUnknownFinancialAndProviderFieldBeforeServiceOrActor() {
        for (String extra : new String[]{"price", "stock", "taxRate", "vatRate",
                "actorUserId", "providerId", "source", "unitCode", "state", "active",
                "expiresAt", "discount", "merchantRole"}) {
            var invalidCreate = new HashMap<>(body());
            invalidCreate.put(extra, "FORGED");
            assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> api.create(auth, invalidCreate)).getStatusCode().value());
            var invalidEdit = new HashMap<>(patch());
            invalidEdit.put(extra, "FORGED");
            assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> api.revise(auth, draftId, invalidEdit)).getStatusCode().value());
        }
        verifyNoInteractions(identity, service);
    }

    @Test
    void rejectsUnverifiedMoneyNumbersVersionsAndScope() {
        for (Object amount : new Object[]{0, 1234, -1, "0", "-2", "01",
                "1.00", "1e3", "9223372036854775808", true}) {
            var invalid = new HashMap<>(body());
            invalid.put("unitPriceMinor", amount);
            assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> api.create(auth, invalid)).getStatusCode().value());
        }
        for (Object version : new Object[]{-1, 1, 1.1, "-1", "01",
                "9223372036854775808", null}) {
            var invalid = new HashMap<>(patch());
            invalid.put("expectedVersion", version);
            assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> api.revise(auth, draftId, invalid)).getStatusCode().value());
        }
        for (Object digits : new Object[]{-1, 4, "2", 1.5}) {
            var invalid = new HashMap<>(body());
            invalid.put("minorDigits", digits);
            assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> api.create(auth, invalid)).getStatusCode().value());
        }
        var unknownMerchant = new HashMap<>(body());
        unknownMerchant.put("merchantId", "WRONG");
        assertEquals(400, assertThrows(ResponseStatusException.class,
            () -> api.create(auth, unknownMerchant)).getStatusCode().value());
        var missing = new HashMap<>(body());
        missing.remove("productId");
        assertEquals(400, assertThrows(ResponseStatusException.class,
            () -> api.create(auth, missing)).getStatusCode().value());
        verifyNoInteractions(identity, service);
    }

    @Test
    void invalidProductLookupCurrencyNeverLeaksDataOrCallsDraftRepository() {
        when(identity.requireIdentityId(auth)).thenReturn("real-manager");
        when(service.readDraftForProduct("real-manager", merchantId, storeId,
            productId, "BAD_CURRENCY"))
            .thenThrow(new IllegalArgumentException("bad currency"));
        assertEquals(400, assertThrows(ResponseStatusException.class,
            () -> api.findForProduct(auth, merchantId, storeId, productId,
                "BAD_CURRENCY")).getStatusCode().value());
        verify(service).readDraftForProduct(
            "real-manager", merchantId, storeId, productId, "BAD_CURRENCY");
    }

    @Test
    void staleDuplicateAndMissingAreSanitizedWithoutLeakingDatabaseDetails() {
        when(identity.requireIdentityId(auth)).thenReturn("manager");
        when(service.reviseDraft("manager", merchantId, storeId, draftId,
            8, 9_007_199_254_740_993L))
            .thenThrow(new OptimisticLockingFailureException("private table state"));
        when(service.createDraft("manager", merchantId, storeId, productId,
            "TRY", 2, 9_007_199_254_740_993L))
            .thenThrow(new DataIntegrityViolationException("tenant internals"));
        when(service.readDraft("manager", merchantId, storeId, draftId))
            .thenThrow(new NoSuchElementException("private identity"));
        var stale = assertThrows(ResponseStatusException.class,
            () -> api.revise(auth, draftId, patch()));
        assertEquals(409, stale.getStatusCode().value());
        assertFalse(stale.getReason().contains("private"));
        var duplicate = assertThrows(ResponseStatusException.class,
            () -> api.create(auth, body()));
        assertEquals(409, duplicate.getStatusCode().value());
        assertFalse(duplicate.getReason().contains("tenant"));
        var missing = assertThrows(ResponseStatusException.class,
            () -> api.get(auth, draftId, merchantId, storeId));
        assertEquals(404, missing.getStatusCode().value());
        assertFalse(missing.getReason().contains("private"));
    }
}
