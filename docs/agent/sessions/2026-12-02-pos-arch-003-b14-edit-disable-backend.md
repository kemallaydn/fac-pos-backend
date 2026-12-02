# POS-ARCH-003 B1.4 | Safe INTERNAL product edit/disable service

## STARTED 2026-12-02T11:19:36.218Z
- GitHub-connected development; backend repo `kemallaydn/fac-pos-backend`, branch `feat/pos-arch-003-b14-internal-product-edit-disable` from verified main `5415cbafd282e55e1bb7223572d3b992019c3976`, mobile main `9025727d3ed7f0e32ee6e9c43a1345c74291fdd3`; both repos no known open PR at work start. B1.3 backend PR #184 and mobile PR #331 SHA-locked squash merged, Java25/PostgreSQL 543/543 and mobile JS/Source contracts SUCCESS, scoped #183/#330 closed.
- Task [issue #185](https://github.com/kemallaydn/fac-pos-backend/issues/185) partial backend source epic #178; mobile epic #327 OPEN. Read AGENTS, AI_HANDOFF, SESSION_STATE and docs/agent/SESSION_PROTOCOL, actual B1.1/V36, B1.2 auth service, B1.3 list and test integration, PosAuditService. No local repo checkout (GitHub connector writes), Java/Maven locally NOT RUN.
- Limit to source-only guarded description rename + irreversible soft-disable (disable only, no silent reactivation), optimistic expected row version and JPA @Version, merchant and active store scope checked before repo, audit in one transaction, barcodes reserved after disable. No new endpoints/DTO changes for existing 201/200 client responses, no money, VAT, unit, inventory ledger, provider or fiscal/PSP. Default flag OFF. New REST edit APIs require a separate B1.5 issue and new mobile contract after verification.
- Tests: Java unit validation/role/tenant failure + duplicate/stale/no-op, actual PostgreSQL version and disabled list/lookup/reserved barcode proof, audit. Same exact PR HEAD full Java25/PostgreSQL CI SUCCESS and clean expected-SHA squash needed before issue close. Parent #178 stays OPEN.

## CHECKPOINTS

## CHECKPOINT 2026-12-02T11:21:14.635Z | B1.4 SOURCE AND TESTS WRITTEN; CI NOT RUN

- `InternalCatalogProduct` description rename and irreversible soft-disable change only description/active/updatedAt; UUID/SKU/merchant/barcodes immutable. `InternalCatalogMasterService` adds source-only admin get/rename/disable with trusted actor MANAGE_CATALOG before scoped product query, expected @Version stale guard, transaction + ID-only update/disable audit. No controller/OpenAPI/flag changes.
- New Java unit `InternalCatalogProductMutationTest` and real PostgreSQL16 `InternalCatalogProductMutationIntegrationTest` demonstrate actual version increments, stale conflicts, disabled product no longer returned but SKU/barcode reservation remains, denied tenant/roles, audit failure rolls back already-flushed row. Document `docs/POS_ARCH_003_B14_INTERNAL_PRODUCT_MUTATIONS.md`, plan/status. Local Maven NOT RUN; exact current-head CI required before any merge and scoped issue #185 close. Backend #178/mobile #327 remain OPEN.
