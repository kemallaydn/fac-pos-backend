package com.fac.pos.catalog.domain;

import java.math.BigInteger;
import java.util.Objects;

/**
 * Isolated, PROPOSED rational quantity boundary. Does not interpret PMS unit,
 * unitDesc, ptype, barcode encoding, scale calibration, price, stock, VAT or
 * fiscal authority. Never wire this into a sale without approved vendor facts.
 */
public final class ProposedUnitRatio {
    private ProposedUnitRatio() {}

    // Proposed engineering limits, NOT provider/legal unit granularity.
    private static final int MAX_COUNT = 100_000;
    private static final long MAX_FACTOR = 1_000_000_000L;

    /** Canonical positive fraction: no floating point and no rounding. */
    public record ExactQuantity(BigInteger numerator, BigInteger denominator) {
        public ExactQuantity {
            Objects.requireNonNull(numerator, "Numerator required");
            Objects.requireNonNull(denominator, "Denominator required");
            if (numerator.signum() <= 0 || denominator.signum() <= 0
                    || !numerator.gcd(denominator).equals(BigInteger.ONE)) {
                throw new IllegalArgumentException("Quantity must be positive and reduced");
            }
        }
    }

    /**
     * Interprets only an explicitly supplied mathematical ratio
     * count * numeratorFactor / denominatorFactor.
     * This is NOT a mapping of legacy unitMultiplier/unitDivisor semantics.
     * Zero, missing, negative and unbounded values fail closed.
     */
    public static ExactQuantity multiplyExact(
            int count, long numeratorFactor, long denominatorFactor) {
        if (count < 1 || count > MAX_COUNT
                || numeratorFactor < 1 || numeratorFactor > MAX_FACTOR
                || denominatorFactor < 1 || denominatorFactor > MAX_FACTOR) {
            throw new IllegalArgumentException("Invalid proposed ratio inputs");
        }
        BigInteger numerator = BigInteger.valueOf(count)
                .multiply(BigInteger.valueOf(numeratorFactor));
        BigInteger denominator = BigInteger.valueOf(denominatorFactor);
        BigInteger divisor = numerator.gcd(denominator);
        return new ExactQuantity(numerator.divide(divisor), denominator.divide(divisor));
    }
}
