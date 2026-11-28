package com.fac.pos.pricing.model;

import com.fac.pos.pricing.model.QuoteAmountCalculator.CurrencyUnit;
import java.math.BigDecimal;
import java.util.Objects;

/**
 * Exact representation boundary for a FUTURE VERIFIED price source.
 *
 * Accepts canonical major-unit decimal TEXT only under an explicitly supplied
 * currency and scale. It does not inspect raw PMS data, establish its units,
 * validate provider signatures, select prices, round, or authorize checkout.
 */
public final class ExactMinorUnitAmount {
    private ExactMinorUnitAmount() {}

    public static long parse(String majorText, CurrencyUnit currency) {
        Objects.requireNonNull(currency, "Explicit currency unit required");
        // Bounded length prevents untrusted huge numeric strings reaching BigDecimal.
        if (majorText == null || majorText.isEmpty() || majorText.length() > 32) {
            throw new IllegalArgumentException("Invalid canonical amount text");
        }
        String integer = "(?:0|[1-9][0-9]*)";
        String allowed = currency.minorDigits() == 0
            ? integer : integer + "\\.[0-9]{" + currency.minorDigits() + "}";
        if (!majorText.matches(allowed)) {
            throw new IllegalArgumentException("Invalid canonical amount text");
        }
        // No floating point, local rounding, implicit major/minor unit guess,
        // currency conversion or alternate punctuation allowed.
        return new BigDecimal(majorText)
            .movePointRight(currency.minorDigits()).longValueExact();
    }
}
