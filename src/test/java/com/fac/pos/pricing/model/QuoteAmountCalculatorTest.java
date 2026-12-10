package com.fac.pos.pricing.model;

import static com.fac.pos.pricing.model.QuoteAmountCalculator.*;
import static com.fac.pos.pricing.model.QuoteAmountCalculator.TaxTreatment.*;
import static com.fac.pos.pricing.model.QuoteAmountCalculator.TaxRounding.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class QuoteAmountCalculatorTest {
    private final CurrencyUnit tryUnit = new CurrencyUnit("TRY", 2);

    @Test
    void includedAndExcludedTaxesAreExplicitlyDifferent() {
        var line = new Line(tryUnit, 12000, 2, 2000);
        var included = calculate(new Policy(tryUnit, INCLUDED, HALF_UP), List.of(line));
        assertEquals(new Amounts(20000, 4000, 24000), included.total());
        var excluded = calculate(new Policy(tryUnit, EXCLUDED, HALF_UP), List.of(line));
        assertEquals(new Amounts(24000, 4800, 28800), excluded.total());
    }

    @Test
    void roundsOncePerLineThenSumsAndRequiresExplicitRounding() {
        var one = new Line(tryUnit, 5, 1, 1000);
        assertEquals(new Amounts(10, 2, 12),
            calculate(new Policy(tryUnit, EXCLUDED, HALF_UP), List.of(one, one)).total());
        assertEquals(new Amounts(10, 0, 10),
            calculate(new Policy(tryUnit, EXCLUDED, HALF_EVEN), List.of(one, one)).total());
        assertEquals(new Amounts(10, 0, 10),
            calculate(new Policy(tryUnit, EXCLUDED, DOWN), List.of(one, one)).total());
        assertEquals(new Amounts(10, 1, 11),
            calculate(new Policy(tryUnit, EXCLUDED, HALF_UP),
                List.of(new Line(tryUnit, 5, 2, 1000))).total());
        assertThrows(NullPointerException.class, () -> new Policy(tryUnit, INCLUDED, null));
    }

    @Test
    void mixedUnitsInvalidQuantitiesAndOverflowFailClosed() {
        var policy = new Policy(tryUnit, EXCLUDED, HALF_UP);
        assertThrows(IllegalArgumentException.class, () -> calculate(policy, List.of()));
        assertThrows(IllegalArgumentException.class, () -> calculate(policy,
            List.of(new Line(new CurrencyUnit("USD", 2), 1, 1, 0))));
        assertThrows(IllegalArgumentException.class, () -> calculate(policy,
            List.of(new Line(new CurrencyUnit("TRY", 0), 1, 1, 0))));
        assertThrows(IllegalArgumentException.class, () -> new CurrencyUnit("try", 2));
        assertThrows(IllegalArgumentException.class, () -> new Line(tryUnit, 1, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new Line(tryUnit, -1, 1, 0));
        assertThrows(IllegalArgumentException.class, () -> new Line(tryUnit, 1, 1, 10001));
        assertThrows(ArithmeticException.class, () -> calculate(policy,
            List.of(new Line(tryUnit, Long.MAX_VALUE, 2, 0))));
        assertThrows(ArithmeticException.class, () -> calculate(policy,
            List.of(new Line(tryUnit, Long.MAX_VALUE, 1, 1))));
        assertThrows(ArithmeticException.class, () -> calculate(policy, List.of(
            new Line(tryUnit, Long.MAX_VALUE, 1, 0), new Line(tryUnit, 1, 1, 0))));
        assertEquals(new Amounts(Long.MAX_VALUE, 0, Long.MAX_VALUE),
            calculate(policy, List.of(new Line(tryUnit, Long.MAX_VALUE, 1, 0))).total());
    }

    @Test
    void exhaustiveSmallValuesPreserveNonnegativeComponentsAndExactTotals() {
        for (var treatment : TaxTreatment.values()) {
            for (var rounding : TaxRounding.values()) {
                for (int value = 0; value <= 100; value++) {
                    for (int rate : new int[]{0, 100, 1000, 2000, 9999, 10000}) {
                        var policy = new Policy(tryUnit, treatment, rounding);
                        var amount = calculate(policy, List.of(new Line(tryUnit, value, 3, rate))).total();
                        assertTrue(amount.netMinor() >= 0 && amount.taxMinor() >= 0);
                        assertEquals(amount.grossMinor(), amount.netMinor() + amount.taxMinor());
                        if (treatment == INCLUDED) assertEquals(value * 3L, amount.grossMinor());
                        else assertEquals(value * 3L, amount.netMinor());
                    }
                }
            }
        }
    }
    @Test
    void basketIncludedVatRoundsOnceRatherThanPerLine() {
        var policy = new Policy(tryUnit, INCLUDED, HALF_UP);
        var line = new Line(tryUnit, 3, 1, 2000);
        assertEquals(2, calculate(policy, List.of(line, line)).total().taxMinor());
        assertEquals(1, includedBasketVat(policy, List.of(line, line)));
        assertEquals(0, includedBasketVat(new Policy(tryUnit, INCLUDED, HALF_EVEN), List.of(line)));
        assertEquals(0, includedBasketVat(new Policy(tryUnit, INCLUDED, DOWN), List.of(line)));
    }

    @Test
    void basketVatMixedRatesAndOrderRemainExact() {
        var policy = new Policy(tryUnit, INCLUDED, HALF_UP);
        var a = new Line(tryUnit, 120, 2, 2000);
        var b = new Line(tryUnit, 110, 3, 1000);
        assertEquals(70, includedBasketVat(policy, List.of(a,b)));
        assertEquals(70, includedBasketVat(policy, List.of(b,a)));
        assertEquals(0, includedBasketVat(policy, List.of(new Line(tryUnit, 100, 1, 0))));
    }

    @Test
    void basketVatRejectsMixedCurrencyExcludedPolicyAndOverflow() {
        var policy = new Policy(tryUnit, INCLUDED, HALF_UP);
        assertThrows(IllegalArgumentException.class, () -> includedBasketVat(policy, List.of()));
        assertThrows(IllegalArgumentException.class, () -> includedBasketVat(policy,
            List.of(new Line(new CurrencyUnit("USD", 2), 100, 1, 2000))));
        assertThrows(IllegalArgumentException.class, () -> includedBasketVat(
            new Policy(tryUnit, EXCLUDED, HALF_UP), List.of(new Line(tryUnit, 100, 1, 2000))));
        assertThrows(ArithmeticException.class, () -> includedBasketVat(policy,
            List.of(new Line(tryUnit, Long.MAX_VALUE, 2, 0))));
        assertThrows(ArithmeticException.class, () -> includedBasketVat(policy,
            List.of(new Line(tryUnit, Long.MAX_VALUE, 1, 0), new Line(tryUnit, 1, 1, 0))));
    }
}
