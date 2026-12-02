# POS-ARCH-003 B1.9b | Explicit rational conversion candidates

State: STARTED (2026-12-02 UTC)
Issue: #214; predecessor PR #213 merged at a5a24643c71d4d761fb90c6a2c022291d8271b3c
Branch: feat/pos-arch-003-b19b-rational-unit-candidates; base main: a5a24643c71d4d761fb90c6a2c022291d8271b3c
Agent: connected GitHub editor

Scope: unverified, merchant-scoped unit conversion candidate ledger; exact positive integer ratios, role check, relational FKs, audit, source-only default OFF; no HTTP, no checkout, no inferred KG/G, no price/stock/financial authority.
Current backend main push CI 46963987109 in progress at session start. PR #213 exact-head verify success.
Tests: NOT RUN at START.
Next: implement and inspect source; open PR; exact-head Java25/PostgreSQL CI before any merge.

## IN_PROGRESS | first source checkpoint
Created V45, exact ratio BigInteger model, candidate entity/repository/service, inverse canonical ordering, separate default/production-off settings, source tests, production role read-only migration test. No physical device, pricing or payment tests. No local Java/Maven run; waiting CI after PR.

## PAUSED_CI | PR #215 checkpoint 2026-12-02 UTC
PR: https://github.com/kemallaydn/fac-pos-backend/pull/215
Changes: V45 immutable conversion candidate table, Java entity/repository/service, exact reduced rational math, default and production flag OFF, unit and PostgreSQL16 integration tests, migration/production read-only gates.
Latest reviewed source commit: dc84e4d5459f8b7843c39f976e4c60025a4fd557.
CI exact-head run: https://github.com/kemallaydn/fac-pos-backend/actions/runs/46964423766 QUEUED at checkpoint. Earlier PR head CI cancelled by concurrency.
Main baseline: a5a24643c71d4d761fb90c6a2c022291d8271b3c (B1.9a), main push CI 46963987109 IN_PROGRESS.
Local Java/Maven: NOT RUN. Device/provider/legal: NOT RUN. Production remains OFF, no HTTP/price/stock/payments. Cross-edge path/cycle conflict and full graph admission remain unimplemented; keep issue #214 OPEN.
NEXT: 1) CI inspect and repair source at exact head if failing 2) evaluate multi-edge graph consistency and concurrency policy before scoped acceptance 3) merge only exact-head green + no conflict + verified semantics; do not claim business approval.
