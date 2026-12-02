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
