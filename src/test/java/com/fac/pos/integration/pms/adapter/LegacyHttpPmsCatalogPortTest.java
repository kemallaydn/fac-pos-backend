package com.fac.pos.integration.pms.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fac.pos.catalog.model.CatalogLookupStatus;
import com.fac.pos.catalog.model.PmsLookupRequest;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class LegacyHttpPmsCatalogPortTest {
    private static final PmsLookupRequest REQUEST =
        new PmsLookupRequest("001", "POS-01", 12, "08699118009696");

    @Test
    void rejectsInsecureOrAmbiguousConfiguration() {
        PmsJsonTransport transport = (uri, auth, body) -> null;
        for (String url : new String[]{
            "http://pms.example.com/api/", "https://user:pass@pms.example.com/api/",
            "https://pms.example.com/api/?query=a",
            "https://pms.example.com/api/#fragment", ""
        }) {
            assertThrows(IllegalArgumentException.class,
                () -> new LegacyHttpPmsCatalogPort(url, "Bearer dummy", transport));
        }
        assertThrows(IllegalArgumentException.class,
            () -> new LegacyHttpPmsCatalogPort(
                "https://pms.example.com/api/", "", transport));
        assertThrows(IllegalArgumentException.class,
            () -> new LegacyHttpPmsCatalogPort(
                "https://pms.example.com/api/", "Bearer bad\r\nX-Evil: 1", transport));
    }

    @Test
    void sendsSourceObservedRequestToFixedServerUrlAndPreservesBarcode() {
        AtomicInteger requests = new AtomicInteger();
        PmsJsonTransport transport = (uri, authorization, body) -> {
            requests.incrementAndGet();
            assertEquals("https://pms.example.com/rest-api/pms/getItem", uri.toString());
            assertEquals("Bearer dummy", authorization);
            assertEquals("08699118009696", body.get("barcode"));
            Map<?, ?> header = (Map<?, ?>) body.get("requestHeader");
            assertEquals("001", header.get("storeNo"));
            assertEquals("POS-01", header.get("posNo"));
            assertEquals(12, header.get("providerId"));
            assertEquals("", header.get("cashierCode"));
            assertEquals("null", ((Map<?, ?>) header.get("securityInfo")).get("password"));
            return Map.of("responseHeader", Map.of("errorCode", "SUCCESSFUL"),
                "item", Map.of("stock", Map.of(
                    "stockBarcode", Map.of("barcode", "08699118009696"),
                    "stockCard", Map.of("code", "SKU-10", "description", "Test Item"))));
        };
        var client = new LegacyHttpPmsCatalogPort(
            "https://pms.example.com/rest-api/pms/", "Bearer dummy", transport);
        var result = client.lookup(REQUEST);
        assertEquals(CatalogLookupStatus.FOUND, result.status());
        assertEquals("08699118009696", result.item().barcode());
        assertEquals(1, requests.get());
    }

    @Test
    void recognizesSyntheticNotFoundButUnknownProviderCodesStayUnknown() {
        var barcode = new HashMap<String, Object>();
        barcode.put("barcode", null);
        var card = new HashMap<String, Object>();
        card.put("code", null);
        var response = Map.of("responseHeader", Map.of("errorCode", "SUCCESSFUL"),
            "item", Map.of("stock", Map.of("stockBarcode", barcode, "stockCard", card)));
        var client = new LegacyHttpPmsCatalogPort(
            "https://pms.example.com/api", "Basic dummy", (url, a, req) -> response);
        assertEquals(CatalogLookupStatus.NOT_FOUND, client.lookup(REQUEST).status());

        var unknown = new LegacyHttpPmsCatalogPort(
            "https://pms.example.com/api", "Basic dummy", (url, a, req) ->
                Map.of("responseHeader", Map.of("errorCode", "NEW_PROVIDER_ERROR")));
        assertEquals(CatalogLookupStatus.UNKNOWN, unknown.lookup(REQUEST).status());
    }

    @Test
    void timeoutNeverTriggersASecondRequestAndReturnsUnknown() {
        AtomicInteger calls = new AtomicInteger();
        var client = new LegacyHttpPmsCatalogPort("https://pms.example.com/api/",
            "Bearer dummy", (url, auth, body) -> {
                calls.incrementAndGet();
                throw new IOException("simulated timeout");
            });
        assertEquals(CatalogLookupStatus.UNKNOWN, client.lookup(REQUEST).status());
        assertEquals(1, calls.get());
    }

    @Test
    void requestRejectsUntrustedAmountsAndMalformedBarcodeContext() {
        assertThrows(IllegalArgumentException.class,
            () -> new PmsLookupRequest("001", "POS-01", 0, "8699"));
        assertThrows(IllegalArgumentException.class,
            () -> new PmsLookupRequest("001", "POS-01", 1, "../../admin"));
        assertThrows(IllegalArgumentException.class,
            () -> new PmsLookupRequest("001", "POS-01", 1, "line\nbreak"));
        assertTrue(new PmsLookupRequest("001", "POS-01", 1, "000123").barcode().startsWith("000"));
    }
}
