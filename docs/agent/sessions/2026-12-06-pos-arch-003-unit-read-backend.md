# FAC POS Backend Session | B1.18 UNVERIFIED unit proposal read API

- UTC date: 2026-12-06; State: STARTED. Agent: ChatGPT via connected GitHub; no local repo/worktree.
- Repo: kemallaydn/fac-pos-backend; branch: feat/pos-arch-003-unit-proposal-read-20261206; base main SHA: 2aa574176d0418af9ec6ae4ce0a11d5763d5a1d2.
- Independent active backend #242 uses POST historical stock observations (CI queued). This branch is read-only and should be reviewed separately.
- Existing `InternalUnitDefinitionProposalService` has store MANAGE_CATALOG authenticated `listProposals/readProposal`; the master proposal scope is merchant-wide, the requesting store must be authorized. Status solely PROPOSED_UNVERIFIED. Default OFF property `fac.pos.catalog.internal-unit-proposal-enabled`; no HTTP routes as of base.
- Goal: authenticated bounded merchant-wide historical unit proposal GET and one-by-ID GET, response no-store, 404 masked for missing foreign ID, strict OpenAPI and controller/route negative tests.
- Out of scope: unit approval or conversion, calibrated scale, stock availability, price/quote, sale/payment/fiscal, provider/ERP. Existing flag OFF unchanged.
- Local Maven/PostgreSQL/device NOT RUN. Exact-head GitHub Java25/PostgreSQL16 CI SUCCESS required for squash merge.
- Next: implement controller/security/contract/tests, checkpoint, PR; test and merge only after exact-head SUCCESS.
