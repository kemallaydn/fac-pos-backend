package com.fac.pos.catalog.domain;

import static com.fac.pos.catalog.domain.ProposedUnitTaggedConservation.*;
import static org.junit.jupiter.api.Assertions.*;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

class ProposedUnitTaggedConservationTest {
    private static TaggedQuantity q(String unit, long numerator, long denominator) {
        return new TaggedQuantity(new UnitTag(unit),
                new ProposedUnitRatio.ExactQuantity(
                        BigInteger.valueOf(numerator), BigInteger.valueOf(denominator)));
    }

    @Test
    void matchingUnitFractionalPartsConserveExactlyWithoutMutatingCallerOrder() {
        var first = q("KG", 1, 3);
        var second = q("KG", 1, 6);
        var parts = new ArrayList<>(List.of(first, second));
        assertDoesNotThrow(() -> requireConserved(q("KG", 1, 2), parts));
        assertEquals(List.of(first, second), parts);
        assertDoesNotThrow(() -> requireConserved(q("KG", 1, 1000),
                List.of(q("KG", 1, 2000), q("KG", 1, 2000))));
        // Distinct instances with the same explicit tag carry the same identity.
        assertDoesNotThrow(() -> requireConserved(q("AD", 3, 2),
                List.of(q("AD", 1, 2), q("AD", 1, 1))));
    }

    @Test
    void numericallyEqualPartsNeverAuthorizeDifferentUnitIdentity() {
        assertThrows(IllegalArgumentException.class,
                () -> requireConserved(q("KG", 1, 2), List.of(q("G", 1, 2))));
        assertThrows(IllegalArgumentException.class,
                () -> requireConserved(q("AD", 1, 1), List.of(q("KG", 1, 1))));
        assertThrows(IllegalArgumentException.class,
                () -> requireConserved(q("KG", 1, 2),
                        List.of(q("KG", 1, 3), q("G", 1, 6))));
        // Even a coincidentally matching sum is not permission for conversion.
        assertThrows(IllegalArgumentException.class,
                () -> requireConserved(q("KG", 1, 1),
                        List.of(q("G", 1, 2), q("G", 1, 2))));
    }

    @Test
    void equalUnitsStillRejectUnderOrOverAllocationAndBadCollections() {
        assertThrows(IllegalArgumentException.class,
                () -> requireConserved(q("KG", 1, 2), List.of(q("KG", 1, 3))));
        assertThrows(IllegalArgumentException.class,
                () -> requireConserved(q("KG", 1, 2),
                        List.of(q("KG", 1, 3), q("KG", 1, 3))));
        assertThrows(IllegalArgumentException.class,
                () -> requireConserved(q("KG", 1, 1), List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> requireConserved(q("KG", 1, 1),
                        Collections.nCopies(501, q("KG", 1, 1))));
        assertThrows(NullPointerException.class,
                () -> requireConserved(null, List.of(q("KG", 1, 1))));
        assertThrows(NullPointerException.class,
                () -> requireConserved(q("KG", 1, 1), null));
        assertThrows(NullPointerException.class,
                () -> requireConserved(q("KG", 1, 1),
                        Arrays.asList(q("KG", 1, 2), null)));
    }

    @Test
    void malformedImplicitOrNoncanonicalUnitsFailClosed() {
        for (var invalid : List.of("", " ", "ad", "Kg", " KG", "KG ",
                "KG/G", "KG.G", "BIRIM_1234567890123456", "KG\n")) {
            assertThrows(IllegalArgumentException.class, () -> new UnitTag(invalid));
        }
        assertThrows(NullPointerException.class, () -> new UnitTag(null));
        assertThrows(NullPointerException.class,
                () -> new TaggedQuantity(null,
                        new ProposedUnitRatio.ExactQuantity(BigInteger.ONE, BigInteger.ONE)));
        assertThrows(NullPointerException.class,
                () -> new TaggedQuantity(new UnitTag("KG"), null));
        assertNotEquals(new UnitTag("KG"), new UnitTag("G"));
    }
}
