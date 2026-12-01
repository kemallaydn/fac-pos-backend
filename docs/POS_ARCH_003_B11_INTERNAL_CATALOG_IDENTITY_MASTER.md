# POS-ARCH-003 B1.1 | INTERNAL product/barcode identity master

Scoped implementation [#179](https://github.com/kemallaydn/fac-pos-backend/issues/179) under still-open [backend multi-source epic #178](https://github.com/kemallaydn/fac-pos-backend/issues/178), decision [POS-ARCH-003](POS_ARCH_003_MULTI_SOURCE_CATALOG_PRICING_INVENTORY.md) and mobile [#327](https://github.com/kemallaydn/fac-pos-mobile/issues/327).

## Shipped in the PR when CI/merge succeeds
- Additive Flyway V36: `pos_internal_catalog_products` (merchant-owned SKU, description, active, optimistic row version), `pos_internal_catalog_barcodes` (exact scanned barcode -> product ID). Unique SKU and barcode **per merchant**, composite `(merchant_id, product_id)` FK to product and regex constraints. Never truncate leading zeros. Product is merchant-wide; future price/stock policy stays explicitly store-scoped.
- Source layer under `catalog/entity`, `catalog/repository` and `catalog/service`. No external provider dependency. `InternalCatalogMasterService` is annotated `@ConditionalOnProperty`, enabled only when `FAC_POS_INTERNAL_CATALOG_MASTER_ENABLED=true`; default FALSE. No controller, OpenAPI route or new mobile call.
- Registration checks authenticated actor via existing `PosAuthorizationService.requireStorePermission(..., MANAGE_CATALOG)`. `RolePermissionPolicy` grants this only to OWNER/MANAGER; CASHIER/AUDITOR cannot register. Transactional registration writes both product and barcode and records `INTERNAL_CATALOG_PRODUCT_CREATED` with opaque IDs. Duplicate SKU/barcode fails at database constraint. `findByBarcode` checks READ_CATALOG then scoped repositories and emits `CatalogItemSnapshot` **identity only**.
- JUnit: exact leading-zero/case, reject malformed/control input before persistence, wrong-role before storage/audit, lookup requiring merchant/valid store, duplicate failure. Real PostgreSQL 16 Testcontainers: two merchants can own same barcode independently, a merchant cannot re-use barcode/SKU, cross-tenant product foreign key is denied.

## Not implemented; separate acceptance
This is **not** an INTERNAL product management module ready for merchants: no admin REST API, store-specific pricebooks, units/approved KG-G conversion, category/variant CRUD, stock ledger, quantity adjustments, signed quote or sale. Source resolver B3, external ERP adapter B4, hybrid B5, real Android/scale/PMS/PSP/TMS/fiscal staging B6 remain OPEN. Existing PMS connector remains default-OFF and unchanged. No production identity/financial activity follows from writing a table.

Additive Flyway migration requires DB backup/review before production deployment. Exact HEAD Java25/PostgreSQL Testcontainers CI is mandatory; local Java/Maven tests were NOT RUN while authoring through GitHub.
