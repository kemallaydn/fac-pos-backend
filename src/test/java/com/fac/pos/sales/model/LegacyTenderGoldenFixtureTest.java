package com.fac.pos.sales.model;

import static com.fac.pos.sales.model.SplitTender.Method.CARD;
import static com.fac.pos.sales.model.SplitTender.Method.CASH;
import static com.fac.pos.sales.model.SplitTender.Outcome.CONFIRMED;
import static com.fac.pos.sales.model.SplitTender.Outcome.DECLINED;
import static org.junit.jupiter.api.Assertions.*;

import com.fac.pos.pricing.model.QuoteAmountCalculator.CurrencyUnit;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/**
 * LEG-145 sanitized, test-only characterization of frozen legacy Payment/utils.js.
 * The CSV codes are NOT an approved payment/provider routing contract.
 * No code in src/main reads or interprets these fixtures.
 */
class LegacyTenderGoldenFixtureTest {
    private static final CurrencyUnit TRY = new CurrencyUnit("TRY", 2);
    private static final CurrencyUnit USD = new CurrencyUnit("USD", 2);
    private static final CurrencyUnit TRY_WHOLE = new CurrencyUnit("TRY", 0);

    private record LegacyMethod(int code, String reducerKey, boolean changeEligible,
            String proposedSourceFixtureOnly) {}

    private static Map<Integer, LegacyMethod> readLegacyMethods() {
        var url = LegacyTenderGoldenFixtureTest.class.getResourceAsStream(
            "/legacy/leg-145-payment-types.csv");
        assertNotNull(url, "Expected checked-in, sanitized LEG-145 CSV source fixture");
        try (var reader = new BufferedReader(
                new InputStreamReader(url, StandardCharsets.UTF_8))) {
            var rows = reader.lines().toList();
            assertEquals("legacy_code,legacy_reducer_key,legacy_change_eligible,"
                + "proposed_source_fixture_only", rows.getFirst());
            return rows.stream().skip(1).map(line -> {
                var cells = line.split(",", -1);
                assertEquals(4, cells.length, "Unexpected legacy fixture columns");
                assertTrue(cells[2].equals("true") || cells[2].equals("false"));
                return new LegacyMethod(Integer.parseInt(cells[0]), cells[1],
                    Boolean.parseBoolean(cells[2]), cells[3]);
            }).collect(Collectors.toUnmodifiableMap(LegacyMethod::code, row -> row));
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    @Test
    void allTenObservedUiTypesAreDocumentedButOnlyCashAndCardHavePureProposedModels() {
        var fixtures = readLegacyMethods();
        assertEquals(Set.of(0, 1, 2, 3, 5, 7, 8, 9, 10, 13), fixtures.keySet());
        assertEquals("spentCreditCard", fixtures.get(0).reducerKey());
        assertEquals("spentCash", fixtures.get(1).reducerKey());
        assertEquals("spentOther", fixtures.get(2).reducerKey());
        assertEquals("spentHopiPay", fixtures.get(13).reducerKey());
        assertEquals("CARD", fixtures.get(0).proposedSourceFixtureOnly());
        assertEquals("CASH", fixtures.get(1).proposedSourceFixtureOnly());
        assertTrue(fixtures.get(1).changeEligible());
        assertTrue(fixtures.get(2).changeEligible());
        for (var row : fixtures.values()) {
            if (row.code() != 0 && row.code() != 1) {
                assertEquals("UNSUPPORTED", row.proposedSourceFixtureOnly(),
                    "Provider/customer-credit/voucher types require approved contracts");
            }
            if (row.code() != 1 && row.code() != 2) {
                assertFalse(row.changeEligible());
            }
        }
        // Test-only source fixture records never activate another runtime
        // method. Adding one requires separate provider/security acceptance.
        assertEquals(Set.of("CASH", "CARD"),
            Arrays.stream(SplitTender.Method.values())
                .map(Enum::name).collect(Collectors.toUnmodifiableSet()));
        for (int supported : new int[] {0, 1}) {
            var method = SplitTender.Method.valueOf(
                fixtures.get(supported).proposedSourceFixtureOnly());
            var id = UUID.randomUUID();
            var state = SplitTender.open(TRY, 1).start(id, method, TRY, 1);
            assertTrue(state.verify(id, CONFIRMED, TRY, 1, UUID.randomUUID()).fullyFunded());
        }
    }

    private record ExactSplit(String name, long due, long first, long second) {}

    @Test
    void exactMinorUnitGoldenCasesAreIndependentOfLegacyFloatingPointParsing() {
        var fixtures = new ExactSplit[] {
            new ExactSplit("minimum single minor unit", 1, 1, 0),
            new ExactSplit("0.10 + 0.20 becomes precisely 0.30 TRY", 30, 10, 20),
            new ExactSplit("mixed exact split 30.00 and 70.00", 10_000, 3_000, 7_000),
            new ExactSplit("one unit from maximum long total", Long.MAX_VALUE,
                Long.MAX_VALUE - 1, 1),
        };
        for (var example : fixtures) {
            var cashId = UUID.randomUUID();
            var state = SplitTender.open(TRY, example.due())
                .start(cashId, CASH, TRY, example.first())
                .verify(cashId, CONFIRMED, TRY, example.first(), UUID.randomUUID());
            assertEquals(example.due() - example.first(), state.remainingMinor(), example.name());
            if (example.second() > 0) {
                var cardId = UUID.randomUUID();
                state = state.start(cardId, CARD, TRY, example.second())
                    .verify(cardId, CONFIRMED, TRY, example.second(), UUID.randomUUID());
            }
            assertEquals(example.due(), state.confirmedMinor(), example.name());
            assertEquals(0, state.remainingMinor(), example.name());
            assertTrue(state.fullyFunded(), example.name());
        }
    }

    @Test
    void cashChangeAndOtherLegacyTenderAreNotSilentlyAuthorizedByTheNewModel() {
        // Legacy cash/other UI could calculate type-4 change on overpayment.
        // Proposed SplitTender explicitly has NO cash-change or OTHER adapter.
        assertThrows(IllegalArgumentException.class, () -> SplitTender.open(TRY, 0));
        assertThrows(IllegalArgumentException.class, () -> SplitTender.open(TRY, -1));
        var due = SplitTender.open(TRY, 10_000);
        for (var method : new SplitTender.Method[] {CASH, CARD}) {
            assertThrows(IllegalStateException.class,
                () -> due.start(UUID.randomUUID(), method, TRY, 10_001));
            assertThrows(IllegalStateException.class,
                () -> due.start(UUID.randomUUID(), method, TRY, Long.MAX_VALUE));
            assertThrows(IllegalStateException.class,
                () -> due.start(UUID.randomUUID(), method, TRY, 0));
            assertThrows(IllegalStateException.class,
                () -> due.start(UUID.randomUUID(), method, TRY, -1));
            assertThrows(IllegalStateException.class,
                () -> due.start(UUID.randomUUID(), method, USD, 1));
            assertThrows(IllegalStateException.class,
                () -> due.start(UUID.randomUUID(), method, TRY_WHOLE, 1));
        }
        // A separate source's legacy paymentType=4 is a change record, NOT
        // a provider-approved amount or an additional SplitTender method.
        assertFalse(readLegacyMethods().containsKey(4));
    }

    @Test
    void underpaymentCannotFinishOrImplySuccessfulSale() {
        var attempt = UUID.randomUUID();
        var partial = SplitTender.open(TRY, 100)
            .start(attempt, CASH, TRY, 99)
            .verify(attempt, CONFIRMED, TRY, 99, UUID.randomUUID());
        assertEquals(99, partial.confirmedMinor());
        assertEquals(1, partial.remainingMinor());
        assertFalse(partial.fullyFunded());
        assertThrows(IllegalStateException.class,
            () -> partial.start(UUID.randomUUID(), CARD, TRY, 2));
    }

    @Test
    void ambiguousProviderResultNeverPermitsAnotherChargeOrAutomaticCashFallback() {
        var attempt = UUID.randomUUID();
        var unsettled = SplitTender.open(TRY, 300)
            .start(attempt, CARD, TRY, 300).uncertain(attempt);
        assertTrue(unsettled.reconciliationRequired());
        assertTrue(unsettled.hasOutstanding());
        assertFalse(unsettled.fullyFunded());
        assertThrows(IllegalStateException.class,
            () -> unsettled.start(UUID.randomUUID(), CASH, TRY, 300));
        assertThrows(IllegalStateException.class,
            () -> unsettled.start(attempt, CARD, TRY, 300));
        assertThrows(IllegalStateException.class,
            () -> unsettled.verify(attempt, CONFIRMED, TRY, 299, UUID.randomUUID()));

        // Only independently provided zero-decline evidence can resolve the
        // pure model; it still cannot dispatch a retry by itself.
        var decline = unsettled.verify(attempt, DECLINED, TRY, 0, UUID.randomUUID());
        assertEquals(300, decline.remainingMinor());
        assertFalse(decline.fullyFunded());
        assertFalse(decline.reconciliationRequired());
        assertEquals(1, decline.attempts().size());
    }
}
