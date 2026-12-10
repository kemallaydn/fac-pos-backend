package com.fac.pos.fiscal.model;

/**
 * LEG-105 source-only observation of the frozen legacy arithmetic.
 * A checksum match does NOT verify identity, ownership, issuer, invoice
 * eligibility or legal/fiscal policy. No identifier leaves this function.
 * Not a Spring bean, provider adapter, customer lookup or invoice gate.
 */
public final class RecipientChecksumObservation {
    public enum Result {
        MISSING,
        INVALID_FORMAT,
        LEGACY_PLACEHOLDER_UNVERIFIED,
        CHECKSUM_MISMATCH,
        VKN_CHECKSUM_MATCH_UNVERIFIED,
        TCKN_CHECKSUM_MATCH_UNVERIFIED
    }

    private RecipientChecksumObservation() {}

    /**
     * Strict, bounded ASCII shape. Deliberately no trimming, coercion,
     * padding, placeholder substitution, persistence or raw-value errors.
     */
    public static Result observe(String input) {
        if (input == null || input.isEmpty()) return Result.MISSING;
        int length = input.length();
        if (length != 10 && length != 11) return Result.INVALID_FORMAT;
        for (int i = 0; i < length; i++) {
            char c = input.charAt(i);
            if (c < '0' || c > '9') return Result.INVALID_FORMAT;
        }
        if (length == 10) {
            return matchesVkn(input) ? Result.VKN_CHECKSUM_MATCH_UNVERIFIED
                : Result.CHECKSUM_MISMATCH;
        }
        // Legacy special case was accepted without checksum verification.
        // Preserve the distinction, not that acceptance.
        if ("11111111111".equals(input)) return Result.LEGACY_PLACEHOLDER_UNVERIFIED;
        if (digit(input, 0) == 0) return Result.INVALID_FORMAT;
        return matchesTckn(input) ? Result.TCKN_CHECKSUM_MATCH_UNVERIFIED
            : Result.CHECKSUM_MISMATCH;
    }

    private static int digit(String input, int index) {
        return input.charAt(index) - '0';
    }

    private static boolean matchesVkn(String input) {
        int sum = 0;
        for (int i = 0; i < 9; i++) {
            int exponent = 9 - i;
            int adjusted = (digit(input, i) + exponent) % 10;
            int residue = (adjusted * (1 << exponent)) % 9;
            sum += adjusted != 0 && residue == 0 ? 9 : residue;
        }
        return (10 - sum % 10) % 10 == digit(input, 9);
    }

    private static boolean matchesTckn(String input) {
        int last = digit(input, 10);
        if (last % 2 != 0) return false;
        int odd = 0;
        int even = 0;
        for (int i = 0; i < 9; i++) {
            if (i % 2 == 0) odd += digit(input, i);
            else even += digit(input, i);
        }
        int tenth = digit(input, 9);
        // Match the frozen JavaScript signed remainder, not a guessed
        // official modulo rule. Negative remainder is deliberately denied
        // until an independently approved fiscal contract exists.
        return (odd * 7 - even) % 10 == tenth
            && (odd + even + tenth) % 10 == last;
    }
}
