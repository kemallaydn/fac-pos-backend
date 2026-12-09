# POS-PRICE-008 | Explicit candidate allocation of an unpriced draft into quote line ordinals

**Source-only PROPOSED safety check; no approved quote, sale, price or stock authority.**

Issue: [POS-PRICE-004 #159](https://github.com/kemallaydn/fac-pos-backend/issues/159), parent [internal POS #178](https://github.com/kemallaydn/fac-pos-backend/issues/178). Existing quantity-conservation foundation: [POS-PRICE-006](POS_PRICE_006_QUANTITY_CONSERVATION.md). The authoritative approval blocker remains [#207](https://github.com/kemallaydn/fac-pos-backend/issues/207).

## Concrete mismatch seen in source

- Mobile `src/features/catalog/catalogDraftModel.ts`: `addCatalogItem` holds only barcode/stockCode/description and an integer quantity. It merges repeated identical barcodes, rejects changed stock identity, and never stores an approved price.
- Backend `CanonicalSaleQuote`: one barcode and stock code may occupy distinct quote rows with different price evidence, currency policy, VAT or quantity. Its immutable quote document gives each row a zero-based ordinal and SHA-256 content digest; digest is **not a signature**.
- Backend `DraftQuoteQuantityConservation`: checks exact sum by barcode+stockCode but does not describe which original draft row produced each individual quote ordinal.
- Backend dormant `SaleQuoteArchive.store`: still requires strict positional equality and intentionally rejects proposed priced splits. **This PR does not change it**, add a Spring bean, create a new API, write to PostgreSQL, or enable any sale/checkout/payment.

## Pure candidate-witness semantics

`DraftQuoteLineAllocationWitness.Witness` is an immutable list of `Slice(draftRow,quoteLineOrdinal,quantity)` records plus exact `quoteId`, canonical `documentSha256`, `draftId` and `draftVersion`. `requireExact(unpricedDraft,proposedQuote,witness)` verifies all of these as structural claims.

1. The candidate's full lowercase SHA-256 **matches the specific assembled quote**. A changed issuer-facing document, quote ID, draft version, amount, tax, price-evidence UUID or merchant/store/terminal/actor changes the quote digest and invalidates the old candidate.
2. Draft and priced rows first pass the existing exact `DraftQuoteQuantityConservation` integer-bounded check. No missing/extraneous identities, duplicate unpriced identities, negative/zero quantities, or quantity inflation.
3. Every proposed quote row's zero-based **ordinal appears exactly once** in the witness, and every slice attributes that row's full positive integer quantity to exactly one actual draft-row index. The referenced barcode and stock code must match exactly, including case and leading zeros.
4. Every original draft-row quantity is fully allocated, with no over-allocation. Source rows and quote rows remain unchanged and in their original order; neither barcode de-duplication nor tax/price-list inference occurs.
5. The witness holds no approval role, no signing key, no financial action, no DB reservation and no proof of who authored it. It is only a *candidate structural proof*, not an approved split policy.

**Tests:** synthetic same-barcode price+VAT/evidence split with unsorted witness entries; same-barcode different-stockCode swap denial; duplicate/missing/foreign/invalid quote ordinal denial; wrong quantity and omitted draft identity; witness immutability and malformed inputs; quote ID, digest, other merchant and draft-version replay rejection. Synthetic Java tests are not validated provider fixtures. Full exact PR-head Java25/PostgreSQL16 CI must complete SUCCESS before merge.

## What remains explicitly blocked

A future independent and legally authorized merchant/issuer must define when a product/weight/lot/campaign can be priced separately, how split taxes/rounding/discounts work, which stock units are held/released once, and how provenance and non-replay are persisted. Need real approved rules, official issuer identity/keys, signed quote, merchant/store/terminal/actor permissions, expiration, one-time reservation and external fiscal/PSP/TMS/device staging. The current witness alone prevents none of these external failures. Keep #159, LEG-033/034/035/036 and #207 OPEN.

**Do not wire into `SaleQuoteArchive.store`, price rendering or live checkout based only on tests.**
