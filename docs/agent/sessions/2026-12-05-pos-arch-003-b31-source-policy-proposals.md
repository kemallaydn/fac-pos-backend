# POS-ARCH-003 B3.1 | Store-capability source policy proposals

As-of 2026-12-05 (UTC). State: STARTED. GitHub-linked ChatGPT agent.

Backend: kemallaydn/fac-pos-backend | branch: feat/pos-arch-003-source-policy-proposals-b31-20261205 | base main: ad712dbc36949a00f4e6d5e1b9dd02cafd1bbb11
Mobile counterpart main: d39ecaa2237d8aa92550a54e3e55f35bd533886f
Backend epic #178 and mobile epic #327: both OPEN (partial slice).

## Goal
Introduce durable, append-only, **PROPOSED_UNVERIFIED** store+capability policy candidates. The only legal source owner choices are INTERNAL or EXTERNAL + opaque approved-format provider identifier (not credentials); merchant-facing HYBRID is per-capability combinations, NOT a third writer. Enforce OWNER-only proposal authorization, merchant/store constrained relations, version/interval uniqueness and validity, audit, bounded store listing and scoped read. Default-OFF service, NO HTTP route and NO runtime routing or financial authority.

## Start truth
- Backend main ad712dbc36949a00f4e6d5e1b9dd02cafd1bbb11; #223 previously squash-merged after exact-head 719/719 tests; its post-merge main CI run #47522244645 was in progress at last inspection (not claimed green).
- Mobile main d39ecaa2237d8aa92550a54e3e55f35bd533886f; no open backend or mobile PR at start.
- B3 SourcePolicy code and tables absent; ADR defines capability ownership by store, no silent fallback, policy revision, effective times, explicitly approved source changes.
- Plan: V49 additive migration, immutable entity and repository, default-OFF owner-only service, unit and PostgreSQL integration tests, production boundary checks and docs. Live routing, external SDK, price, stock, payments and fiscal systems remain strictly unchanged.
- Local test NOT RUN. Exact-head Java25 + PostgreSQL16 CI SUCCESS required before merge. No migration/deployment to production or device/provider acceptance.

## Implementation checkpoint | PAUSED_CI pending exact PR head

- New V49 `pos_source_policy_proposals` constraints merchant/store/actor, capability, source type/provider key, revision, effective interval and status.
- New immutable `SourcePolicyProposal`, merchant/store-filtered Spring Data repository and separately default-OFF `SourcePolicyProposalService`. Only OWNER, verified via existing MANAGE_CATALOG authorization, can create/read/list. Audit in same transaction. Existing financial/provider routing untouched.
- Added Mockito unit and PostgreSQL Testcontainers integration tests for invalid providers/version/times, same-store duplicate revision, cross-tenant/store DML and reads, role denials and audit.
- Added production OFF override, runtime no INSERT/UPDATE assertions and V49 Flyway boundary check. Updated project status and ADR.
- Local tests NOT RUN, external credentials/price/stock/device acceptance NOT RUN. Require exact PR-head Java25/PostgreSQL CI before any squash. Remain partial backend #178/mobile #327.

## CI repair checkpoint (2026-12-05)

- First exact-head CI #47522516911 at `10f2f24bbf15f5f385d59c1deae0ffdd2ebc4d6b`: Java 25 compile and pure unit tests PASS; full Maven/PostgreSQL suite **FAILED** (728 tests, 1 failure, 0 errors). The sole error was test-only: `SourcePolicyProposalIntegrationTest.v49DirectSqlRejectsForeignStoreUnsafeSourceVersionAndStatus` used `Instant` directly in `JdbcTemplate.update`; PostgreSQL JDBC required a typed temporal argument. All five `SourcePolicyProposalServiceTest` and other integration cases passed.
- Replaced direct SQL test parameters with `java.sql.Timestamp.from(...)` in commit `a10279eed62ff4dbc8ee5f764870591428b5d0f7`. No business migration, entity, policy or production logic changed.
- State PAUSED_CI: require successful exact **new PR HEAD** Java25 + all PostgreSQL16 Testcontainers tests, then conflict-free squash. No financial/provider enablement.
