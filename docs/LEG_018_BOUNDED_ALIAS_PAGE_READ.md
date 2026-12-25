# LEG-018 #101 | Bounded alias page read

## Contract and safety

The existing identity-only product list and attested-terminal search allow at most 200 exact aliases per product. Historical oversized data must fail closed; no alias may be silently truncated or treated as authorized price, stock or sale evidence.

The scoped, barcode-ordered repository read now requests at most `actual returned product count * 200 + 1` rows. If the extra witness exists, the entire response is rejected. If it does not, every returned alias still undergoes existing merchant, product-membership and per-product cardinality checks. This bounds entity materialization to 10,001 aliases for the manager's 50-product page or 4,001 for the terminal's 20-product page (less for a short page), not total database execution cost. Empty pages still skip alias access. No new API, schema, index, financial policy, feature flag or deletion.

## Verification

Existing service tests now require the exact bounded Pageable. Additional unit regression covers two products with 200 aliases each, then one with 201 below the aggregate page cap. PostgreSQL integration regression inserts historical oversized data, verifies that the repository returns exactly the overflow-witness limit in order, and checks stored rows are unchanged. Existing #275 real HTTP boundary remains. Local tests NOT RUN; require complete exact-head Java25/PG16 CI before merge. #276 concurrent write tests remain independent; the same integration file has non-overlapping insertions. Physical Android and legacy/provider acceptance remain OPEN.

## Product page integrity (2026-12-24 local follow-up)

Before alias materialization, both authorized read paths reject an oversized page, a continuation with a short/empty page, duplicate product UUIDs, and products outside the requested merchant or inactive scope. The alias read still uses actual page size and the overflow witness; duplicate exact barcode strings within or across products in the same tenant page fail closed rather than appearing as repeated identities. Leading zeros remain distinct. These checks do not change healthy query ordering, final-page behavior, role permissions, feature gating, or historical provider semantics. No schema/endpoint changes. New Mockito synthetic tests cover malformed repository slices on both paths and duplicate exact aliases. Full real PostgreSQL/legacy/provider/device acceptance remains open.
