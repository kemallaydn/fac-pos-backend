# POS-CAT-009 | Proposed explicit-unit rational conservation

Partial source-only engineering work for [POS-CAT-006 #161](https://github.com/kemallaydn/fac-pos-backend/issues/161) and [POS-PRICE-004 #159](https://github.com/kemallaydn/fac-pos-backend/issues/159), scoped under [#174](https://github.com/kemallaydn/fac-pos-backend/issues/174).

## Source observation, NOT vendor approval

Frozen `mobile-sales-new@6e58d67e/src/network/Utils.js:778-806` copies `stockCard.unit`, `unitDesc` (fallback to `AD`), `unitMultiplier`, `unitDivisor` and `stockBarcode.ptype`. Both multiplier/divisor conditional expressions contain assignment operators. This does **not** establish true units, legal product weights, the factor direction, conversion precision or a valid default `AD` sale. Do not copy its mutation/zero risks.

Existing `ProposedUnitRatio.ExactQuantity` and `ProposedRationalQuantityConservation.requireConserved` compare exact positive mathematical fractions. They intentionally carry no unit, so equality of 1/2 as a mass and 1/2 as a piece quantity would be indistinguishable without a separate unit gate.

## Source-only proposed safeguard

`catalog/domain/ProposedUnitTaggedConservation` adds `UnitTag` and `TaggedQuantity`. The tag is an **opaque, caller-provisioned canonical ASCII identity**, uppercase `[A-Z][A-Z0-9_-]{0,15}`; it is not inferred from legacy `unitDesc` or PMS fields. Its shape/length are engineering validation bounds, **not provider or fiscal standards**.

`requireConserved(source, allocations)` first rejects any part with a different tag (including KG vs G, AD vs KG) without applying a conversion, then delegates exact fraction sums to existing rational conservation, which also caps the proposed number of parts at 500. Identical explicit tags preserve 1/3 + 1/6 = 1/2, 1/2000 + 1/2000 = 1/1000 and caller list order; null, malformed tag, mixed units, under/overallocation, oversized/empty parts fail closed. Test labels are synthetic, not real authorized merchandise.

## Remaining acceptance

No service, API/DTO, endpoint, Flyway/DB, stock reservation, signed quote, refund, PSP/payment/fiscal, native device SDK or release flag is changed. The source/JUnit acceptance is **not** PMS unit decoding, scale calibration, weighted barcode interpretation, discount/tax rounding, approved KG-G equivalence or customer-sale authority.

Keep #161 and #159 OPEN until provider-approved unit list and conversion factor direction, granularity, identity/stock/quote evidence, hardware scanner/scale tests, provider staging and fiscal proof are documented. Local Maven tests at authoring: NOT RUN. Exact PR HEAD Java 25/PostgreSQL CI required before a clean squash merge.
