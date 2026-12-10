package com.fac.pos.fiscal.model;

import static com.fac.pos.fiscal.model.RecipientChecksumObservation.Result.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class RecipientChecksumObservationTest {
    @Test
    void absenceDoesNotInventARecipient() {
        assertEquals(MISSING, RecipientChecksumObservation.observe(null));
        assertEquals(MISSING, RecipientChecksumObservation.observe(""));
    }

    @Test
    void shapeMustBeBoundedAsciiDigitsWithoutImplicitNormalization() {
        for (String input : new String[]{" ", "123", "0".repeat(12),
                "0".repeat(10000), "0".repeat(9) + "a",
                "0".repeat(9) + "\uFF11", " " + "0".repeat(9),
                "0".repeat(9) + "\n", "+" + "0".repeat(9),
                "0".repeat(11)}) {
            assertEquals(INVALID_FORMAT, RecipientChecksumObservation.observe(input));
        }
    }

    @Test
    void legacyPlaceholderIsNotChecksumEvidence() {
        assertEquals(LEGACY_PLACEHOLDER_UNVERIFIED,
            RecipientChecksumObservation.observe("1".repeat(11)));
    }

    @Test
    void vknPreservesLeadingZeroAndBothResidueBranches() {
        // Synthetic prefixes only; independently computed arithmetic,
        // not data obtained from a real taxpayer or lookup service.
        // Zero prefix: adjusted residues [9,5,5,6,7,1,6,8,2], sum 49.
        assertVknCheckDigit("0".repeat(9), 1);
        // Every adjusted digit equals zero; check digit is zero.
        assertVknCheckDigit("123456789", 0);
    }

    private static void assertVknCheckDigit(String prefix, int expected) {
        for (int digit = 0; digit < 10; digit++) {
            assertEquals(digit == expected ? VKN_CHECKSUM_MATCH_UNVERIFIED : CHECKSUM_MISMATCH,
                RecipientChecksumObservation.observe(prefix + digit));
        }
    }

    @Test
    void tcknRequiresBothCheckDigitsAndEvenFinalDigit() {
        // Synthetic arithmetic fixture: odd sum 1, even sum 0,
        // tenth 7, total 8; no identity or ownership assertion.
        String prefix = "1" + "0".repeat(8);
        for (int tenth = 0; tenth < 10; tenth++) {
            for (int last = 0; last < 10; last++) {
                assertEquals(tenth == 7 && last == 8
                        ? TCKN_CHECKSUM_MATCH_UNVERIFIED : CHECKSUM_MISMATCH,
                    RecipientChecksumObservation.observe(prefix + tenth + last));
            }
        }
        assertEquals(INVALID_FORMAT,
            RecipientChecksumObservation.observe("0".repeat(11)));
    }

    @Test
    void signedLegacyRemainderIsNotSilentlyReplacedByPositiveModulo() {
        // Odd sum 1, even sum 9 -> signed remainder -2.
        // A hypothetical floorMod rule would give 8 and final 8;
        // this source observation cannot treat it as a verified match.
        String prefix = "19" + "0".repeat(7);
        assertEquals(CHECKSUM_MISMATCH,
            RecipientChecksumObservation.observe(prefix + "88"));
    }
}
