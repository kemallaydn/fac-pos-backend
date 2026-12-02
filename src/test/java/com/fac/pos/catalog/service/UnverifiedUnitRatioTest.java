package com.fac.pos.catalog.service;

import static org.junit.jupiter.api.Assertions.*;
import java.math.BigInteger;
import org.junit.jupiter.api.Test;

class UnverifiedUnitRatioTest {
    @Test void exactRationalMathAndInversion() {
        var ratio = new UnverifiedUnitRatio(1000, 1);
        assertEquals(new BigInteger("9007199254740993000"),
            ratio.exactApply(new BigInteger("9007199254740993")));
        assertEquals(new UnverifiedUnitRatio(1, 1000), ratio.inverted());
        assertEquals(BigInteger.ONE,
            new UnverifiedUnitRatio(1, 1000).exactApply(BigInteger.valueOf(1000)));
        assertThrows(ArithmeticException.class,
            () -> new UnverifiedUnitRatio(1, 3).exactApply(BigInteger.ONE));
    }
    @Test void rejectsImpreciseOrUnboundedRatios() {
        assertThrows(IllegalArgumentException.class, () -> new UnverifiedUnitRatio(0, 1));
        assertThrows(IllegalArgumentException.class, () -> new UnverifiedUnitRatio(1, 0));
        assertThrows(IllegalArgumentException.class, () -> new UnverifiedUnitRatio(-1, 1));
        assertThrows(IllegalArgumentException.class, () -> new UnverifiedUnitRatio(4, 2));
        assertThrows(IllegalArgumentException.class, () -> new UnverifiedUnitRatio(1_000_000_000_001L, 1));
        assertThrows(IllegalArgumentException.class, () -> new UnverifiedUnitRatio(1, 1_000_000_000_001L));
        assertThrows(IllegalArgumentException.class, () ->
            new UnverifiedUnitRatio(1, 2).exactApply(BigInteger.valueOf(-1)));
    }
    @Test void cyclesHaveNoImplicitConversionApproval() {
        var ab = new UnverifiedUnitRatio(2, 1);
        var bc = new UnverifiedUnitRatio(3, 1);
        var ca = new UnverifiedUnitRatio(1, 5);
        assertFalse(new UnverifiedUnitRatio(6, 1).equivalent(ca.inverted()));
        assertTrue(ab.inverted().equivalent(new UnverifiedUnitRatio(1, 2)));
        // Graph consistency/approval is NOT inferred from individually valid edges.
    }
}
