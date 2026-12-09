# POS-ARCH-003 | Internal product barcode alias administration

State: STARTED
As-of: 2026-12-09 UTC
Agent: ChatGPT via connected GitHub tools; no local checkout.
Repo: kemallaydn/fac-pos-backend
Branch: feat/pos-arch-003-product-barcode-alias-20261209
Base main: 70c05594062cb9fbd0514b856283e95be4ae89c5
Mobile main: 0eb60d228c6375871cee1cb87df41c00bd1eca17
PR at START: 0 open in either repo.
Verified exact-main backend CI: run #48314677877 SUCCESS (Java 25/PostgreSQL 16).
Verified exact-main mobile CI: #48312455113 JavaScript and #48312455114 Source Contracts SUCCESS.
Issue: https://github.com/kemallaydn/fac-pos-backend/issues/178
Companion issue: https://github.com/kemallaydn/fac-pos-mobile/issues/327

## Why / scope
- InternalCatalogBarcode database entity already permits distinct immutable merchant-scoped barcode aliases for one product; admin list reads every alias. Registration currently creates only one alias. Existing mutations can only rename description or soft-disable. Owner/Manager has no supported authenticated way to add an extra immutable barcode.
- Deliver a single new **explicit** add-alias action, under existing default-OFF and production-OFF internal-master feature gate, exact OWNER/MANAGER+store authorization, active product, mandatory expected product version, strict barcode validation, merchant-scoped unique barcode DB constraint, audit and transactional rollback.
- Preserve existing barcode mappings forever (no reassignment/deletion); no SKU change or price, VAT, stock, sale, checkout, fiscal, payment, provider or unit conversion feature.
- Add real PostgreSQL16 HTTP/JWT integration and Mockito tests, plus record controller/API docs. Coordinate mobile companion for manual barcode input and strict non-retry/fail-closed UI.

## Initial observations
- Backend InternalCatalogMasterService.register creates product+barcode atomically, list shows sorted aliases, but InternalCatalogMutationController only GET/PATCH description/POST disable.
- InternalCatalogProduct has @Version rowVersion and mutable updatedAt; barcode table unique (merchant_id,barcode). Avoid trusting client actor or stale list versions.
- A separate aborted exploratory B1.34 hold/reservation branch remains *unmerged with no PR*. Do NOT reuse or merge it; not part of this work.
- Known external gates still OPEN: #207 official legal price/tax/units/issuer; #178 internal stock ledger; device/staging acceptance. No live finance authority.

## Verification
Local Java/Maven/Android: NOT RUN. Only exact PR HEAD full Backend Verify SUCCESS (incl Java25/PostgreSQL16) authorizes squash. No CI claims until run results checked.

NEXT: 1) implement service/controller + tests; 2) update docs, open PR and verify exact-head CI; 3) merge only upon SUCCESS; add mobile companion separately.

## CHECKPOINT | 2026-12-09 | PAUSED_CI

- Code: `InternalCatalogProduct.markBarcodeAliasAdded` forces JPA parent version bump on a new immutable alias. `InternalCatalogMasterService.addBarcodeAlias` is transactional, exact version+store/tenant+OWNER/MANAGER+active product, uses existing merchant barcode unique DB constraint and audit. `InternalCatalogMutationController.addBarcode` POST /products/{productId}/barcodes validates exact body and maps both DB uniqueness and concurrent version changes to HTTP 409. `SecurityConfiguration` adds exact authenticated route and CSRF exemption.
- OpenAPI 3.1 `fac-pos-v1.yaml` and `OpenApiV1ContractTest` updated with only this real guarded endpoint. New JUnit cases in `InternalCatalogProductMutationTest`, `InternalCatalogMutationControllerTest` and `InternalCatalogAdminControllerIntegrationTest` include signed JWT/PostgreSQL, two aliases + old original, 409 rollback, foreign tenant/role, disabled barcode, malicious fields. Backend docs `POS_ARCH_003_INTERNAL_BARCODE_ALIAS_WRITE.md`, `PROJECT_STATUS.md`, `IMPLEMENTATION_PLAN.md` updated.
- Local tests NOT RUN (GitHub editor has no checked-out JVM/Maven); open PR and require full exact-head Java25/PostgreSQL16 Testcontainers CI SUCCESS. Do NOT merge while absent/queued/failed.
- Existing aborted reservation branch remains unmerged and outside this scope. No production flag toggles, payment, fiscal, tax, stock authoritative write or SKU mutation.
- Next 1) open PR and diff-review. 2) inspect exact-head CI and fix proved regressions. 3) merge only on SUCCESS; then start distinct mobile companion PR and CI.

## CHECKPOINT | 2026-12-09T14:40:02.210Z | POST-MERGE STOCK REGRESSION REPAIR

- Stock #263 exact PR-head full run #48321847228 SUCCESS and merged to backend main `00b261e56d70e02b02ea54f4801ea88211d45a8b`. Its *main push* run #48324407709 subsequently FAILED (852 tests, 1 error) under simultaneous identical request+hold inputs: PostgreSQL SQLSTATE 23505 on `hold_id` unique constraint. This is a real idempotency race; we must repair, not dismiss it as flaky test noise.
- Barcode PR #262 contains a clean two-parent reconciliation of #263 main plus its own feature changes. This branch now includes separate `fix(stock)` change in `InternalStockHoldCandidateAdmission.insertPending`: `ON CONFLICT DO NOTHING` on both indices with strict original-request fingerprint verification, plus **24-pair real PostgreSQL stress regression** in `InternalStockHoldCandidateAdmissionIntegrationTest`.
- Any previous CI on PR heads `958597...` or `7afef...` is STALE. Require *new exact HEAD* full Java25/PostgreSQL16 Testcontainers SUCCESS after last docs commit before SHA-locked squash. No live stock, stock release, payment, fiscal or provider gate changes. No local Maven; test NOT RUN until GitHub CI completes.
- Next: 1) verify combined exact-head full CI; 2) inspect stock stress results + all 852+ tests; 3) squash if green and then merge mobile #371 (its own exact-head JS/Source Contracts already green) after compatible backend API verified.
