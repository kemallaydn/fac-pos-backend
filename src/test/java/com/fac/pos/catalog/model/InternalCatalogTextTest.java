package com.fac.pos.catalog.model;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class InternalCatalogTextTest {
    @Test
    void labelsRejectMalformedUnicodeControlsBlankAndOversize() {
        for (int bound : new int[]{120, 200}) {
            for (String value : new String[]{null, "", " ", " Elma", "Elma ",
                    "El\nma", "El\u0080ma", "El\u009fma", "El\ud800ma",
                    "El\udc00ma", "\udc00\ud800", "\ud800\ud800",
                    "a".repeat(bound + 1)}) {
                assertFalse(InternalCatalogText.validLabel(value, bound));
            }
        }
    }

    @Test
    void literalTurkishAndPairedSupplementaryLabelsKeepUtf16Bounds() {
        for (int bound : new int[]{120, 200}) {
            assertTrue(InternalCatalogText.validLabel("İçecek · Şeftali", bound));
            assertTrue(InternalCatalogText.validLabel("Elma \ud83c\udf4e", bound));
            assertTrue(InternalCatalogText.validLabel("a".repeat(bound), bound));
            assertTrue(InternalCatalogText.validLabel("a".repeat(bound - 2) + "\ud83c\udf4e", bound));
            assertFalse(InternalCatalogText.validLabel("a".repeat(bound - 1) + "\ud83c\udf4e", bound));
        }
    }
}
