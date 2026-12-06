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
