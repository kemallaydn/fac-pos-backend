package com.fac.pos.catalog.adapter;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;

/**
 * OBSERVED legacy product list presentation rule, isolated for future authorized
 * PMS list work. It is NOT a catalog endpoint, price, stock or sale authority.
 *
 * Old Home/Small/index.js flattens productDetail, truncates to 1500 raw rows,
 * then keeps the first occurrence of each barcode. Do not swap the ordering of
 * truncation and deduplication: that changes visible data.
 *
 * PROPOSED SAFETY: malformed barcode identities fail closed instead of
 * silently accepting a product. No provider call or other side effect.
 */
public final class LegacyProductListBarcodeOrder {
    public static final int OBSERVED_RAW_ROW_CAP = 1500;

    private LegacyProductListBarcodeOrder() {}

    public static List<String> firstObservedBarcodes(List<String> orderedProviderBarcodes) {
        Objects.requireNonNull(orderedProviderBarcodes, "orderedProviderBarcodes");
        int limit = Math.min(orderedProviderBarcodes.size(), OBSERVED_RAW_ROW_CAP);
        var seen = new HashSet<String>();
        var result = new ArrayList<String>();
        for (int i = 0; i < limit; i++) {
            String barcode = orderedProviderBarcodes.get(i);
            if (barcode == null || !barcode.matches("[A-Za-z0-9._-]{1,64}")) {
                throw new IllegalArgumentException("Untrusted PMS barcode in legacy product list");
            }
            if (seen.add(barcode)) result.add(barcode);
        }
        return List.copyOf(result);
    }
}
