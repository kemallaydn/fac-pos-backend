package com.fac.pos.pricing.model;

import static org.junit.jupiter.api.Assertions.*;
import static com.fac.pos.pricing.model.DraftQuoteQuantityConservation.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DraftQuoteQuantityConservationTest {
    private static final Instant VALID_UNTIL = Instant.parse("2026-12-01T00:00:00Z");

    private CanonicalSaleQuote.PricedLine priced(
            String barcode, String stock, int quantity, long price, int vat) {
        return new CanonicalSaleQuote.PricedLine(
            barcode, stock, price, quantity, vat, UUID.randomUUID(), VALID_UNTIL);
    }

    @Test
    void multiplePricesOrVatRatesForSameBarcodeConserveOneUnpricedDraftQuantity() {
        var input = List.of(
            new DraftLine("000123", "SKU-A", 5),
            new DraftLine("000999", "SKU-B", 2));
        var first = priced("000123", "SKU-A", 2, 1500, 2000);
        var second = priced("000123", "SKU-A", 3, 1100, 800);
        var third = priced("000999", "SKU-B", 2, 400, 0);
        var rows = new ArrayList<>(List.of(first, second, third));
        assertDoesNotThrow(() -> requireConserved(input, rows));
        // Never deduplicate/reorder original line instances by barcode.
        assertEquals(List.of(first, second, third), rows);
        assertNotEquals(first.priceEvidenceId(), second.priceEvidenceId());
        assertNotEquals(first.unitMinor(), second.unitMinor());
        assertNotEquals(first.taxBasisPoints(), second.taxBasisPoints());
        assertEquals(first.barcode(), second.barcode());
    }

    @Test
    void rejectsUnderOrOverallocationAndPartialDraftOmission() {
        var draft = List.of(new DraftLine("111", "S", 5));
        assertThrows(IllegalArgumentException.class, () -> requireConserved(draft,
            List.of(priced("111", "S", 2, 100, 0))));
        assertThrows(IllegalArgumentException.class, () -> requireConserved(draft,
            List.of(priced("111", "S", 3, 100, 0), priced("111", "S", 3, 200, 2000))));
        var two = List.of(new DraftLine("111", "S", 5),
            new DraftLine("222", "S2", 1));
        assertThrows(IllegalArgumentException.class, () -> requireConserved(two,
            List.of(priced("111", "S", 5, 100, 0))));
    }

    @Test
    void doesNotReplaceStockCodeOrIntroduceAnotherIdentity() {
        var draft = List.of(new DraftLine("111", "STOCK-A", 2));
        assertThrows(IllegalArgumentException.class, () -> requireConserved(draft,
            List.of(priced("111", "STOCK-B", 2, 100, 0))));
        assertThrows(IllegalArgumentException.class, () -> requireConserved(draft,
            List.of(priced("222", "STOCK-A", 2, 100, 0))));
        assertThrows(IllegalArgumentException.class, () -> requireConserved(draft,
            List.of(priced("111", "STOCK-A", 2, 100, 0),
                priced("999", "STOCK-Z", 1, 100, 0))));
    }

    @Test
    void rejectsDuplicateOrInvalidUnpricedDraftIdentities() {
        assertThrows(IllegalArgumentException.class, () -> requireConserved(
            List.of(new DraftLine("111", "S", 1), new DraftLine("111", "S", 1)),
            List.of(priced("111", "S", 2, 100, 0))));
        assertThrows(IllegalArgumentException.class, () -> new DraftLine("", "S", 1));
        assertThrows(IllegalArgumentException.class, () -> new DraftLine("111", "", 1));
        assertThrows(IllegalArgumentException.class, () -> new DraftLine(" 111", "S", 1));
        assertThrows(IllegalArgumentException.class, () -> new DraftLine("111", "S", 0));
        assertThrows(IllegalArgumentException.class, () -> new DraftLine("111", "S", -1));
        assertThrows(IllegalArgumentException.class,
            () -> new DraftLine("111", "S", 100_001));
    }

    @Test
    void rejectsNullEmptyAndUnsafeProposedQuantities() {
        var draft = List.of(new DraftLine("111", "S", 1));
        assertThrows(NullPointerException.class, () -> requireConserved(null,
            List.of(priced("111", "S", 1, 100, 0))));
        assertThrows(NullPointerException.class, () -> requireConserved(draft, null));
        assertThrows(IllegalArgumentException.class, () -> requireConserved(List.of(),
            List.of(priced("111", "S", 1, 100, 0))));
        assertThrows(IllegalArgumentException.class, () -> requireConserved(draft, List.of()));
        for (int qty : new int[]{-2, -1, 0, 100_001, Integer.MAX_VALUE}) {
            assertThrows(IllegalArgumentException.class,
                () -> requireConserved(draft, List.of(priced("111", "S", qty, 100, 0))));
        }
        assertDoesNotThrow(() -> requireConserved(
            List.of(new DraftLine("111", "S", 100_000)),
            List.of(priced("111", "S", 100_000, 1, 0))));
    }
}
