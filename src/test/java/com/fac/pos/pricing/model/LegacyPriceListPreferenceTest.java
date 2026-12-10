package com.fac.pos.pricing.model;

import static org.junit.jupiter.api.Assertions.*;
import static com.fac.pos.pricing.model.LegacyPriceListPreference.*;
import java.util.List;
import org.junit.jupiter.api.Test;

class LegacyPriceListPreferenceTest {
    private final List<ListRef> entries = List.of(
        new ListRef(2), new ListRef(3), new ListRef(7));

    @Test
    void hopiPrefersSevenThenBarcodeReferenceThenFirstWithNoPriceData() {
        assertEquals(List.of(2, 1, 0), candidateIndices(entries, 3, true));
        assertEquals(List.of(2, 0), candidateIndices(entries, 7, true));
        assertEquals(List.of(2, 0), candidateIndices(entries, null, true));
    }

    @Test
    void withoutHopiPrefersBarcodeReferenceThenFirst() {
        assertEquals(List.of(1, 0), candidateIndices(entries, 3, false));
        assertEquals(List.of(0), candidateIndices(entries, 2, false));
        assertEquals(List.of(0), candidateIndices(entries, 100, false));
        assertEquals(List.of(), candidateIndices(entries, null, false));
    }

    @Test
    void missingReferenceNeverFallsBackForNonHopiEvenWithAvailableRows() {
        assertEquals(List.of(), candidateIndices(List.of(new ListRef(7)), null, false));
        assertEquals(List.of(0), candidateIndices(List.of(new ListRef(7)), null, true));
        assertEquals(List.of(0), candidateIndices(List.of(new ListRef(2)), 99, false));
        assertEquals(List.of(0), candidateIndices(List.of(new ListRef(2)), null, true));
    }

    @Test
    void noCandidateNeverInventsFreePriceOrNumber() {
        assertEquals(List.of(), candidateIndices(List.of(), 7, true));
        assertEquals(List.of(), candidateIndices(List.of(), null, false));
        assertEquals(List.of(0), candidateIndices(List.of(new ListRef(7)), 7, true));
    }

    @Test
    void ambiguousAndMalformedReferencesFailClosedWithoutMutatingInput() {
        assertThrows(IllegalArgumentException.class,
            () -> candidateIndices(List.of(new ListRef(2), new ListRef(2)), 2, false));
        assertThrows(IllegalArgumentException.class,
            () -> candidateIndices(entries, -1, true));
        assertThrows(IllegalArgumentException.class, () -> new ListRef(-1));
        assertThrows(NullPointerException.class,
            () -> candidateIndices(null, null, false));
        assertThrows(NullPointerException.class,
            () -> candidateIndices(java.util.Arrays.asList(new ListRef(1), null), null, false));
        assertEquals(List.of(new ListRef(2), new ListRef(3), new ListRef(7)), entries);
    }
}
