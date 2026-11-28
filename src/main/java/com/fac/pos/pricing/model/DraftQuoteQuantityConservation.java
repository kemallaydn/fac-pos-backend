package com.fac.pos.pricing.model;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * PROPOSED pure quantity-conservation check between an UNPRICED draft and
 * distinct quote line instances. This cannot authorize prices, seller rules,
 * taxes, provider evidence, stock reservations, payment or refunds.
 *
 * Important: grouping is ONLY for validating summed quantities. The priced
 * line objects, their order, evidence and ordinal identities are NEVER merged.
 */
public final class DraftQuoteQuantityConservation {
    private DraftQuoteQuantityConservation() {}

    private static final int MAX_LINES = 500;
    private static final int MAX_LINE_QUANTITY = 100_000;

    private record Identity(String barcode, String stockCode) {
        private Identity {
            if (barcode == null || !barcode.matches("[A-Za-z0-9._-]{1,64}")
                    || stockCode == null || !stockCode.matches("[A-Za-z0-9._-]{1,128}")) {
                throw new IllegalArgumentException("Invalid proposed product identity");
            }
        }
    }

    public record DraftLine(String barcode, String stockCode, int quantity) {
        public DraftLine {
            new Identity(barcode, stockCode);
            if (quantity < 1 || quantity > MAX_LINE_QUANTITY) {
                throw new IllegalArgumentException("Invalid proposed draft quantity");
            }
        }
    }

    /**
     * Checks that each draft (barcode,stockCode) quantity is allocated
     * exactly once across one or more quote row instances. Does NOT assert
     * that price splits, stock holds or quote issuer are authorized.
     *
     * Deliberately unused by SaleQuoteArchive until the real PMS/provider
     * allocation policy and original draft scope are approved.
     */
    public static void requireConserved(
            List<DraftLine> draft, List<CanonicalSaleQuote.PricedLine> proposed) {
        Objects.requireNonNull(draft, "Draft identity rows required");
        Objects.requireNonNull(proposed, "Proposed quote lines required");
        if (draft.isEmpty() || draft.size() > MAX_LINES
                || proposed.isEmpty() || proposed.size() > MAX_LINES) {
            throw new IllegalArgumentException("Invalid proposed line count");
        }
        var unpriced = List.copyOf(draft);
        var priced = List.copyOf(proposed);

        Map<Identity, Long> expected = new HashMap<>();
        for (var line : unpriced) {
            var key = new Identity(line.barcode(), line.stockCode());
            if (line.quantity() < 1 || line.quantity() > MAX_LINE_QUANTITY
                    || expected.putIfAbsent(key, (long) line.quantity()) != null) {
                throw new IllegalArgumentException(
                    "Invalid quantity or repeated draft identity");
            }
        }

        Map<Identity, Long> actual = new HashMap<>();
        for (var line : priced) {
            var key = new Identity(line.barcode(), line.stockCode());
            if (line.quantity() < 1 || line.quantity() > MAX_LINE_QUANTITY
                    || !expected.containsKey(key)) {
                throw new IllegalArgumentException("Unapproved quote identity or quantity");
            }
            actual.merge(key, (long) line.quantity(), Math::addExact);
        }
        if (!expected.equals(actual)) {
            throw new IllegalArgumentException("Proposed quote does not conserve draft quantities");
        }
    }
}
