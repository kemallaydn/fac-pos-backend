# POS-PRICE-001 | Preserve sale-line identity independent of product barcode

Tracking: [#153](https://github.com/kemallaydn/fac-pos-backend/issues/153). Scope: dormant `pricing/model` only. This note supersedes the original proposed “reject duplicate barcodes” assumption.

## Evidence classes and CI-driven correction

- **Legacy OBSERVED:** frozen `mobile-sales-new@6e58d67e` `Home/Small/index.js:145-174` uses `_.uniqBy(..., 'barcode')` on a *product list* after taking its first 1,500 flattened entries. The code does **not** establish that a sale receipt, campaign, seller or refund has exactly one row per barcode.
- **Existing new domain VERIFIED BY TESTS:** `ItemRefundLedgerTest.quote()` uses two quote rows both barcode `001`, stockCode `A`, but with different unit prices/tax/quantity/evidence, then refunds these *separately by original row ordinal*. The original PR CI failed all three refund tests when quote-level dedup was added. Modifying those tests to hide the issue would be data loss. The proposed rule was removed.
- **New proposed helper:** `CanonicalSaleQuote.lineReference(int)` returns immutable quoteId, canonical SHA-256, zero-based row ordinal, barcode, stock code and price evidence metadata. Unlike a barcode-only key, these uniquely distinguish different row positions in an immutable quote document. The helper does not store a new financial record, issue a quote, sign content or authorize a refund.

## Tests and compatibility

- Quote construction continues to allow two rows with the same exact barcode, including repeated identical rows and different price/tax/evidence rows; order and gross/net/tax computations remain unchanged.
- Unit tests assert two distinct ordinal references, their quote/digest binding, rejected invalid indexes and exact-case identity handling. `CanonicalQuoteDecoder` roundtrip preserves both original rows and respective amounts. Existing `ItemRefundLedgerTest` must remain green on exact head.
- The V1 canonical binary serialization and persisted archive format are **unchanged**. A local SHA-256 digest verifies bytes/content, **not** authenticity; provider-approved signatures and evidence provenance are still required.

## Outstanding external gates

The available source does not establish authoritative current price, tax/rounding policy, stock hold, special campaign line behavior, real terminal identity, signed quote issuer, payment, receipt, PSP/fiscal approval or device certification. `LEG-033/034/035/036` remain OPEN. No live financial or provider endpoint is enabled.
