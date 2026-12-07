# FAC POS B1.26 | Read-only UNVERIFIED unit conversion candidates over HTTP
State: STARTED (2026-12-08 UTC), operator: ChatGPT connected GitHub, no local worktree.
Backend: kemallaydn/fac-pos-backend; branch feat/pos-arch-003-b126-unverified-unit-conversion-read; verified main ea8a5da90b64f7046594445e41f68d3809f52572, open backend PRs 0. Mobile main e5440c79899bb5c3429cb9d5b46915746210ddfd, open mobile PRs 0. Backend main Java25/PostgreSQL16 push CI 47918455117 completed SUCCESS; mobile main JS 47920718120 and source 47920718136 completed SUCCESS.
Refs backend epic #178 and mobile epic #327; issuer/legal #207 remains OPEN.

Scope: B1.26 is **only privileged read-only HTTP** for immutable merchant-scoped unit conversion candidate history already persisted under V45/46. Add default-OFF GET /api/v1/internal-unit-conversion-proposals and /{id}; bearer OWNER/MANAGER MANAGE_CATALOG for exact request merchant/store before DB read, bounded pagination, never CROSS-merchant or cashier. Return strict PROPOSED_UNVERIFIED candidate IDs and canonical ordered rational numerator/denominator as **decimal strings**, never floating point or effective scale/stock/price authority. No POST/PUT/PATCH/DELETE, no migration, no changes to conversion proposal service persisted logic, no production flag activation and no auto merchant acceptance.

Tests: controller unit positive/negative/authorization/no-store; real PostgreSQL16 service existing tests verify tenant/graph; OpenAPI exact DTO/paths, security method matcher + controller reflection; production flag OFF. Require exact PR HEAD full FAC POS Backend Verify Java25/PostgreSQL16 completed SUCCESS before SHA-locked squash. Local Java/Maven/PostgreSQL/Android/staging/device NOT RUN.
Next: implement controller, contract, tests; PR; CI and repair; merge only green.

## CHECKPOINT | IN_PROGRESS | 2026-12-08

- First source commit `490f20a2721362cd765220dc7aa8666e2e60fe31`: new default-OFF read-only `InternalUnitConversionProposalReadController` GET list/single, only historical unverified ratios, exact decimal string numerator/denominator and strict scope/ratio validation, controller JUnit.
- This commit adds GET security matcher (no POST/CSRF grant), strict OpenAPI V1 paths/schema/feature flag, reflected routes and contract checks, status and design document. Existing V44–V46 immutable conversion candidate and merchant authorization source unchanged. No approved conversion, price, stock, financial/provider actions.
- Local Maven/Java/Postgres NOT RUN (GitHub only). Open PR and verify exact-head full backend Java25/PostgreSQL16 Testcontainers SUCCESS before merge; real hardware/staging/operator/legal signoff not tested.
