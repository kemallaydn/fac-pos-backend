# POS-ARCH-003 B1.8b | Admin-only BLOCKED price-review readiness

## STARTED 2026-12-02 (GitHub connected editor)
- Backend repo `kemallaydn/fac-pos-backend`; branch `feat/pos-arch-003-b18b-price-review-readiness`, verified baseline main `5b59c31f5b75a65f52833eaa52aee346307049eb`. Mobile main `2db95f60b0c16c23dc8d93ef01e3fc0e9e5d7cf6`. Open PRs both repos 0 on start.
- Scoped [issue #195](https://github.com/kemallaydn/fac-pos-backend/issues/195), parent backend epic #178 and mobile epic #327 both OPEN.
- Previous B1.8a [PR #194](https://github.com/kemallaydn/fac-pos-backend/pull/194) CI SUCCESS merged `5b59c31f5b75a65f52833eaa52aee346307049eb`. Followed AGENTS.md, AI_HANDOFF.md, dated/stale SESSION_STATE, session protocol, latest B1.8a session, accepted multi-source ADR, B1.8a contract, services, security routes, OpenAPI exact contract and PostgreSQL/JWT test patterns.
- Objective: a separately default-OFF authenticated **GET-only** admin readiness surface (no new writes) comparing existing immutable PROPOSED snapshot against active scoped DRAFT, emitting explicit **BLOCKED** reasons for missing independent currency/unit/tax/rounding/validity approvals; no ability to mark a review APPROVED.
- Will add read-only conditional service/controller, Spring Security GET rule, versioned OpenAPI, exact-path reflection & default-OFF tests, unit + real JWT/PostgreSQL16 tests.
- Not authorized: approved tax/currency/unit policies, publish/effective prices, Kasa/quote, stock, EXTERNAL/HYBRID, PSP/TMS/fiscal, production feature activation, live payments, device proof. No actual approval registry exists. **No CI has run for this branch yet.**
- First action: implement code and tests on isolated branch; exact-head Java25/Postgres workflow green before any squash merge.

## CHECKPOINTS
- START only. Add source commit/checkpoint and final CI evidence before completion.

### 2026-12-02 | SOURCE CHECKPOINT (CI NOT RUN)
- Added `pricing/service/InternalPriceReviewReadinessService` and `pricing/controller/InternalPriceReviewReadinessController`: current auth before scoped reads, `BLOCKED` only, five unavoidable missing approval reasons + stale snapshot and proposed validity window diagnostics.
- Added unit mock, real signed JWT/MockMvc/PostgreSQL16 integration, OpenAPI v1 route/schema/reflection, default-off Spring context and production profile disabled-gate tests. No table migration and no permission to publish or calculate price.
- Source-only without local JVM execution. Next: open scoped PR for #195, check same-head full Java25/PostgreSQL CI, repair any failures before merge.

## END / PAUSE
- PENDING (must update if stopped).
