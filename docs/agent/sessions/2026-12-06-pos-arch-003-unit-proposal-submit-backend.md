# FAC POS Backend session | B1.19 UNVERIFIED unit proposal POST

- UTC date: 2026-12-06; Status: STARTED; agent: ChatGPT connected GitHub, no local checkout.
- Branch feat/pos-arch-003-unit-proposal-submit-20261206 from exact backend main 9ac01d0986bd984a2f7403bee08f1793d31d4760, backend epic #178 and mobile #327.
- Prerequisite #243 unit read endpoint merged (backend main 9ac01d0986bd984a2f7403bee08f1793d31d4760), default-OFF `fac.pos.catalog.internal-unit-proposal-enabled`.
- Existing audited `InternalUnitDefinitionProposalService.propose` requires verified actor, MANAGE_CATALOG merchant/store authorization, strict uppercase code, COUNT/MASS/VOLUME and 0..6 precision. No approval or conversion.
- Parallel open backend #242 stock observation POST has a reconciled new HEAD `cca4e64a3a4fc73445b71bbf62640e698e9d052d` pending exact-head CI, and mobile #351 read-only unit preview CI running. They share Security/OpenAPI files, recheck after merges.
- Goal: one authenticated default-OFF `POST /api/v1/internal-unit-proposals` strictly accepts merchantId, storeId, unitCode, dimension, proposedFractionalDigits; 201 no-store and PROPOSED_UNVERIFIED receipt, validation/authorization/unique conflict handling. Add OpenAPI and negative tests.
- Excludes approved unit, scale calibration, unit conversion, effective stock balance, price, sale/payment, fiscal/ERP/provider. Production flags unchanged.
- Local Java/Maven/PostgreSQL and real hardware NOT RUN; exact PR HEAD Java25 + PostgreSQL16 full suite required before squash.
- Next: code, docs, contract tests, PR, CI and reconcile new main.

## Checkpoint | PAUSED_CI, 2026-12-06

- Added `src/main/java/com/fac/pos/catalog/controller/InternalUnitProposalWriteController.java` with exactly one authenticated, default-OFF, strict `Map` POST and no-store 201; existing service handles scope/unique/audit. SecurityConfiguration allows POST plus bearer-only CSRF exemption.
- Extended `src/main/resources/contracts/openapi/fac-pos-v1.yaml` with exact unapproved unit request and receipt; `src/test/java/com/fac/pos/catalog/controller/InternalUnitProposalWriteControllerTest.java` and `src/test/java/com/fac/pos/contract/OpenApiV1ContractTest.java` test 201, invalid/body/number/coercion, 401/403/409 and GET+POST contract. PROJECT_STATUS updated.
- Latest implementation commit prior checkpoint `593250a5f404e587948ac0a2d00dd4f9cbb29029`. Tests local NOT RUN; exact PR HEAD full backend Verify Java25/PostgreSQL16 required. Physical scale/staging/merchant unit policy not run.
- Concurrent #242 stock observation POST branch latest `cca4e64a3a4fc73445b71bbf62640e698e9d052d` has merged main #243 changes in a fast-forward merge commit, now clean diff/mergeable. Exact-head backend workflow #47661499060 still PENDING while prior old-head #47659524573 runs. If #242 merges first, reconcile Security/OpenAPI/contract before merging this branch and require rerun CI.
- Mobile unit preview PR #351 `ebe41bf05c451ce6ba68b0a2dc175431f01a06f7`, JS #47661741340 running, Source Contracts #47661741347 PASS at latest observation.
- NEXT: create PR, get exact HEAD Java/PostgreSQL CI, resolve conflicts and only merge successful. Nothing enables certified unit, live stock/price/payments.

## Reconciliation | 2026-12-07
- Backend #242 merged in main `5ee63bd9291443ea43b5907b80d7fbb36cc24c31`. Security/OpenAPI/contract combined without removing stock-count POST. Previous #244 CI failed at Java compilation, log expired; new exact-head CI mandatory.
