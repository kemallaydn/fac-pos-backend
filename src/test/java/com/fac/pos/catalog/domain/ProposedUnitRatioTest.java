package com.fac.pos.catalog.domain;

import static org.junit.jupiter.api.Assertions.*;
import static com.fac.pos.catalog.domain.ProposedUnitRatio.*;
import java.math.BigInteger;
import org.junit.jupiter.api.Test;

class ProposedUnitRatioTest {
    @Test
    void exactThousandthAndUnreducedRatioStayFractional() {
        assertEquals(new ExactQuantity(BigInteger.ONE, BigInteger.valueOf(1000)),
                multiplyExact(1, 1, 1000));
        assertEquals(new ExactQuantity(BigInteger.valueOf(3), BigInteger.valueOf(2)),
                multiplyExact(3, 2, 4));
        assertEquals(new ExactQuantity(BigInteger.valueOf(100_000), BigInteger.ONE),
                multiplyExact(100_000, 1000, 1000));
    }

    @Test
    void usesExactIntegerArithmeticWithoutFloatingPointOrTruncation() {
        assertEquals(new ExactQuantity(new BigInteger("99999000000000"), BigInteger.ONE),
                multiplyExact(99_999, 1_000_000_000, 1));
        assertEquals(new ExactQuantity(BigInteger.ONE, BigInteger.valueOf(1_000_000_000)),
                multiplyExact(1, 1, 1_000_000_000));
    }

    @Test
    void legacyZeroOrNegativeAndUnsafeFactorsFailClosed() {
        for (long factor : new long[]{Long.MIN_VALUE, -1, 0, 1_000_000_001L,
                Long.MAX_VALUE}) {
            assertThrows(IllegalArgumentException.class,
                    () -> multiplyExact(1, factor, 1));
            assertThrows(IllegalArgumentException.class,
                    () -> multiplyExact(1, 1, factor));
        }
        for (int count : new int[]{Integer.MIN_VALUE, -1, 0, 100_001, Integer.MAX_VALUE}) {
            assertThrows(IllegalArgumentException.class,
                    () -> multiplyExact(count, 1, 1));
        }
    }

    @Test
    void cannotConstructNoncanonicalOrZeroQuantity() {
        assertThrows(IllegalArgumentException.class,
                () -> new ExactQuantity(BigInteger.valueOf(2), BigInteger.valueOf(4)));
        assertThrows(IllegalArgumentException.class,
                () -> new ExactQuantity(BigInteger.ZERO, BigInteger.ONE));
        assertThrows(IllegalArgumentException.class,
                () -> new ExactQuantity(BigInteger.ONE, BigInteger.ZERO));
        assertThrows(NullPointerException.class,
                () -> new ExactQuantity(null, BigInteger.ONE));
    }
}
