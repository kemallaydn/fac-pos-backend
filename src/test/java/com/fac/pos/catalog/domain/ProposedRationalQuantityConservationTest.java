package com.fac.pos.catalog.domain;

import static org.junit.jupiter.api.Assertions.*;
import static com.fac.pos.catalog.domain.ProposedRationalQuantityConservation.*;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

class ProposedRationalQuantityConservationTest {
    private static ProposedUnitRatio.ExactQuantity q(long n, long d) {
        return new ProposedUnitRatio.ExactQuantity(
                BigInteger.valueOf(n), BigInteger.valueOf(d));
    }

    @Test
    void exactFractionalSplitsConserveWithoutRounding() {
        var parts = new ArrayList<>(List.of(q(1, 3), q(1, 6)));
        assertDoesNotThrow(() -> requireConserved(q(1, 2), parts));
        assertEquals(List.of(q(1, 3), q(1, 6)), parts);
        assertDoesNotThrow(() -> requireConserved(q(1, 1000),
                List.of(q(1, 2000), q(1, 2000))));
    }

    @Test
    void underAndOverallocationAlwaysFailClosed() {
        assertThrows(IllegalArgumentException.class,
                () -> requireConserved(q(1, 2), List.of(q(1, 3))));
        assertThrows(IllegalArgumentException.class,
                () -> requireConserved(q(1, 2), List.of(q(1, 3), q(1, 3))));
        assertThrows(IllegalArgumentException.class,
                () -> requireConserved(q(1, 1000), List.of(q(1, 1001))));
    }

    @Test
    void rejectsEmptyNullAndExcessParts() {
        assertThrows(NullPointerException.class,
                () -> requireConserved(null, List.of(q(1, 2))));
        assertThrows(NullPointerException.class,
                () -> requireConserved(q(1, 2), null));
        assertThrows(NullPointerException.class,
                () -> requireConserved(q(1, 2),
                        java.util.Arrays.asList(q(1, 2), null)));
        assertThrows(IllegalArgumentException.class,
                () -> requireConserved(q(1, 2), List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> requireConserved(q(1, 2),
                        Collections.nCopies(501, q(1, 1002))));
    }

    @Test
    void conservesLargeExactIntegerQuantity() {
        assertDoesNotThrow(() -> requireConserved(
                new ProposedUnitRatio.ExactQuantity(
                        new BigInteger("99999000000000"), BigInteger.ONE),
                List.of(new ProposedUnitRatio.ExactQuantity(
                        new BigInteger("99999000000000"), BigInteger.ONE))));
    }
}
