# FAC POS Backend Session | B1.18 UNVERIFIED unit proposal read API

- UTC date: 2026-12-06; State: STARTED. Agent: ChatGPT via connected GitHub; no local repo/worktree.
- Repo: kemallaydn/fac-pos-backend; branch: feat/pos-arch-003-unit-proposal-read-20261206; base main SHA: 2aa574176d0418af9ec6ae4ce0a11d5763d5a1d2.
- Independent active backend #242 uses POST historical stock observations (CI queued). This branch is read-only and should be reviewed separately.
- Existing `InternalUnitDefinitionProposalService` has store MANAGE_CATALOG authenticated `listProposals/readProposal`; the master proposal scope is merchant-wide, the requesting store must be authorized. Status solely PROPOSED_UNVERIFIED. Default OFF property `fac.pos.catalog.internal-unit-proposal-enabled`; no HTTP routes as of base.
- Goal: authenticated bounded merchant-wide historical unit proposal GET and one-by-ID GET, response no-store, 404 masked for missing foreign ID, strict OpenAPI and controller/route negative tests.
- Out of scope: unit approval or conversion, calibrated scale, stock availability, price/quote, sale/payment/fiscal, provider/ERP. Existing flag OFF unchanged.
- Local Maven/PostgreSQL/device NOT RUN. Exact-head GitHub Java25/PostgreSQL16 CI SUCCESS required for squash merge.
- Next: implement controller/security/contract/tests, checkpoint, PR; test and merge only after exact-head SUCCESS.

## Checkpoint | PAUSED_CI 2026-12-06
- Added `src/main/java/com/fac/pos/catalog/controller/InternalUnitProposalReadController.java`: authenticated/no-store paginated merchant unit proposal history and exact detail; 404 for missing/foreign ID.
- Security GET-only path allowlist, OpenAPI v1 two read-only schemas, `src/test/java/com/fac/pos/catalog/controller/InternalUnitProposalReadControllerTest.java` and `src/test/java/com/fac/pos/contract/OpenApiV1ContractTest.java` negative/route checks. PROJECT_STATUS updated.
- Latest implementation SHA before this checkpoint: `0643ce64bf59471f84f76dda19d9cb96ebf84c95`.
- Independent backend #242 POST historical stock-count observations was OPEN, CI #47659524573 QUEUED behind backend main verification; source changes touch overlapping OpenAPI and Security files so review mergeability after #242 merges.
- Local Java/Maven/PostgreSQL tests NOT RUN, exact PR-head CI mandatory. Real unit approval, calibration/scale, staging or hardware NOT RUN. No feature flags activated.
- NEXT: create PR, inspect CI, repair failing tests, squash-merge only after exact-head SUCCESS and conflict/security review.
