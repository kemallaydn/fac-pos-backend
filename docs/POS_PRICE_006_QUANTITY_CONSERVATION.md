# POS-PRICE-006 | Preserve UNPRICED draft quantities across priced quote splits

Atomic [issue #162](https://github.com/kemallaydn/fac-pos-backend/issues/162), partial progress on [POS-PRICE-004 #159](https://github.com/kemallaydn/fac-pos-backend/issues/159).

## Source-based architectural difference

FAC POS Mobile `features/catalog/catalogDraftModel.ts` contains identity-only `CatalogDraftLine(barcode,stockCode,quantity)`. Same barcode scans currently add to a single identity/quantity draft entry. Backend `CanonicalSaleQuote` allows two distinct priced lines with identical barcode+stockCode but different unit price, tax basis points, price evidence, discounts or row ordinal; this is essential for refunds that refer to original quote line instances, not barcode alone.

Backend `SaleQuoteArchive.store` still compares UNPRICED draft rows against each priced row in strict positional order. **This does not yet support a provider-authorized split**, and remains deliberately unchanged. No source confirms authoritative PMS price/stock split eligibility, tax policy, signed quote issuer, stock reservations, or cash register certification.

## Atomic proposed validation

`DraftQuoteQuantityConservation.requireConserved(draft,priced)` is an isolated, pure `pricing/model` validation helper with no dependencies on Spring, SQL, network, fiscal/PSP or hardware.

- For each exact (barcode,stockCode) in an UNPRICED draft, **sum** the positive quantities of proposed priced quote line instances with the same identity and require equality. Repeated priced barcode keys are legitimate when summed quantities match; **do not rewrite, aggregate or reorder the priced quote objects or quote ordinal reference**.
- Fail closed on missing or extra quote identities, mismatched stock code for a barcode, under/overallocation, repeated UNPRICED draft identity entries, empty/null inputs, illegal code format, nonpositive or over-limit rows.
- Only one-to-many **count conservation** is checked. This does not verify money, VAT, weight fractional units, seller, discount policy, quote scope, issuance authenticity, expiration, idempotent stock hold, original sale or refund authorization. The 1..100000 per-line and 500-row limits are proposed engineering bounds, not provider regulatory approval.
- JUnit tests include two same-barcode rows with differing unitMinor, tax and evidence and a third stock identity; rejects under/overallocation and cross-identity substitutions; verifies original priced row order/instances remain unchanged.
- Full exact-head Java 25 + PostgreSQL/Testcontainers CI required.

## Release blocker

A trusted, signed quote issuer and vendor-approved golden fixtures must establish whether/how a draft quantity is legally split into multiple price/tax/lot rows. Before that, **do not replace** `SaleQuoteArchive.store` strict positional check or activate any checkout, payment, refund, fiscal or terminal API. LEG-033/034/035/036 and broader #159 remain OPEN.
