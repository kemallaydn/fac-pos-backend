# POS-ARCH-003 B1 | Store stock count proposals (source-only)

Date: 2026-12-05 | State: STARTED
Repo: kemallaydn/fac-pos-backend
Branch: feat/pos-arch-003-store-stock-count-proposals-20261205
Baseline backend main: 5fb08ba7b973ebf76e0a02704573e84f4b9e2fd9
Partner mobile main: d39ecaa2237d8aa92550a54e3e55f35bd533886f
Epic: https://github.com/kemallaydn/fac-pos-backend/issues/178 (PARTIAL; keep open)

## Scope
A default-OFF, store-scoped **PROPOSED_UNVERIFIED** physical-count observation linked to one active INTERNAL product and one explicit merchant-owned unverified unit proposal. Append-only, bounded nonnegative exact integer atoms, authorized manager-only service, tenant/store FKs, audit trail, bounded store listing. No live inventory balance, stock reservations, approved unit, price, quote, checkout, PSP, fiscal, external provider, or HTTP controller. No automatic source switching.

## START
- Prior backend PR #221 merged to main; exact-head Java/PostgreSQL CI green. No open backend or mobile PR at baseline.
- New store observation table requires additive Flyway V47; no destructive migration or production flag activation.
- Files planned: V47 migration, JPA entity and repository, service and unit/integration tests; this session record.
- CI: local tests NOT RUN; require exact PR head Java25/PostgreSQL Testcontainers SUCCESS before squash. Physical device, legal units and provider/staging gates NOT RUN.
- Next: implement entity/service and tests, inspect PR diff, verify exact-head CI before merge.

## IN_PROGRESS | Source checkpoint

- V47 PostgreSQL migration and store-scoped FK/index constraints committed.
- New immutable JPA proposal entity and store-filtered repository added.
- Default-OFF admin-only proposal/read/list application service, with per-row scope validation and audit.
- Mockito unit tests and PostgreSQL Testcontainers integration tests for tenant/store, FK, quantity bounds and audit.
- Canonical POS-ARCH-003 architecture note updated; no provider SDK, HTTP endpoint or sale/stock authority.
- Local Maven/PostgreSQL tests NOT RUN. PR exact-head CI still required before squash. Backend epic #178 OPEN.
