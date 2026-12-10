# POS-ARCH-003 | INTERNAL product: append a second barcode safely

Partial delivery under [backend internal catalog epic #178](https://github.com/kemallaydn/fac-pos-backend/issues/178) and mobile [#327](https://github.com/kemallaydn/fac-pos-mobile/issues/327).

## Actual product-manager problem

The FAC POS database has a merchant-scoped product master and a separate immutable barcode identity table. One product can already have multiple barcode rows (sorted in the manager's product list) but the existing API only creates the *first* barcode when a product is registered. Later manager edits can change description or disable the product, **not add a new barcode**. This makes a product with two manufacturer/packaging identifiers unnecessarily require manual database intervention.

## Shipped, guarded HTTP contract

Authenticated `POST /api/v1/internal-catalog/products/{productId}/barcodes`, request JSON exactly:

```json
{"merchantId":"00000000-0000-0000-0000-000000000001","storeId":"00000000-0000-0000-0000-000000000002","expectedVersion":3,"barcode":"0001234567890"}
```

- Flag **`fac.pos.catalog.internal-master-enabled=false` by default**. Production remains OFF; this PR does not turn the flag on. Only signed-in OWNER/MANAGER with `MANAGE_CATALOG` for active merchant/store may append.
- `expectedVersion` must come from an explicit authenticated `GET /api/v1/internal-catalog/products/{productId}` detail request, not from the unversioned product list. Exact nonnegative integer, immutable product id, exact `merchantId` and `storeId` scope. No trusted `actorId` from body/header.
- `barcode` is an exact, case-sensitive alphanumeric/period/underscore/hyphen string 1..64 chars. Leading zeros stay unchanged. **Existing SKU, other barcodes and product identities are immutable**, including after disable. No removal/reassignment endpoint.
- The existing PostgreSQL uniqueness constraint `(merchant_id,barcode)` prevents duplicate use anywhere within the merchant, including retired products. Owner/MANAGER calls use the same transactional `@Version` parent product update and opaque-ID audit event `INTERNAL_CATALOG_BARCODE_ADDED`, so stale writes and audit/DB failures roll back both product revision and alias append.
- Response HTTP **200** `Cache-Control: no-store`: exact `{id,merchantId,sku,description,active,version}` updated metadata. Existing GET list still returns sorted barcode aliases; no paid price, tax, availability or other financial fields.
- Fail-closed: 400 malformed or unknown fields, 401 no verified JWT, 403 wrong role/store/tenant, 404 absent/inactive product or feature OFF, 409 reused barcode or stale expected version. Unknown request outcome is **not** safe to auto-repeat; reread product detail and list before another deliberate attempt.
- This implementation adds a narrow SecurityConfiguration CSRF exemption (stateless bearer-only) and authenticated route; other new paths remain denyAll. The public OpenAPI path is versioned, explicit, and covered by method/schema assertions.

## Verification and boundaries

Backend unit tests validate shape and role checks, audit, CAS and data-only response; PostgreSQL16 MockMvc/JWT integration verifies both aliases in the same product, original leading zero preservation, JPA version increment, stale/duplicate conflicts, cross-tenant/CASHIER denial, disabled product and rollback. **Exact-head Java25/PostgreSQL16 full CI is required before merging**; local Java/Android and provider staging NOT RUN.

This is **real nonmonetary product identity administration** but NOT confirmation of official price/KDV/stock approval. No sale, stock journal, reservation, PSP/TMS, fiscal, external ERP/HYBRID or production rollout. For future live cashier barcode scans still require authenticated active terminal and verified product identity. Keep #178 / #327 / #207 OPEN.

## LEG-018 | Bounded identity cardinality (2026-12-10)

The mobile product-identity decoder already requires 1..200 distinct barcode strings per product. The backend alias append and list/search response now enforce the same bound. A product with 199 barcodes can append its 200th; an append at or above 200 returns HTTP 409 before product version, barcode or audit mutation. The existing transaction and parent optimistic version check serialize competing writes. Historical rows are neither deleted nor silently truncated; an oversized historical list/search result fails closed and requires operator review. This is an INTERNAL API compatibility guard, not a legacy PMS business limit or approval of price/stock/sale. No DB migration or feature-flag change. Four regression tests cover service, controller, list/search and PostgreSQL HTTP boundary. Full CI required.

## LEG-018 | Concurrent boundary regression (2026-12-10)

Two synchronized-start authenticated HTTP requests exercise PostgreSQL16/JPA at the existing 199-alias boundary and across two products competing for one merchant-scoped barcode. Each test requires exactly one 200 and one 409, only the winner's version and audit increment, exact barcode ownership and no partial losing write. The boundary test also verifies a readable 200-alias list. Same authorized OWNER token on two separate request threads; the exact internal transaction interleaving is not forced. Test-only coverage, not a new limit, migration or runtime policy. Local tests NOT RUN; full exact-head CI required.
