# FAC POS session | POS-ARCH-003 internal product search

- UTC date: 2026-12-05
- Agent: ChatGPT connected GitHub
- State: STARTED
- Repo: `kemallaydn/fac-pos-backend`
- Branch: `feat/pos-arch-003-internal-product-search-20261205`
- Verified baseline main: `882acd0f7c7993dda72382b0d0c5ae89ceb7c4e8`
- Verified mobile main: `a69741f1f87b2cf16ad0758a8cf7adb2dda52420`
- Issue: https://github.com/kemallaydn/fac-pos-backend/issues/178
- Related docs PR: https://github.com/kemallaydn/fac-pos-backend/pull/237 (CI running on `8c7bdb8cfe0811a2ed63baf501a98bbfec5b1f40`)
- Open PRs at start: backend #237; mobile status NOT RECHECKED in this phase
- Local checkout/dirty status: UNAVAILABLE, remote source used
- Existing source: default-OFF `InternalCatalogAdminController`, `InternalCatalogMasterService`, product/barcode JPA repositories; current paginated manager-only list; no trusted price/stock.
- Objective: optional, bounded `query` on existing administrative product list; merchant scope and `MANAGE_CATALOG` before DB; preserve no-store, stable pagination, exact barcode and SKU/description lookup; tests.
- Strict non-goals: public cashier lookup, prices, VAT, inventory, provider, ERP routing, payments, feature flag activation or migrations.
- Tests at start: NOT RUN. Exact HEAD backend verify required; no merge until SUCCESS.
- NEXT: implement source+negative controller/PostgreSQL tests, push PR, inspect CI and record result.

## Checkpoint — 2026-12-05 | PAUSED_CI
- Source changes committed in branch: `InternalCatalogAdminController.java` optional `query`, bounded validation/no-store; `InternalCatalogMasterService.java` scoped search dispatch after `MANAGE_CATALOG`; `InternalCatalogProductRepository.java` JPQL literal substring SKU/description + **exact** barcode.
- Tests changed: `InternalCatalogAdminControllerTest.java`, `InternalCatalogMasterListTest.java`, PostgreSQL `InternalCatalogMasterIntegrationTest.java` (tenant isolation, inactive products, leading-zero barcode exactness).
- Last changed commit prior to checkpoint: `5a9c67c31d6170aedfa438054e52021131f42d4b`. No local Maven/PG execution; CI on exact PR HEAD is mandatory.
- Existing default-OFF feature flag remains unchanged; no UI/public cashier access, price, stock, payment or provider authority added.
- NEXT: open PR, record exact HEAD, inspect GitHub Actions; only green checks authorize merge.
