package com.fac.pos.pricing.model;

import static org.junit.jupiter.api.Assertions.*;
import com.fac.pos.pricing.model.QuoteAmountCalculator.CurrencyUnit;
import org.junit.jupiter.api.Test;

class ExactMinorUnitAmountTest {
    private final CurrencyUnit tryTwo = new CurrencyUnit("TRY", 2);

    @Test
    void exactCanonicalMajorToMinorConversionHasNoRoundingOrDouble() {
        assertEquals(0L, ExactMinorUnitAmount.parse("0.00", tryTwo));
        assertEquals(1L, ExactMinorUnitAmount.parse("0.01", tryTwo));
        assertEquals(100L, ExactMinorUnitAmount.parse("1.00", tryTwo));
        assertEquals(1234L, ExactMinorUnitAmount.parse("12.34", tryTwo));
        assertEquals(9223372036854775807L,
            ExactMinorUnitAmount.parse("92233720368547758.07", tryTwo));
        assertEquals(1234L,
            ExactMinorUnitAmount.parse("12.34", new CurrencyUnit("USD", 2)));
    }

    @Test
    void respectsExplicitZeroOneAndThreeFractionalDigitUnits() {
        assertEquals(12L,
            ExactMinorUnitAmount.parse("12", new CurrencyUnit("JPY", 0)));
        assertEquals(123L,
            ExactMinorUnitAmount.parse("12.3", new CurrencyUnit("TST", 1)));
        assertEquals(12345L,
            ExactMinorUnitAmount.parse("12.345", new CurrencyUnit("KWD", 3)));
        assertEquals(0L,
            ExactMinorUnitAmount.parse("0", new CurrencyUnit("JPY", 0)));
        assertEquals(1L,
            ExactMinorUnitAmount.parse("0.001", new CurrencyUnit("KWD", 3)));
    }

    @Test
    void rejectsAmbiguousHumanInputAndImplicitRounding() {
        for (String input : new String[]{
            "", "12", "12.3", "12.345", "12,34", "1,234.00",
            "01.00", "00.01", ".01", "1.", "+1.00", "-1.00", "-0.00",
            " 1.00", "1.00 ", "1e2", "1E2", "NaN", "Infinity", 
            "1_000.00", "１２.３４", "١.٢٣", "1\n.00"
        }) {
            assertThrows(IllegalArgumentException.class,
                () -> ExactMinorUnitAmount.parse(input, tryTwo), input);
        }
        assertThrows(IllegalArgumentException.class,
            () -> ExactMinorUnitAmount.parse(null, tryTwo));
        assertThrows(IllegalArgumentException.class,
            () -> ExactMinorUnitAmount.parse("9".repeat(1000), tryTwo));
        assertThrows(NullPointerException.class,
            () -> ExactMinorUnitAmount.parse("12.34", null));
    }

    @Test
    void rejectsOverflowInsteadOfTruncatingOrWrapping() {
        assertThrows(ArithmeticException.class,
            () -> ExactMinorUnitAmount.parse("92233720368547758.08", tryTwo));
        assertThrows(ArithmeticException.class,
            () -> ExactMinorUnitAmount.parse("999999999999999999999999.99", tryTwo));
        assertThrows(IllegalArgumentException.class,
            () -> ExactMinorUnitAmount.parse("12.00", new CurrencyUnit("JPY", 0)));
        assertThrows(IllegalArgumentException.class,
            () -> ExactMinorUnitAmount.parse("12.345", new CurrencyUnit("TRY", 2)));
    }
}
