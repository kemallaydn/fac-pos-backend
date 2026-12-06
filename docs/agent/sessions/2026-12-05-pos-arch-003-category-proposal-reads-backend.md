# POS-ARCH-003 | B1.12 unverified category proposal read endpoints

| Field | Value |
|---|---|
| Started UTC | 2026-12-05 |
| Agent | ChatGPT connected GitHub |
| State | STARTED |
| Repo | `kemallaydn/fac-pos-backend` |
| Branch | `feat/pos-arch-003-category-proposal-reads-20261205` |
| Verified base main SHA | `387e499cf36d3bd0434e41889fba9178dfaf8a5c` |
| Mobile main SHA | `a69741f1f87b2cf16ad0758a8cf7adb2dda52420` |
| Tracking | Backend #178, mobile #327 |
| Other active PRs | Backend #238 (full PostgreSQL suite running); mobile #346 (all exact-head JS/source CI SUCCESS) |
| Prior context | Docs PR #237 merged; internal-category-proposal-enabled remains default OFF |

## Objective
Expose only **explicitly unverified read-only category and product-category proposal histories** to verified merchant-store OWNER/MANAGER via existing `InternalProductCategoryProposalService`. Use its privileged `MANAGE_CATALOG` access checks before repository read. Strict bounded page and no-store cache. Responses retain `PROPOSED_UNVERIFIED`; never infer approved taxonomy or cashier routing.

## START
- Remote GitHub only; local checkout/git status not available. Live exact main/PR SHAs verified via connector.
- Read service and repository and PostgreSQL16 integration tests; existing proposal storage V48 and service are default OFF, with **no previous HTTP API**.
- No sales, category approval/publish, stock, price, financial, PSP, device, provider, active feature flags or migration changes authorized.
- Tests: NOT RUN. Need controller unit tests, OpenAPI and exact PR-head Maven+PostgreSQL suite.
- Next: implement narrow GET controller and tests; open PR, then validate exact-head CI.

## 2026-12-05 checkpoint | PAUSED_CI
- Implemented and committed: `src/main/java/com/fac/pos/catalog/controller/InternalCategoryProposalReadController.java`, `src/main/java/com/fac/pos/security/SecurityConfiguration.java`, `src/main/resources/contracts/openapi/fac-pos-v1.yaml`, `src/test/java/com/fac/pos/catalog/controller/InternalCategoryProposalReadControllerTest.java`, `src/test/java/com/fac/pos/contract/OpenApiV1ContractTest.java`, `PROJECT_STATUS.md`.
- Scope: only two authenticated GETs under `/api/v1/internal-category-proposals`; existing proposal service and DB data unchanged. Response returns `PROPOSED_UNVERIFIED`, no caching, paginated, service-level MANAGE_CATALOG. No actual approval/checkout price/stock.
- Latest implementation commit prior to checkpoint: `269780dca531cbbe8e283936ba3c681d93aedf4e`.
- Tests local: NOT RUN (no local checkout). Exact PR-head Verify Java25/Postgres16/contract required and not yet completed. Physical/merchant staging: NOT RUN.
- Dependencies: backend #238 and mobile #346 separate search PRs; category endpoints do not depend on their runtime changes.
- Next 1: create issue-linked PR, capture head SHA.
- Next 2: watch exact-head CI; fix any failures.
- Next 3: squash-merge only after SUCCESS and conflict/security review; keep feature flag OFF.
