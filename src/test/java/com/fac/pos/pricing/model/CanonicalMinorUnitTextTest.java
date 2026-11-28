package com.fac.pos.pricing.model;

import static org.junit.jupiter.api.Assertions.*;
import com.fac.pos.pricing.model.QuoteAmountCalculator.CurrencyUnit;
import org.junit.jupiter.api.Test;

class CanonicalMinorUnitTextTest {
    @Test
    void rendersFixedScaleAsciiAmountsWithoutDoubleOrRounding() {
        var tryTwo = new CurrencyUnit("TRY", 2);
        assertEquals("0.00", CanonicalMinorUnitText.format(0, tryTwo));
        assertEquals("0.01", CanonicalMinorUnitText.format(1, tryTwo));
        assertEquals("0.99", CanonicalMinorUnitText.format(99, tryTwo));
        assertEquals("1.00", CanonicalMinorUnitText.format(100, tryTwo));
        assertEquals("12.34", CanonicalMinorUnitText.format(1234, tryTwo));
        assertEquals("92233720368547758.07",
            CanonicalMinorUnitText.format(Long.MAX_VALUE, tryTwo));
    }

    @Test
    void explicitZeroToThreeCurrencyScalesPreserveAllDigits() {
        assertEquals("12", CanonicalMinorUnitText.format(12,
            new CurrencyUnit("JPY", 0)));
        assertEquals("1.2", CanonicalMinorUnitText.format(12,
            new CurrencyUnit("TST", 1)));
        assertEquals("0.001", CanonicalMinorUnitText.format(1,
            new CurrencyUnit("KWD", 3)));
        assertEquals("12.345", CanonicalMinorUnitText.format(12_345,
            new CurrencyUnit("KWD", 3)));
        assertEquals("0.000", CanonicalMinorUnitText.format(0,
            new CurrencyUnit("KWD", 3)));
        assertEquals("12.34", CanonicalMinorUnitText.format(1234,
            new CurrencyUnit("USD", 2)));
    }

    @Test
    void fullBoundaryRoundTripWithExactDecimalParser() {
        for (int digits = 0; digits <= 3; digits++) {
            var currency = new CurrencyUnit("TST", digits);
            for (long value : new long[]{
                0, 1, 2, 9, 10, 99, 100, 101, 1234,
                9_999_999_999L, Long.MAX_VALUE - 1, Long.MAX_VALUE
            }) {
                String canonical = CanonicalMinorUnitText.format(value, currency);
                assertEquals(value, ExactMinorUnitAmount.parse(canonical, currency));
                assertFalse(canonical.contains(","));
                assertFalse(canonical.contains("E"));
                assertFalse(canonical.startsWith("+"));
            }
        }
    }

    @Test
    void rejectsNegativeOrUnknownCurrencyWithoutMakingAssumptions() {
        assertThrows(IllegalArgumentException.class,
            () -> CanonicalMinorUnitText.format(-1, new CurrencyUnit("TRY", 2)));
        assertThrows(IllegalArgumentException.class,
            () -> CanonicalMinorUnitText.format(Long.MIN_VALUE,
                new CurrencyUnit("TRY", 2)));
        assertThrows(NullPointerException.class,
            () -> CanonicalMinorUnitText.format(0, null));
    }
}
