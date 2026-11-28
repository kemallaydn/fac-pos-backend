package com.fac.pos.pricing.model;

import static org.junit.jupiter.api.Assertions.*;
import static com.fac.pos.pricing.model.CanonicalSaleQuote.*;
import static com.fac.pos.pricing.model.QuoteAmountCalculator.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CanonicalSaleQuoteTest {
    private final UUID quoteId = UUID.randomUUID();
    private final Scope scope = new Scope(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
    private final DraftRef draft = new DraftRef(UUID.randomUUID(), 2);
    private final Instant now = Instant.parse("2026-11-24T10:00:00Z");
    private final Instant expiry = now.plusSeconds(120);
    private final Policy policy = new Policy(new CurrencyUnit("TRY", 2), TaxTreatment.INCLUDED, TaxRounding.HALF_UP);
    private final PricedLine first = new PricedLine("001234", "STOCK-A", 12000, 2, 2000, UUID.randomUUID(), expiry);
    private final PricedLine second = new PricedLine("005678", "STOCK-B", 500, 1, 0, UUID.randomUUID(), expiry);

    private CanonicalSaleQuote quote(List<PricedLine> lines) {
        return assemble(quoteId, scope, draft, now, expiry, policy, lines);
    }

    @Test
    void immutableOrderedDocumentComputesItsOwnAmountsAndDigest() {
        var source = new ArrayList<>(List.of(first, second));
        var one = quote(source);
        source.clear();
        assertEquals(2, one.lines().size());
        assertThrows(UnsupportedOperationException.class, () -> one.lines().clear());
        assertThrows(UnsupportedOperationException.class, () -> one.calculated().lines().clear());
        assertEquals(new Amounts(20500, 4000, 24500), one.calculated().total());
        assertTrue(one.sha256().matches("[0-9a-f]{64}"));
        assertEquals(one.sha256(), quote(List.of(first, second)).sha256());
        assertNotEquals(one.sha256(), quote(List.of(second, first)).sha256());
    }


    @Test
    void rejectsSameBarcodeAcrossRepeatedOrConflictingQuoteLines() {
        assertThrows(IllegalArgumentException.class, () -> quote(List.of(first, first)));
        var conflicting = new PricedLine(first.barcode(), "STOCK-OTHER", 777,
            3, 800, UUID.randomUUID(), expiry);
        assertThrows(IllegalArgumentException.class,
            () -> quote(List.of(first, conflicting)));
        assertThrows(IllegalArgumentException.class,
            () -> quote(List.of(conflicting, first)));

        // Do not infer that a shared stock code proves the same sellable barcode.
        var differentBarcode = new PricedLine("OTHER-001", first.stockCode(),
            12000, 1, 2000, UUID.randomUUID(), expiry);
        assertEquals(2, quote(List.of(first, differentBarcode)).lines().size());
        // Preserve source-observed exact barcode identity without case folding.
        var differentCase = new PricedLine("abc", "STOCK-C", 500, 1,
            0, UUID.randomUUID(), expiry);
        var upper = new PricedLine("ABC", "STOCK-C", 500, 1,
            0, UUID.randomUUID(), expiry);
        assertEquals(2, quote(List.of(differentCase, upper)).lines().size());
    }

    @Test
    void contextIsExactAndValidityIsHalfOpen() {
        var q = quote(List.of(first));
        assertTrue(q.matchesCurrentContext(scope, draft, now));
        assertTrue(q.matchesCurrentContext(scope, draft, expiry.minusNanos(1)));
        assertFalse(q.matchesCurrentContext(scope, draft, expiry));
        assertFalse(q.matchesCurrentContext(scope, draft, now.minusNanos(1)));
        assertFalse(q.matchesCurrentContext(scope, new DraftRef(draft.draftId(), 3), now));
        assertFalse(q.matchesCurrentContext(new Scope(scope.merchantId(), scope.storeId(),
            UUID.randomUUID(), scope.actorId()), draft, now));
        assertFalse(q.matchesCurrentContext(new Scope(scope.merchantId(), scope.storeId(),
            scope.terminalId(), UUID.randomUUID()), draft, now));
    }

    @Test
    void digestBindsEvidenceScopePolicyAndTimeEvenWhenTotalsDoNotChange() {
        var q = quote(List.of(first));
        var otherEvidence = new PricedLine(first.barcode(), first.stockCode(), first.unitMinor(),
            first.quantity(), first.taxBasisPoints(), UUID.randomUUID(), expiry);
        assertNotEquals(q.sha256(), quote(List.of(otherEvidence)).sha256());
        assertNotEquals(q.sha256(), assemble(UUID.randomUUID(), scope, draft, now, expiry,
            policy, List.of(first)).sha256());
        assertNotEquals(q.sha256(), assemble(quoteId, scope, new DraftRef(draft.draftId(), 3),
            now, expiry, policy, List.of(first)).sha256());
        assertNotEquals(q.sha256(), assemble(quoteId, scope, draft, now, expiry.minusNanos(1),
            policy, List.of(first)).sha256());
        assertNotEquals(q.sha256(), assemble(quoteId, scope, draft, now, expiry,
            new Policy(policy.currency(), policy.treatment(), TaxRounding.HALF_EVEN), List.of(first)).sha256());
        assertNotEquals(q.sha256(), assemble(quoteId,
            new Scope(UUID.randomUUID(), scope.storeId(), scope.terminalId(), scope.actorId()),
            draft, now, expiry, policy, List.of(first)).sha256());
    }

    @Test
    void rejectsMissingEvidenceExpiredPriceInvalidIntervalOrUnsafeAmounts() {
        assertThrows(NullPointerException.class, () -> new PricedLine("001", "A", 1, 1, 0, null, expiry));
        assertThrows(IllegalArgumentException.class, () -> assemble(quoteId, scope, draft, now, now,
            policy, List.of(first)));
        assertThrows(IllegalArgumentException.class, () -> assemble(quoteId, scope, draft, now,
            expiry.plusNanos(1), policy, List.of(first)));
        assertThrows(IllegalArgumentException.class, () -> quote(List.of()));
        assertThrows(IllegalArgumentException.class, () -> quote(List.of(new PricedLine(
            "001", "A", -1, 1, 0, UUID.randomUUID(), expiry))));
        assertThrows(ArithmeticException.class, () -> quote(List.of(new PricedLine(
            "001", "A", Long.MAX_VALUE, 2, 0, UUID.randomUUID(), expiry))));
    }
}
