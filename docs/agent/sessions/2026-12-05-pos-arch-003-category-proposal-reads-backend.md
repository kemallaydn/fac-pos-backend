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
