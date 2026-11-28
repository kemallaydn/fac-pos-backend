package com.fac.pos.pricing.model;

import com.fac.pos.pricing.model.QuoteAmountCalculator.CurrencyUnit;
import java.math.BigDecimal;
import java.util.Objects;

/**
 * Pure representation for future VERIFIED nonnegative monetary amounts.
 *
 * Does not infer an amount, provider currency, valid price, tax, settlement
 * policy or payment authority. The caller must independently establish all
 * those facts. No networking, Spring wiring or persistence.
 */
public final class CanonicalMinorUnitText {
    private CanonicalMinorUnitText() {}

    /**
     * Formats an explicitly scaled nonnegative integer amount as canonical,
     * fixed-scale, ASCII major-unit decimal text. Never use floating point,
     * locale grouping, rounding or currency inference for this boundary.
     */
    public static String format(long minorUnits, CurrencyUnit currency) {
        Objects.requireNonNull(currency, "Explicit currency unit required");
        if (minorUnits < 0) {
            throw new IllegalArgumentException("Negative amount is not a proposed sale price");
        }
        return BigDecimal.valueOf(minorUnits, currency.minorDigits()).toPlainString();
    }
}
