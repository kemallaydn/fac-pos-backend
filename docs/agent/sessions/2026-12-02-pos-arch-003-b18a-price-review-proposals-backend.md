# POS-ARCH-003 B1.8a | Immutable unapproved price review proposals

## STARTED 2026-12-02 | GitHub connected editor
- Repo `kemallaydn/fac-pos-backend`, branch `feat/pos-arch-003-b18a-price-review-proposal` from verified backend main `89ade220e70b9afaa677267427afc6945142bdbc`; mobile main `2db95f60b0c16c23dc8d93ef01e3fc0e9e5d7cf6`. Both repo open PR lists: zero at start.
- Issue [#193](https://github.com/kemallaydn/fac-pos-backend/issues/193), partial backend epic #178. Mobile epic #327 remains OPEN. Resumed after backend B1.7 PR #192 and mobile M4 PR #335 merged with exact HEAD CI success.
- Read AGENTS.md, AI_HANDOFF.md, SESSION_STATE.md (STALE 2026-11-28 snapshot), agent SESSION_PROTOCOL, latest B1.7 session, accepted POS-ARCH-003 ADR, V37, existing pricing service, price integer and rounding **proposed** model, production migrator test, authorization/audit patterns.
- Scope: Flyway V38 + append-only `PROPOSED` price review snapshot, admin-only, source-internal default-OFF service with explicit draft version, currency, unit/tax/rounding/validity **unapproved** metadata, matching audit and PostgreSQL tests.
- No HTTP, mobile, approved tax or sale price, publication, stock, quote, PSP/TMS/fiscal, EXTERNAL/HYBRID, production switch or real device tests. Local Maven NOT RUN via connector; exact PR HEAD Java25/PostgreSQL workflow must succeed before merge.

## CHECKPOINTS
- START: branch created; no previous uncommitted checkout in GitHub-only editor; current PR-head CI not yet applicable. First next action: author V38, entity/repository/service and tests.

### 2026-12-02 | SOURCE CHECKPOINT (CI NOT RUN)
- Commit `67fcce52ab6db94497e310479ded02b2289110ad` added Flyway V38, immutable PROPOSED entity, scoped repository and separate default-OFF transactional service; no public routes.
- Added direct service and PostgreSQL16 Testcontainers checks, production migrator V38/INSERT fence, disabled-by-default context, documentation/plan/status.
- No Maven/JUnit run locally. Next: open scoped PR #193, verify exact-head full Java25/PostgreSQL CI, repair failures before any main merge.

## END / PAUSE
- TBD: replace after exact-head CI and PR decision.
