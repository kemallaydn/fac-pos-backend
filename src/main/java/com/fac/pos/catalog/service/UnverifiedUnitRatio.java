package com.fac.pos.catalog.service;

import java.math.BigInteger;

/**
 * Exact proposed conversion ratio, never an approved measurement or stock factor.
 * The upper bound keeps persisted numerator/denominator in PostgreSQL BIGINT.
 */
public record UnverifiedUnitRatio(long numerator, long denominator) {
    public static final long MAX_PART = 1_000_000_000_000L;

    public UnverifiedUnitRatio {
        if (numerator <= 0 || denominator <= 0
                || numerator > MAX_PART || denominator > MAX_PART) {
            throw new IllegalArgumentException("Invalid unit conversion candidate");
        }
        if (BigInteger.valueOf(numerator).gcd(BigInteger.valueOf(denominator))
                .longValueExact() != 1L) {
            throw new IllegalArgumentException("Unit conversion must be reduced");
        }
    }

    public UnverifiedUnitRatio inverted() {
        return new UnverifiedUnitRatio(denominator, numerator);
    }

    /** Exact comparison avoids long multiplication overflow and any floating point. */
    public boolean equivalent(UnverifiedUnitRatio other) {
        return BigInteger.valueOf(numerator)
            .multiply(BigInteger.valueOf(other.denominator))
            .equals(BigInteger.valueOf(other.numerator)
                .multiply(BigInteger.valueOf(denominator)));
    }

    /** Only an exact integer outcome can be represented; no implicit rounding. */
    public BigInteger exactApply(BigInteger proposedAmount) {
        if (proposedAmount == null || proposedAmount.signum() < 0) {
            throw new IllegalArgumentException("Invalid proposed amount");
        }
        BigInteger product = proposedAmount.multiply(BigInteger.valueOf(numerator));
        BigInteger[] result = product.divideAndRemainder(BigInteger.valueOf(denominator));
        if (result[1].signum() != 0) {
            throw new ArithmeticException("Conversion is not integral; no rounding permitted");
        }
        return result[0];
    }
}
