package com.fac.pos.catalog.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fac.pos.catalog.model.CatalogLookupResult;
import com.fac.pos.catalog.model.CatalogLookupStatus;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class LegacyPmsCatalogMapperTest {
    private final LegacyPmsCatalogMapper mapper = new LegacyPmsCatalogMapper();

    @Test
    void mapsObservedStockBarcodeCardAndDescriptionWithoutInventingMoneyUnits() {
        var body = Map.of(
            "responseHeader", Map.of("errorCode", "SUCCESSFUL"),
            "item", Map.of("stock", Map.of(
                "stockBarcode", Map.of("barcode", "8699118009696", "quantity", 1),
                "stockCard", Map.of("code", "18002041", "description", "Test Juice"),
                "stockPrice", new Object[] { Map.of("unitPrice", 500) })));
        CatalogLookupResult result = mapper.map(body);
        assertEquals(CatalogLookupStatus.FOUND, result.status());
        assertEquals("8699118009696", result.item().barcode());
        assertEquals("18002041", result.item().stockCode());
        assertEquals("Test Juice", result.item().description());
    }

    @Test
    void recognizesLegacySyntheticNotFoundEvenWhenHeaderSaysSuccessful() {
        var barcode = new HashMap<String, Object>();
        barcode.put("barcode", null);
        barcode.put("quantity", 0);
        var card = new HashMap<String, Object>();
        card.put("code", null);
        card.put("description", null);
        var stock = Map.of("stockBarcode", barcode, "stockCard", card);
        var body = Map.of("responseHeader", Map.of("errorCode", "SUCCESSFUL"),
            "item", Map.of("stock", stock));
        CatalogLookupResult result = mapper.map(body);
        assertEquals(CatalogLookupStatus.NOT_FOUND, result.status());
        assertNull(result.item());
    }

    @Test
    void missingProductFieldsNeverBecomeNotFoundOrFreeProducts() {
        assertEquals(CatalogLookupStatus.UNKNOWN, mapper.map(null).status());
        assertEquals(CatalogLookupStatus.UNKNOWN, mapper.map(Map.of(
            "responseHeader", Map.of("errorCode", "SUCCESSFUL"))).status());
        assertEquals(CatalogLookupStatus.UNKNOWN, mapper.map(Map.of(
            "responseHeader", Map.of("errorCode", "SUCCESSFUL"),
            "item", Map.of("stock", Map.of(
                "stockBarcode", Map.of("barcode", "12345"),
                "stockCard", Map.of())))).status());
    }

    @Test
    void unknownProviderStatusOrWrongFieldTypesAreUnknown() {
        assertEquals(CatalogLookupStatus.UNKNOWN, mapper.map(Map.of(
            "responseHeader", Map.of("errorCode", "SOME_UNKNOWN_ERROR"))).status());
        assertEquals(CatalogLookupStatus.UNKNOWN, mapper.map(Map.of(
            "responseHeader", Map.of("errorCode", "SUCCESSFUL"),
            "item", Map.of("stock", Map.of(
                "stockBarcode", Map.of("barcode", 12345),
                "stockCard", Map.of("code", "A1"))))).status());
    }

    @Test
    void resultInvariantDoesNotAllowUnknownWithItem() {
        assertThrows(IllegalArgumentException.class, () -> new CatalogLookupResult(
            CatalogLookupStatus.UNKNOWN, new com.fac.pos.catalog.model.CatalogItemSnapshot(
                "123", "SKU", "Test")));
    }
}
