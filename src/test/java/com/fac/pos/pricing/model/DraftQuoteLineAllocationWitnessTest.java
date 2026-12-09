package com.fac.pos.pricing.model;

import static com.fac.pos.pricing.model.CanonicalSaleQuote.*;
import static com.fac.pos.pricing.model.DraftQuoteLineAllocationWitness.*;
import static com.fac.pos.pricing.model.DraftQuoteQuantityConservation.*;
import static com.fac.pos.pricing.model.QuoteAmountCalculator.*;
import static org.junit.jupiter.api.Assertions.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DraftQuoteLineAllocationWitnessTest {
    private static final Instant ISSUED = Instant.parse("2026-12-01T10:00:00Z");
    private static final Instant EXPIRES = ISSUED.plusSeconds(120);
    private static final Scope SCOPE = new Scope(
        UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
    private static final DraftRef DRAFT = new DraftRef(UUID.randomUUID(), 3);
    private static final UUID QUOTE_ID = UUID.randomUUID();
    private static final Policy POLICY = new Policy(
        new CurrencyUnit("TRY", 2), TaxTreatment.INCLUDED, TaxRounding.HALF_UP);

    private static PricedLine priced(String barcode, String stock, int count, long price, int tax) {
        return new PricedLine(barcode, stock, price, count, tax, UUID.randomUUID(), EXPIRES);
    }

    private static CanonicalSaleQuote quote(List<PricedLine> lines) {
        return assemble(QUOTE_ID, SCOPE, DRAFT, ISSUED, EXPIRES, POLICY, lines);
    }

    private static Witness witness(CanonicalSaleQuote quote, Slice... slices) {
        return new Witness(quote.quoteId(), quote.sha256(),
            quote.draft().draftId(), quote.draft().version(), List.of(slices));
    }

    private static List<DraftLine> draft() {
        return List.of(new DraftLine("000123", "SKU-A", 5),
            new DraftLine("000999", "SKU-B", 2));
    }

    private static CanonicalSaleQuote splitQuote() {
        return quote(List.of(
            priced("000123", "SKU-A", 2, 1500, 2000),
            priced("000999", "SKU-B", 2, 400, 0),
            priced("000123", "SKU-A", 3, 1100, 800)));
    }

    private static Witness validWitness(CanonicalSaleQuote quote) {
        // Intentionally not sorted by quote ordinal; ordinal is explicit.
        return witness(quote, new Slice(0, 2, 3),
            new Slice(1, 1, 2), new Slice(0, 0, 2));
    }

    @Test
    void permitsExactOneToManyCandidateWithoutMergingOrReorderingPricedRows() {
        var quote = splitQuote();
        var original = new ArrayList<>(quote.lines());
        var digest = quote.sha256();
        var mapping = validWitness(quote);
        assertDoesNotThrow(() -> requireExact(draft(), quote, mapping));
        assertEquals(original, quote.lines());
        assertEquals(digest, quote.sha256());
        assertNotEquals(quote.lineReference(0), quote.lineReference(2));
        assertNotEquals(quote.lines().get(0).unitMinor(), quote.lines().get(2).unitMinor());
        assertNotEquals(quote.lines().get(0).taxBasisPoints(),
            quote.lines().get(2).taxBasisPoints());
        assertNotEquals(quote.lines().get(0).priceEvidenceId(),
            quote.lines().get(2).priceEvidenceId());
        assertEquals(3, mapping.slices().size());
        assertThrows(UnsupportedOperationException.class, () -> mapping.slices().clear());
    }

    @Test
    void rejectsMissingRepeatedOrOutOfRangeQuoteOrdinals() {
        var quote = splitQuote();
        assertThrows(IllegalArgumentException.class, () -> requireExact(draft(), quote,
            witness(quote, new Slice(0, 0, 2), new Slice(1, 1, 2))));
        assertThrows(IllegalArgumentException.class, () -> requireExact(draft(), quote,
            witness(quote, new Slice(0, 0, 2),
                new Slice(1, 1, 2), new Slice(0, 0, 3))));
        assertThrows(IllegalArgumentException.class, () -> requireExact(draft(), quote,
            witness(quote, new Slice(0, 0, 2),
                new Slice(1, 1, 2), new Slice(0, 3, 3))));
        assertThrows(IllegalArgumentException.class, () -> requireExact(draft(), quote,
            witness(quote, new Slice(0, 0, 2),
                new Slice(1, 1, 2), new Slice(9, 2, 3))));
    }

    @Test
    void refusesWrongSourceIdentityEvenWithEqualAggregateQuantities() {
        var input = List.of(new DraftLine("001", "SKU-A", 1),
            new DraftLine("001", "SKU-B", 1));
        var q = quote(List.of(
            priced("001", "SKU-A", 1, 120, 0),
            priced("001", "SKU-B", 1, 200, 0)));
        assertDoesNotThrow(() -> requireExact(input, q,
            witness(q, new Slice(0, 0, 1), new Slice(1, 1, 1))));
        assertThrows(IllegalArgumentException.class, () -> requireExact(input, q,
            witness(q, new Slice(1, 0, 1), new Slice(0, 1, 1))));
        assertThrows(IllegalArgumentException.class, () -> requireExact(input, q,
            witness(q, new Slice(0, 0, 1), new Slice(0, 1, 1))));
    }

    @Test
    void rejectsWrongCountTamperingAndUnsafeProposedAmountsOfQuantity() {
        var q = splitQuote();
        assertThrows(IllegalArgumentException.class, () -> requireExact(draft(), q,
            witness(q, new Slice(0, 0, 1),
                new Slice(1, 1, 2), new Slice(0, 2, 3))));
        assertThrows(IllegalArgumentException.class, () -> requireExact(draft(), q,
            witness(q, new Slice(0, 0, 2),
                new Slice(1, 1, 2), new Slice(0, 2, 4))));
        assertThrows(IllegalArgumentException.class, () -> requireExact(draft(),
            quote(List.of(priced("000123", "SKU-A", 5, 100, 0))),
            witness(quote(List.of(priced("000123", "SKU-A", 5, 100, 0))),
                new Slice(0, 0, 5))));
        assertThrows(IllegalArgumentException.class, () -> new Slice(-1, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> new Slice(0, -1, 1));
        assertThrows(IllegalArgumentException.class, () -> new Slice(0, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new Slice(0, 0, 100_001));
    }

    @Test
    void witnessCannotCrossQuoteDigestScopeOrDraftRevision() {
        var q = splitQuote();
        var mapping = validWitness(q);
        var newPriceEvidence = new ArrayList<>(q.lines());
        newPriceEvidence.set(0, priced("000123", "SKU-A", 2, 1500, 2000));
        assertThrows(IllegalArgumentException.class, () ->
            requireExact(draft(), quote(newPriceEvidence), mapping));

        var otherScope = new Scope(UUID.randomUUID(),
            SCOPE.storeId(), SCOPE.terminalId(), SCOPE.actorId());
        var crossedTenant = assemble(QUOTE_ID, otherScope, DRAFT, ISSUED, EXPIRES, POLICY, q.lines());
        assertThrows(IllegalArgumentException.class, () -> requireExact(draft(), crossedTenant, mapping));
        var nextDraft = assemble(QUOTE_ID, SCOPE,
            new DraftRef(DRAFT.draftId(), 4), ISSUED, EXPIRES, POLICY, q.lines());
        assertThrows(IllegalArgumentException.class, () -> requireExact(draft(), nextDraft, mapping));
        var otherQuote = assemble(UUID.randomUUID(), SCOPE, DRAFT, ISSUED, EXPIRES, POLICY, q.lines());
        assertThrows(IllegalArgumentException.class, () -> requireExact(draft(), otherQuote, mapping));
        assertThrows(IllegalArgumentException.class, () -> requireExact(draft(), q,
            new Witness(q.quoteId(), "0".repeat(64), q.draft().draftId(),
                q.draft().version(), mapping.slices())));
    }

    @Test
    void rejectsMissingForeignDuplicateOrNullDraftIdentity() {
        var q = splitQuote();
        var mapping = validWitness(q);
        assertThrows(NullPointerException.class, () -> requireExact(null, q, mapping));
        assertThrows(NullPointerException.class, () -> requireExact(draft(), null, mapping));
        assertThrows(NullPointerException.class, () -> requireExact(draft(), q, null));
        assertThrows(IllegalArgumentException.class, () -> requireExact(
            List.of(new DraftLine("000123", "SKU-A", 5)), q, mapping));
        assertThrows(IllegalArgumentException.class, () -> requireExact(
            List.of(new DraftLine("000123", "SKU-A", 5),
                new DraftLine("000123", "SKU-A", 2)), q, mapping));
        assertThrows(IllegalArgumentException.class, () -> requireExact(
            List.of(new DraftLine("000123", "SKU-A", 5),
                new DraftLine("000999", "SKU-Z", 2)), q, mapping));
    }

    @Test
    void rejectsMalformedOrMutableWitnessInput() {
        var q = splitQuote();
        var mapping = validWitness(q);
        assertThrows(IllegalArgumentException.class, () -> new Witness(
            q.quoteId(), "not-a-digest", DRAFT.draftId(), 3, mapping.slices()));
        assertThrows(IllegalArgumentException.class, () -> new Witness(
            q.quoteId(), q.sha256(), DRAFT.draftId(), 0, mapping.slices()));
        assertThrows(IllegalArgumentException.class, () -> new Witness(
            q.quoteId(), q.sha256(), DRAFT.draftId(), 3, List.of()));
        assertThrows(NullPointerException.class, () -> new Witness(
            q.quoteId(), q.sha256(), DRAFT.draftId(), 3,
            Arrays.asList(new Slice(0, 0, 2), null)));
        var source = new ArrayList<>(mapping.slices());
        var copied = new Witness(q.quoteId(), q.sha256(), DRAFT.draftId(), 3, source);
        source.clear();
        assertEquals(3, copied.slices().size());
    }
}
