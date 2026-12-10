# FAC POS | Active INTERNAL catalog, price and stock delivery map

**Active scope:** INTERNAL merchant-owned POS capabilities only. **Updated:** 2026-12-05. **Tracking:** [Backend #178](https://github.com/kemallaydn/fac-pos-backend/issues/178), [Mobile #327](https://github.com/kemallaydn/fac-pos-mobile/issues/327).

This document supersedes the **product direction** in [the withdrawn external ERP/HYBRID ADR](POS_ARCH_003_MULTI_SOURCE_CATALOG_PRICING_INVENTORY.md). That old ADR remains in Git history for migration/audit reference, **not as implementation instructions**. In particular, do not implement B3/B4/B5 source routing, ERP crosswalk/providers, HYBRID policy, or optional ERP registration based on the withdrawn ADR. Legacy identity-only PMS read adapters are separate, default-off and require their own verified authority.

## As-shipped source vs live business acceptance

| Capability | Verified source boundaries | What remains missing |
| --- | --- | --- |
| Internal product master | Default-OFF `InternalCatalogAdminController`: authorized store-scoped registration and paginated identity-only list, SKU/description/barcodes. `InternalCatalogMutationController`: versioned description edit and soft-disable. | Runtime admission, safe search/filter, verified product/category publication and store deployment |
| Attested terminal identity search | Default-OFF `GET /api/v1/internal-catalog/items/search` requires verified same-merchant/store SELL permission + trusted active terminal before bounded literal SKU/description or exact barcode lookup. Only unpriced active identity page (limit 20); no PMS fallback. | Optional mobile read-only caller, hardware/staging acceptance and approved price/stock still missing |
| Catalog read | `InternalCatalogMasterService.findByBarcode` enforces `READ_CATALOG`; admin list requires `MANAGE_CATALOG`, authorization before queries. B1.21 adds separately default-OFF attested-terminal exact-barcode identity-only GET, requiring SELL scope and current trusted terminal, no PMS fallback, no cashier sale authority. | Owner-approved product browse/lookup UI and merchant/store scope acceptance; no price/stock inferred from a barcode |
| Category/unit proposals | Historical, default-OFF and `PROPOSED_UNVERIFIED` proposals (including V48 categories and rational unit candidates). | Merchant-approved taxonomy, valid dimensional units, weighted-barcode/scale semantics and production publication |
| Price drafts | Scoped drafts are **unapproved** and must never become live selling prices or payable quote. | Legal/source-of-truth approval for VAT/currency/minor units/rounding, merchant/store effective price books, published revisions |
| Store stock count proposals | V47 observational proposal, default OFF; not inventory. | Atomic stock movement ledger, reconciliation, reservations/expiry/reversal, concurrency, audited adjustments |
| Checkout/sale | Existing pure money/quantity/quote/sale safety primitives are partial scaffolding. Mobile payable amount and payment remain unavailable. | Authenticated and immutable authoritative quote, distinct ordinal lines for same-barcode multiple prices, approved inventory hold, certified PSP/TMS/fiscal and devices |

**Do not delete or edit deployed historical Flyway V49–V51** solely because external-source runtime modules were removed in backend PR #235/#236. Existing checksums/schema upgrades may depend on them; they do not authorize EXTERNAL/HYBRID behavior.

## POS-ARCH-003 B1.27 | Admin category draft -> active product identity read (2026-12-08)

Partial backend `GET /api/v1/internal-category-proposals/{categoryId}/products`, behind existing `fac.pos.catalog.internal-category-proposal-enabled=false`: only verified OWNER/MANAGER with `MANAGE_CATALOG` can manually inspect **historical `PROPOSED_UNVERIFIED`** associations to currently active merchant-owned internal product identities. No category publication, cashier product discovery, price/stock/tax/quote, barcode provider or payment authority; use the same tenant and bounded page constraints as existing draft category GET. V52 adds a reverse-category read index without changing V48 data. Approved category model, external issuer #207 and physical acceptance remain OPEN.

## POS-ARCH-003 B1.28 | Independent category review evidence (2026-12-08)

Partial source-only backend review ledger, **not category publication**. V53 preserves V48 unverified category/assignment history against PostgreSQL UPDATE/DELETE/TRUNCATE; an active independent merchant OWNER may record `READY_FOR_FURTHER_VERIFICATION` or `NEEDS_REVISION` review observations with version-CAS and strict idempotency. Both remain `REVIEW_ONLY_UNVERIFIED`. The new GET/POST `/api/v1/internal-category-proposals/{categoryId}/reviews` is separately default-OFF and production hard-OFF. An accepted recommendation cannot produce approved category, cashier browse, priced item, stock mutation or sale. Actual tenant-verified business category publication/rollback, authorized product-category assignment, issuer/legal pricing/unit/tax and physical retail acceptance remain necessary. Epic #178, #207 and mobile LEG-017 #81 stay OPEN.

## Implementation order and exact gates

1. **Identity-only browse/search**: extend existing authorized internal list with bounded, stable search of SKU/description/barcode if tests and query/index review support it. Maintain permission checks *before* datastore access, tenant+store scope, `page 0..1000`, `limit 1..50`, no-store caching, stale response/duplicate-barcode protection, and missing/denied/invalid states. Keep feature flag OFF. Coordinate mobile consumer contract and Testcontainers coverage. A paginated admin list must not silently become a public/cashier sale authority.
2. **Approved category/unit and inventory model**: first define privileged approval and versioning, then atomic store-level ledger, stock hold/cancel and conservative concurrency tests. Never convert proposal counts to sellable stock without explicit reconciliation/authorization.
3. **Authoritative price/quote**: independently verify issuer and merchant legal rules ([backend #207](https://github.com/kemallaydn/fac-pos-backend/issues/207)); resolve same-barcode split lines ([#159](https://github.com/kemallaydn/fac-pos-backend/issues/159)), legacy priority ([#160](https://github.com/kemallaydn/fac-pos-backend/issues/160)) and weighed conversion ([#161](https://github.com/kemallaydn/fac-pos-backend/issues/161)). Backend sole authority for exact-priced, tax-aware, signed/immutable, expiring quote; mobile displays and never guesses.
4. **Sale, PSP/TMS, fiscal and hardware**: idempotency and durable audits; UNKNOWN/HOLD never automatically retry a charge. Physical scanner, scale, Android phone/tablet accessibility, printer, terminal pairing and staging evidence are distinct acceptance gates. Production feature flags remain closed without explicit operator/business authorization.

## Code/contracts to inspect before an implementation PR

- `src/main/java/com/fac/pos/catalog/controller/InternalCatalogAdminController.java`
- `src/main/java/com/fac/pos/catalog/service/InternalCatalogMasterService.java`
- `src/main/java/com/fac/pos/catalog/repository/InternalCatalogProductRepository.java`
- `src/main/java/com/fac/pos/catalog/repository/InternalCatalogBarcodeRepository.java`
- Mobile `src/features/catalog/InternalCatalogListPanel.tsx` and `src/infrastructure/http/PosApiClient.ts`
- `src/main/resources/application.yml` (default-OFF source of truth)
- `docs/agent/SESSION_PROTOCOL.md`, `AGENTS.md`, and actual current issue/PR comments

**Acceptance discipline:** Java 25 / Spring Boot 4.1.2 / PostgreSQL 16 Flyway + `ddl-auto=validate`. Every code PR must provide service authorization, negative cases, exact PR HEAD CI, and explicit provider/device/business NOT RUN statuses. A green docs or source-only CI does not establish working checkout.

## 2026-12-10 | Category review event INSERT admission

New `InternalCategoryReviewEvent` objects carry an assigned request UUID but are explicitly new for JPA `Persistable`; loaded/persisted objects clear the transient new flag. The service's previously admitted exact replay remains read-only; a newly constructed event cannot silently merge into a colliding immutable record. Database PK, version uniqueness, V53 guard and transaction-bound audit remain authoritative. Racing identical requests may return 201 plus 200 replay or 409 conflict; a subsequent exact replay returns 200. Distinct requests at the same version admit only one 201. Three real PostgreSQL/JWT regressions authored, local tests NOT RUN. No schema/endpoint/production activation or approved taxonomy/financial authority.
