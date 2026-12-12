package com.fac.pos.catalog.model;

/** Literal bounded catalog text, without rewriting identities or display labels. */
public final class InternalCatalogText {
    private InternalCatalogText() {}

    static boolean validBoundedText(String value, int maxLength) {
        // String.codePoints combines a valid surrogate pair. An isolated
        // UTF-16 surrogate remains in the reserved range and cannot reach JDBC.
        return value != null && value.length() <= maxLength &&
            value.equals(value.strip()) &&
            value.codePoints().noneMatch(cp -> Character.isISOControl(cp) ||
                (cp >= Character.MIN_SURROGATE && cp <= Character.MAX_SURROGATE));
    }

    public static boolean validLabel(String value, int maxLength) {
        return validBoundedText(value, maxLength) && !value.isBlank();
    }
}
