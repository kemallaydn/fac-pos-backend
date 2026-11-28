# POS-PRICE-001 / unique product identity in the dormant canonical V1 quote

Tracking issue: [#153](https://github.com/kemallaydn/fac-pos-backend/issues/153). Target domain: `pricing/model` only.

## Evidence and classification

**Legacy OBSERVED:** In the read-only frozen [`mobile-sales-new@6e58d67e` Home product-list code](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/screens/Home/Small/index.js#L145-L174), `_.uniqBy(..., 'barcode')` keeps the first product entry per exact barcode after limiting the original list to 1,500. This is **product-list UI behavior**. It does *not* establish whether the old basket may contain separate rows for the same scanned barcode (e.g., a different promotion/seller/weight). That rule remains open for domain characterization.

**New PROPOSED SAFETY:** The immutable draft-based `CanonicalSaleQuote` V1 is constructed only for a *consolidated identity draft* and rejects the same exact barcode twice, including repeated and conflicting SKU/quantity/price evidence. The checker uses exact case-sensitive barcode strings, preserving distinct barcodes and line order. It makes no price, stock or campaign decisions.

**Compatibility boundary:** This changes the set of V1 quote archives accepted by the *dormant* decoder; a rehashed legacy quote document containing duplicate barcodes will now be rejected as structurally unsafe. Before connecting an issuer or production archive, check whether existing allowed drafts can represent repeated barcodes under different seller/campaign contexts. If so, the proposed V1 line identity or version must be revised with fixtures rather than silently dropping extra lines.

## Code/test scope

- `CanonicalSaleQuote` rejects duplicate barcode on assembly prior to canonical digest calculation.
- Unit tests verify duplicate exact and conflicting lines fail, different barcode/same SKU does not get collapsed, case-sensitive handling, and unique ordered quote behavior remains unchanged.
- Archive regression modifies a valid two-line binary document into duplicate barcodes, recomputes SHA-256, and asserts it **still fails** decoding. A digest verifies byte integrity only; it does not confer authenticity.

## Not authorized / still open

No actual PMS-price-source verification, stock availability guarantee, tax regime approval, terminal possession validation, authenticated signature, live provider response, runtime quote issuer, checkout admission, payment, fiscal receipt, native device SDK or production release. `LEG-033`/`034`/`035`/`036` remain open and independent. Java 25 + PostgreSQL CI checks source regressions, not real financial acceptance.
