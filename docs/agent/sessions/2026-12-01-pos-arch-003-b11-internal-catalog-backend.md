# POS-ARCH-003 B1.1 | Internal product/barcode master

## STARTED 2026-12-01T13:47:43.717Z
- GitHub-connected assistant; repo `kemallaydn/fac-pos-backend`, branch `feat/pos-arch-003-b1-1-internal-catalog-master` from live verified backend main `d68f79eec94bdab786b5d25cac280f5a5e009e65`. Mobile main `ac7db24ade28e471470c1853a114da6562d98985`, both repos 0 open PR at START.
- Scoped issue [#179](https://github.com/kemallaydn/fac-pos-backend/issues/179) under backend implementation epic [#178](https://github.com/kemallaydn/fac-pos-backend/issues/178). Product design [POS-ARCH-003](../../POS_ARCH_003_MULTI_SOURCE_CATALOG_PRICING_INVENTORY.md) is committed to both main branches (backend docs PR #177, mobile #326).
- Read current GitHub agent rules, handoffs, source architecture, tenant authorization, catalog identity-only service, Flyway V1/V16, JPA Store/Merchant and Testcontainers examples. Frozen legacy product list remains untrusted; no pasted credentials or provider claims.
- Source task: INTERNAL merchant-scoped product/SKU plus barcode mapping (leading-zero and exact-case), additive Flyway migration and explicit composite tenant FK. Separate catalog MANAGE permission for owner/manager; backend-internal feature flag default OFF, no HTTP routes. Include audit, transactional create, scoped identity read and tests (unit + PostgreSQL).
- No external PMS fallback, price/stock/VAT/weight/quote/PSP/fiscal/native SDK, payment routes, automatic migration of legacy product data or production activation. Parent #178, provider #159/#161 and mobile #327 remain OPEN.
- No local checkout or uncommitted source inspected (GitHub connector only). Local Maven/JUnit NOT RUN; exact PR HEAD full `FAC POS Backend Verify` Java25/PostgreSQL SUCCESS required before expected-SHA squash.
- NEXT: commit source+tests/docs on this isolated branch, open issue-linked PR, fix CI failures then merge/close only #179 when green.

## CHECKPOINTS

## CHECKPOINT 2026-12-01T13:50:43.532Z | CODE WRITTEN / CI NOT RUN

- Added V36 merchant-scoped internal product/SKU and barcode tables with composite tenant FK, JPA entities/repositories and default-off `InternalCatalogMasterService`. No HTTP routes. OWNER/MANAGER MANAGE_CATALOG permission only; audit event and exact string read.
- Wrote authorization, duplicate failure, malformed value and leading-zero unit cases and PostgreSQL Testcontainers schema/tenant isolation tests.
- Documented in `docs/POS_ARCH_003_B11_INTERNAL_CATALOG_IDENTITY_MASTER.md`, plan and status. Explicit flag remains FALSE by default; no price/stock/unit/provider/payment/SDK changes. Local build NOT RUN. Next: issue-linked PR, exact PR-head Java25/PostgreSQL CI, fix failure if any, SHA-locked merge and close only scoped #179.

## CI FIX 2026-12-01T13:57:27.019Z | FULL SUITE RED → RETEST

- Exact first PR HEAD `cbbf16b6783d2234e93537a28ee1b192f60d9dbf`, Java25/Postgres [run #46660787747](https://github.com/kemallaydn/fac-pos-backend/actions/runs/46660787747) FAILED **1/525** at pre-existing production migration boundary test; new internal catalog unit/integration tests ALL PASS. Error expected Flyway max version 35, actual V36. No monetary errors.
- Updated `src/test/java/com/fac/pos/synchronization/service/ProductionMigrationBoundaryIntegrationTest.java` to require version 36 and assert presence of new internal catalog product table under separately migrated production profile. No runtime permission/flag changes.
- Fresh HEAD full Java25/PostgreSQL CI required before clean squash; parent epic #178 and provider gates remain OPEN.
