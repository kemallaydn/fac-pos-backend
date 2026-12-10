package com.fac.pos.pricing.model;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;

/**
 * PROPOSED characterization of observed legacy price-LIST priority, not a
 * price selector or a verified PMS contract. Returns candidate row positions,
 * NEVER amounts, units, tax rates, stock authority or a sale decision.
 *
 * The legacy HOPI precedence and missing-list behavior require provider
 * fixtures and legal review before any financial use.
 */
public final class LegacyPriceListPreference {
    private LegacyPriceListPreference() {}

    /**
     * An explicitly normalized numeric price-list reference. Real PMS 'num'
     * types are NOT approved; the adapter must not infer them.
     */
    public record ListRef(int number) {
        public ListRef {
            if (number < 0) {
                throw new IllegalArgumentException("Negative price-list reference");
            }
        }
    }

    /**
     * Returns unique, ordered row indices for characterization only:
     * HOPI: 7, barcode-preferred number, first available entry;
     * otherwise: barcode-preferred number, first available entry only if a
     * normalized preferred number is present.
     * Missing matches are omitted. An empty list stays empty (never 0 price).
     */
    public static List<Integer> candidateIndices(
            List<ListRef> entries, Integer preferredNumber, boolean hopiCustomer) {
        Objects.requireNonNull(entries, "Price-list references required");
        if (entries.size() > 500) {
            throw new IllegalArgumentException("Too many price-list references");
        }
        if (preferredNumber != null && preferredNumber < 0) {
            throw new IllegalArgumentException("Negative preferred reference");
        }
        var snapshot = List.copyOf(entries);
        var seen = new HashSet<Integer>();
        for (var ref : snapshot) {
            if (!seen.add(ref.number())) {
                throw new IllegalArgumentException("Ambiguous duplicate price-list reference");
            }
        }
        // Absent or unnormalized non-HOPI reference is not price authority.
        if (!hopiCustomer && preferredNumber == null) return List.of();
        var ordered = new ArrayList<Integer>();
        if (hopiCustomer) appendIndex(snapshot, 7, ordered);
        if (preferredNumber != null) appendIndex(snapshot, preferredNumber, ordered);
        if (!snapshot.isEmpty() && !ordered.contains(0)) ordered.add(0);
        return List.copyOf(ordered);
    }

    private static void appendIndex(
            List<ListRef> entries, int number, List<Integer> output) {
        for (int index = 0; index < entries.size(); index++) {
            if (entries.get(index).number() == number) {
                if (!output.contains(index)) output.add(index);
                return;
            }
        }
    }
}
