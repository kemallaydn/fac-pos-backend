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
        // codePoints combines a valid surrogate pair; an isolated UTF-16
        // surrogate remains in the reserved range and must never reach JDBC.
        return query.length() <= 64 && query.equals(query.strip()) &&
            query.codePoints().noneMatch(cp -> Character.isISOControl(cp) ||
                (cp >= Character.MIN_SURROGATE && cp <= Character.MAX_SURROGATE));
    }
}
