package com.fac.pos.catalog.model;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class InternalCatalogSearchTextTest {
    @Test
    void optionalAndRequiredAdmissionPreserveExistingBounds() {
        assertTrue(InternalCatalogSearchText.validOptional(null));
        assertTrue(InternalCatalogSearchText.validOptional(""));
        assertTrue(InternalCatalogSearchText.validOptional("a"));
        assertFalse(InternalCatalogSearchText.validRequired(null));
        assertFalse(InternalCatalogSearchText.validRequired(""));
        assertFalse(InternalCatalogSearchText.validRequired("a"));
        for (String bad : new String[]{" leading", "trailing ", "x".repeat(65),
                "El\nma", "El\u0080ma", "El\u009fma"}) {
            assertFalse(InternalCatalogSearchText.validOptional(bad));
            assertFalse(InternalCatalogSearchText.validRequired(bad));
        }
    }

    @Test
    void isolatedOrReversedSurrogatesAreNotSearchable() {
        for (String bad : new String[]{"El\ud800ma", "El\udc00ma", "\udc00\ud800",
                "\ud800\ud800", "\udc00\udc00", "El\ud800", "\udc00El"}) {
            assertFalse(InternalCatalogSearchText.validOptional(bad));
            assertFalse(InternalCatalogSearchText.validRequired(bad));
        }
    }

    @Test
    void literalTurkishAndSupplementaryUnicodeRemainValid() {
        for (String valid : new String[]{"İncir", "000123", "El\ud83d\ude00ma",
                new String(Character.toChars(0x1D800)), "a".repeat(62) + "\ud83d\ude00"}) {
            assertTrue(InternalCatalogSearchText.validOptional(valid));
            assertTrue(InternalCatalogSearchText.validRequired(valid));
        }
        assertFalse(InternalCatalogSearchText.validRequired("a".repeat(63) + "\ud83d\ude00"));
    }
}
