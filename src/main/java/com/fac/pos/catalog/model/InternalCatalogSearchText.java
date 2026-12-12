package com.fac.pos.catalog.model;

/** Shared identity-search admission, before authorization or repository access. */
public final class InternalCatalogSearchText {
    private InternalCatalogSearchText() {}

    public static boolean validOptional(String query) {
        return query == null || validText(query);
    }

    public static boolean validRequired(String query) {
        return query != null && query.length() >= 2 && validText(query);
    }

    private static boolean validText(String query) {
        return InternalCatalogText.validBoundedText(query, 64);
    }
}
