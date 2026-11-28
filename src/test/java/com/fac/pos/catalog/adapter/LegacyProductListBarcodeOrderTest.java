package com.fac.pos.catalog.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class LegacyProductListBarcodeOrderTest {
    @Test
    void retainsFirstOccurrenceAndExactBarcodeTextWithoutChangingTheInput() {
        var input = new ArrayList<>(List.of("000123", "A_B", "000123", "a_b", "A_B", "00123"));
        var projection = LegacyProductListBarcodeOrder.firstObservedBarcodes(input);
        assertEquals(List.of("000123", "A_B", "a_b", "00123"), projection);
        assertEquals(6, input.size());
        input.clear();
        assertEquals(4, projection.size());
        assertThrows(UnsupportedOperationException.class, () -> projection.add("other"));
    }

    @Test
    void truncatesRawRowsAt1500BeforeDeduplication() {
        var input = new ArrayList<String>();
        for (int i = 0; i < 1499; i++) input.add("000123");
        input.add("ALLOWED_LAST");
        input.add("NOT_ALLOWED_AFTER_LIMIT");
        input.add("ALLOWED_LAST");
        assertEquals(LegacyProductListBarcodeOrder.OBSERVED_RAW_ROW_CAP, 1500);
        assertEquals(List.of("000123", "ALLOWED_LAST"),
            LegacyProductListBarcodeOrder.firstObservedBarcodes(input));
        assertEquals(2, LegacyProductListBarcodeOrder.firstObservedBarcodes(
            input.subList(0, 1500)).size());
        assertTrue(LegacyProductListBarcodeOrder.firstObservedBarcodes(List.of()).isEmpty());
    }

    @Test
    void malformedProviderIdentityIsRejectedNotCountedAsAProduct() {
        assertThrows(NullPointerException.class,
            () -> LegacyProductListBarcodeOrder.firstObservedBarcodes(null));
        for (String value : List.of("", " ", "../../admin", "bad\nbarcode", "ÇİLEK")) {
            assertThrows(IllegalArgumentException.class,
                () -> LegacyProductListBarcodeOrder.firstObservedBarcodes(List.of(value)));
        }
        assertThrows(IllegalArgumentException.class,
            () -> LegacyProductListBarcodeOrder.firstObservedBarcodes(Arrays.asList("000123", null)));
        assertThrows(IllegalArgumentException.class,
            () -> LegacyProductListBarcodeOrder.firstObservedBarcodes(
                List.of("x".repeat(65))));
    }

    @Test
    void exactCapOfDistinctEntriesDoesNotInventAnAdditionalProduct() {
        var input = new ArrayList<String>();
        for (int i = 0; i < 1501; i++) input.add("SKU-" + String.format("%04d", i));
        var result = LegacyProductListBarcodeOrder.firstObservedBarcodes(input);
        assertEquals(1500, result.size());
        assertEquals("SKU-0000", result.getFirst());
        assertEquals("SKU-1499", result.getLast());
        assertTrue(!result.contains("SKU-1500"));
    }
}
