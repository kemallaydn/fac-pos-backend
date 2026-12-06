# FAC POS Backend Session | B1.17 stock count PROPOSED_UNVERIFIED submissions

- UTC date: 2026-12-06
- State: STARTED; agent: ChatGPT connected GitHub (no local checkout).
- Repo: kemallaydn/fac-pos-backend; branch: feat/pos-arch-003-stock-count-proposal-create-20261206; starting backend main SHA: 2aa574176d0418af9ec6ae4ce0a11d5763d5a1d2.
- Companion mobile PR #350 is OPEN; CI TypeScript previously failed, fixed in new head, still under validation. Backend #241 read-only stock count history was merged at 2aa574176d0418af9ec6ae4ce0a11d5763d5a1d2.
- Tracking backend #178, mobile #327. Existing service InternalStockCountProposalService.propose() is default-OFF, authenticated MANAGE_CATALOG store-authorized, validates active product and same-merchant unverified unit proposal, appends audited observation. NOT a stock balance/adjustment.
- Objective: explicitly POST an UNVERIFIED stock-count observation with merchantId, storeId, productId, unitProposalId, quantityAtoms; strict body allowlist and integer limits. Return 201 no-store and PROPOSED_UNVERIFIED only. Reject validation and authorization errors. Strict route security/CSRF exception, OpenAPI and negative tests.
- Excludes: approved unit/stock, inventory ledger, availability/reservation, price, sale, tax, payment, provider or ERP. Production default-OFF remains unchanged. No mobile POST until backend CI verified.
- Local tests NOT RUN; require exact-head CI Java25/PostgreSQL16 and security review, real device/staging NOT RUN.
- NEXT: implement/controller tests/contract, add checkpoint, open PR and repair CI before squash merge.

## 2026-12-06 checkpoint | PAUSED_CI
- Source files added/updated: `src/main/java/com/fac/pos/inventory/controller/InternalStockCountProposalWriteController.java`, `SecurityConfiguration.java` authenticated POST only and CSRF exemption, `src/main/resources/contracts/openapi/fac-pos-v1.yaml` precise POST body+201 schema, `src/test/java/com/fac/pos/inventory/controller/InternalStockCountProposalWriteControllerTest.java`, `src/test/java/com/fac/pos/contract/OpenApiV1ContractTest.java`, `PROJECT_STATUS.md`.
- Last implementation SHA before checkpoint: `2ca9728ad49b5d2b789536e839826769178de7d4`.
- Inputs: strict Map field keys; quantity accepts Integer/Long/BigInteger within 0..1e12 but rejects floats/strings; verified actor from CurrentPosIdentity, store-level MANAGE_CATALOG in service, no automatic approval/balance. Status always PROPOSED_UNVERIFIED and no-store.
- Local tests NOT RUN, CI not yet completed. Backend current main at session start `2aa574176d0418af9ec6ae4ce0a11d5763d5a1d2`.
- Mobile PR #350 has TypeScript syntax test issue corrected in branch HEAD `d28a664fbd79d9aa14f45258bdad0a50f13cb2c0`, JS check now SUCCESS, Source Contracts IN_PROGRESS.
- NEXT: open PR and verify exact-head backend Verify Java25/PostgreSQL16 success; repair any failures; merge only after PASS; real staging/hardware not run. No change to production feature flags.
