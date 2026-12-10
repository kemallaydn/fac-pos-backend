package com.fac.pos.pricing.model;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.List;
import java.util.Objects;

/**
 * PROPOSED pure calculation model, not an authority for price, tax, currency,
 * stock or payment. No Spring bean, PMS mapper, HTTP or persistence.
 * Whole-unit quantities; explicit policy required. Basket VAT observation is separate from line totals.
 */
public final class QuoteAmountCalculator {
    private QuoteAmountCalculator() {}

    public enum TaxTreatment { INCLUDED, EXCLUDED }
    public enum TaxRounding { HALF_UP, HALF_EVEN, DOWN }

    public record CurrencyUnit(String code, int minorDigits) {
        public CurrencyUnit {
            if (code == null || !code.matches("[A-Z]{3}") || minorDigits < 0 || minorDigits > 3) {
                throw new IllegalArgumentException("Invalid proposed currency unit");
            }
        }
    }

    public record Policy(CurrencyUnit currency, TaxTreatment treatment, TaxRounding rounding) {
        public Policy {
            Objects.requireNonNull(currency);
            Objects.requireNonNull(treatment);
            Objects.requireNonNull(rounding);
        }
    }

    /** Unit price already expressed in explicitly supplied minor units. */
    public record Line(CurrencyUnit currency, long unitMinor, int quantity, int taxBasisPoints) {
        public Line {
            Objects.requireNonNull(currency);
            if (unitMinor < 0 || quantity < 1 || quantity > 100_000 ||
                    taxBasisPoints < 0 || taxBasisPoints > 10_000) {
                throw new IllegalArgumentException("Invalid proposed line");
            }
        }
    }

    public record Amounts(long netMinor, long taxMinor, long grossMinor) {}
    public record Quote(CurrencyUnit currency, List<Amounts> lines, Amounts total) {
        public Quote { lines = List.copyOf(lines); }
    }

    private static final BigInteger BASIS = BigInteger.valueOf(10_000);

    public static Quote calculate(Policy policy, List<Line> input) {
        Objects.requireNonNull(policy);
        Objects.requireNonNull(input);
        if (input.isEmpty() || input.size() > 500) {
            throw new IllegalArgumentException("Invalid proposed line count");
        }
        var lines = List.copyOf(input);
        var calculated = lines.stream().map(line -> calculateLine(policy, line)).toList();
        long net = 0, tax = 0, gross = 0;
        for (var line : calculated) {
            net = Math.addExact(net, line.netMinor());
            tax = Math.addExact(tax, line.taxMinor());
            gross = Math.addExact(gross, line.grossMinor());
        }
        if (Math.addExact(net, tax) != gross) throw new IllegalStateException("Inconsistent quote");
        return new Quote(policy.currency(), calculated, new Amounts(net, tax, gross));
    }

    /**
     * Proposed exact counterpart of legacy Logging.js grossVatTotal:
     * sum included VAT fractions before rounding once. Input unitMinor is
     * already the discounted tax-inclusive unit amount. No discount allocation
     * or fiscal authority is inferred. Existing line quote remains unchanged.
     */
    public static long includedBasketVat(Policy policy, List<Line> input) {
        Objects.requireNonNull(policy);
        Objects.requireNonNull(input);
        if (policy.treatment() != TaxTreatment.INCLUDED || input.isEmpty() || input.size() > 500) {
            throw new IllegalArgumentException("Invalid included basket VAT input");
        }
        BigInteger numerator = BigInteger.ZERO;
        BigInteger denominator = BigInteger.ONE;
        long gross = 0;
        for (Line line : List.copyOf(input)) {
            if (!policy.currency().equals(line.currency())) {
                throw new IllegalArgumentException("Mixed currency or minor-unit scale");
            }
            long base = Math.multiplyExact(line.unitMinor(), (long) line.quantity());
            gross = Math.addExact(gross, base);
            BigInteger rate = BigInteger.valueOf(line.taxBasisPoints());
            BigInteger divisor = BASIS.add(rate);
            numerator = numerator.multiply(divisor)
                .add(BigInteger.valueOf(base).multiply(rate).multiply(denominator));
            denominator = denominator.multiply(divisor);
            BigInteger gcd = numerator.gcd(denominator);
            numerator = numerator.divide(gcd);
            denominator = denominator.divide(gcd);
        }
        RoundingMode rounding = switch (policy.rounding()) {
            case HALF_UP -> RoundingMode.HALF_UP;
            case HALF_EVEN -> RoundingMode.HALF_EVEN;
            case DOWN -> RoundingMode.DOWN;
        };
        long tax = new BigDecimal(numerator).divide(new BigDecimal(denominator), 0, rounding)
            .longValueExact();
        if (tax < 0 || tax > gross) throw new IllegalStateException("Invalid basket VAT");
        return tax;
    }

    private static Amounts calculateLine(Policy policy, Line line) {
        if (!policy.currency().equals(line.currency())) {
            throw new IllegalArgumentException("Mixed currency or minor-unit scale");
        }
        long base = Math.multiplyExact(line.unitMinor(), (long) line.quantity());
        BigInteger rate = BigInteger.valueOf(line.taxBasisPoints());
        BigInteger numerator = BigInteger.valueOf(base).multiply(rate);
        BigInteger denominator = policy.treatment() == TaxTreatment.INCLUDED
            ? BASIS.add(rate) : BASIS;
        RoundingMode rounding = switch (policy.rounding()) {
            case HALF_UP -> RoundingMode.HALF_UP;
            case HALF_EVEN -> RoundingMode.HALF_EVEN;
            case DOWN -> RoundingMode.DOWN;
        };
        long tax = new BigDecimal(numerator).divide(new BigDecimal(denominator), 0, rounding)
            .longValueExact();
        return policy.treatment() == TaxTreatment.INCLUDED
            ? new Amounts(Math.subtractExact(base, tax), tax, base)
            : new Amounts(base, tax, Math.addExact(base, tax));
    }
}
