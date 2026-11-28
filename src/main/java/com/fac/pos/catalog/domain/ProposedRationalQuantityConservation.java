package com.fac.pos.catalog.domain;

import com.fac.pos.catalog.domain.ProposedUnitRatio.ExactQuantity;
import java.math.BigInteger;
import java.util.List;
import java.util.Objects;

/**
 * PROPOSED pure mathematical conservation check for splitting a positive
 * rational quantity into positive rational allocations. No real PMS unit,
 * barcode/weight decoding, stock hold, VAT, payment or fiscal authority.
 */
public final class ProposedRationalQuantityConservation {
    private ProposedRationalQuantityConservation() {}

    private static final int MAX_PARTS = 500;

    /**
     * Checks exact equality without converting to decimal or rounding.
     * Does not merge, reorder or change the caller's line instances.
     */
    public static void requireConserved(
            ExactQuantity original, List<ExactQuantity> allocations) {
        Objects.requireNonNull(original, "Original quantity required");
        Objects.requireNonNull(allocations, "Allocations required");
        if (allocations.isEmpty() || allocations.size() > MAX_PARTS) {
            throw new IllegalArgumentException("Invalid proposed allocation count");
        }
        var snapshot = List.copyOf(allocations);
        BigInteger sumNumerator = BigInteger.ZERO;
        BigInteger sumDenominator = BigInteger.ONE;
        for (var part : snapshot) {
            BigInteger numerator = sumNumerator.multiply(part.denominator())
                    .add(part.numerator().multiply(sumDenominator));
            BigInteger denominator = sumDenominator.multiply(part.denominator());
            BigInteger divisor = numerator.gcd(denominator);
            sumNumerator = numerator.divide(divisor);
            sumDenominator = denominator.divide(divisor);
        }
        if (!original.numerator().equals(sumNumerator)
                || !original.denominator().equals(sumDenominator)) {
            throw new IllegalArgumentException("Proposed quantity allocation is not conserved");
        }
    }
}
