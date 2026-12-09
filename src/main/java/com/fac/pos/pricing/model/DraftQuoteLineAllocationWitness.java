package com.fac.pos.pricing.model;

import com.fac.pos.pricing.model.DraftQuoteQuantityConservation.DraftLine;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * PROPOSED, dormant proof of a draft-row to quote-line-ordinal allocation.
 * The candidate witness is bound to the immutable quote document digest, but
 * a digest is NOT an issuer signature and this class is NOT price, tax, stock,
 * split-policy, reservation, refund, fiscal or checkout authorization.
 *
 * This pure model MUST NOT replace SaleQuoteArchive.store's fail-closed
 * positional comparison without independent issuer/business approval.
 */
public final class DraftQuoteLineAllocationWitness {
    private static final int MAX_LINES = 500;
    private static final int MAX_QUANTITY = 100_000;

    private DraftQuoteLineAllocationWitness() {}

    /**
     * A single priced row is attributed to exactly one existing unpriced draft
     * row by zero-based index, with its precise positive integer quantity.
     * Quote rows remain distinct even if barcode, stockCode and amounts match.
     */
    public record Slice(int draftRow, int quoteLineOrdinal, int quantity) {
        public Slice {
            if (draftRow < 0 || quoteLineOrdinal < 0
                    || quantity < 1 || quantity > MAX_QUANTITY) {
                throw new IllegalArgumentException("Invalid proposed allocation slice");
            }
        }
    }

    /**
     * Identifies the *specific* proposed quote document and immutable draft
     * version, so a witness for A cannot be reused for revised B or A->B->A
     * documents without reproducing the exact original digest and references.
     * No cryptographic authenticity or admission is implied.
     */
    public record Witness(UUID quoteId, String documentSha256,
            UUID draftId, int draftVersion, List<Slice> slices) {
        public Witness {
            Objects.requireNonNull(quoteId, "Quote ID required");
            Objects.requireNonNull(draftId, "Draft ID required");
            if (documentSha256 == null || !documentSha256.matches("[0-9a-f]{64}")
                    || draftVersion < 1) {
                throw new IllegalArgumentException("Invalid proposed witness reference");
            }
            slices = List.copyOf(slices);
            if (slices.isEmpty() || slices.size() > MAX_LINES) {
                throw new IllegalArgumentException("Invalid proposed allocation count");
            }
        }
    }

    /**
     * Pure structural validation only: original quote instances and order
     * are never aggregated, reordered, repriced or changed by this method.
     * The caller must separately authenticate the quote issuer, source draft,
     * merchant/store/terminal/actor, approved units/tax/stock and authorization.
     */
    public static void requireExact(
            List<DraftLine> draft, CanonicalSaleQuote quote, Witness witness) {
        Objects.requireNonNull(quote, "Proposed quote required");
        Objects.requireNonNull(witness, "Proposed witness required");
        if (!witness.quoteId().equals(quote.quoteId())
                || !witness.documentSha256().equals(quote.sha256())
                || !witness.draftId().equals(quote.draft().draftId())
                || witness.draftVersion() != quote.draft().version()) {
            throw new IllegalArgumentException("Proposed allocation document mismatch");
        }

        // Independently require full identity/quantity conservation, including
        // rejecting repeated draft identities and extra priced identities.
        DraftQuoteQuantityConservation.requireConserved(draft, quote.lines());
        if (witness.slices().size() != quote.lines().size()) {
            throw new IllegalArgumentException("Missing or extra quote allocation");
        }

        boolean[] seenQuoteOrdinals = new boolean[quote.lines().size()];
        long[] allocatedPerDraftRow = new long[draft.size()];
        for (var slice : witness.slices()) {
            if (slice.draftRow() >= draft.size()
                    || slice.quoteLineOrdinal() >= quote.lines().size()
                    || seenQuoteOrdinals[slice.quoteLineOrdinal()]) {
                throw new IllegalArgumentException("Invalid or repeated quote allocation index");
            }
            var source = draft.get(slice.draftRow());
            var priced = quote.lines().get(slice.quoteLineOrdinal());
            if (!source.barcode().equals(priced.barcode())
                    || !source.stockCode().equals(priced.stockCode())
                    || slice.quantity() != priced.quantity()) {
                throw new IllegalArgumentException("Quote allocation identity or quantity mismatch");
            }
            allocatedPerDraftRow[slice.draftRow()] = Math.addExact(
                allocatedPerDraftRow[slice.draftRow()], slice.quantity());
            if (allocatedPerDraftRow[slice.draftRow()] > source.quantity()) {
                throw new IllegalArgumentException("Proposed allocation exceeds draft quantity");
            }
            seenQuoteOrdinals[slice.quoteLineOrdinal()] = true;
        }
        for (int i = 0; i < draft.size(); i++) {
            if (allocatedPerDraftRow[i] != draft.get(i).quantity()) {
                throw new IllegalArgumentException("Proposed allocation omits draft quantity");
            }
        }
        for (boolean seen : seenQuoteOrdinals) {
            if (!seen) {
                throw new IllegalArgumentException("Proposed allocation omits quote ordinal");
            }
        }
    }
}
