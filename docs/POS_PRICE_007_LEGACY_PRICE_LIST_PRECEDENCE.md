# POS-PRICE-007 | Legacy price-list priority characterization (proposed)

Partial technical characterization of [POS-PRICE-005 #160](https://github.com/kemallaydn/fac-pos-backend/issues/160), **not** closure of #160 or authoritative pricing.

Frozen source described in issue #160: `mobile-sales-new@6e58d67e/src/network/Utils.js:721-841` examines `stockPrice[]`, `stockBarcode.stockPriceNo` and an available HOPI customer ID. With HOPI it attempts list 7, then barcode-preferred number, then first entry. Without HOPI it attempts the barcode-preferred number when supplied, then first entry.

`LegacyPriceListPreference.candidateIndices` is a pure proposed model for **index ordering only**, using explicitly normalized nonnegative integer list references. It returns no amount, price validity, currency, discount, tax, stock state or provider authorization. Missing matches are skipped and an empty list returns no indices, never a zero-price product. Duplicate numeric list references are rejected as ambiguous rather than silently selecting one. This is a deliberate stricter proposed boundary, not claimed source equivalence.

Still blocked: actual PMS `num` type, strict-equality behavior, list ID/scoping, HOPI customer entitlement, missing-list/error semantics, vendor golden fixtures, price/tax/discount rules and certified device acceptance. **Do not wire this model into quote issuance, catalog financial output, payments, fiscal actions or production release.** LEG-033/034/035/036 remain OPEN.

## LEG-033 #103 correction
Frozen Utils.js:732–767 only enters the non-HOPI selection branch when stockPriceNo is not undefined. The normalized Java model now returns no candidates for absent reference without HOPI, rather than first row. Null is conservatively treated as unavailable; JS null/undefined and raw numeric/string distinctions still require approved fixtures. Never synthesize zero price. No runtime scope or price authority is introduced.
