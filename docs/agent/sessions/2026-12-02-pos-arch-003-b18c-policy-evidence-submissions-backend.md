# POS-ARCH-003 B1.8c | Unverified price policy evidence submissions

## STARTED 2026-12-02 | GitHub connector
- Backend `kemallaydn/fac-pos-backend`, isolated branch `feat/pos-arch-003-b18c-policy-evidence-submissions` at current verified backend main `1e9555902a24801b966ae8853790190d4ad21673`; mobile `main` `2db95f60b0c16c23dc8d93ef01e3fc0e9e5d7cf6`. Zero open PR in both at start.
- [Scoped backend #197](https://github.com/kemallaydn/fac-pos-backend/issues/197) under backend epic #178, mobile epic #327; both epics remain OPEN. Previous B1.8b #196 merged with 607/607 full Java25/Postgres PASS.
- Entry: read repo AGENTS.md, AI_HANDOFF.md, 2026-11-28 STALE SESSION_STATE.md, docs/agent/SESSION_PROTOCOL.md, latest B1.8b session, accepted source policy ADR, B1.8b contract, V38 PROPOSED entity, B1.8b BLOCKED readiness service, prior price PostgreSQL and production gate test patterns.
- Goal: V39 scoped immutable **SUBMITTED_UNVERIFIED** policy evidence fingerprint claims and audit, separate default-OFF backend source-only service. Exactly five evidence categories; no raw documents, URLs, PII, receipts, policy approvals or verification claims.
- Explicitly NOT modifying B1.8b readiness (must remain BLOCKED), price publication, HTTP/mobile, Kasa, source routing, quantity, stock, provider, PSP/fiscal, production enablement, actual real money or device test.
- Local Java/Maven NOT RUN via GitHub connector. Must run exact PR HEAD full Java25/PostgreSQL16 CI and verified SHA merge before issue #197 can close.

## CHECKPOINTS
- START: branch and session file created before implementation. Next: V39/entity/repository/service/tests.

### 2026-12-02 | SOURCE CHECKPOINT: code authored, CI NOT RUN
- Commit `165d894f74ee9ed4174749cfd29c835074b8f490`: Flyway V39 and immutable claim entity/repository; source-only separately OFF service, authenticated scope before reads, exact current V38/V37 version/amount/currency/scale comparison and audit on same transaction.
- Commit `e96bf56f92d32e9af15ed48906b5d667d04cd157`: unit and PostgreSQL16 Testcontainers checks, category/state/claim digest FK constraints, duplicate, role/tenant denial, stale review, audit rollback and B1.8b always BLOCKED despite all five claims.
- Updated default-OFF and production migration/role evidence gates, plan/status and contract. No changes to OpenAPI, HTTP, mobile, Kasa/checkout or actual legal approved pricing.
- No local Maven; next open PR and inspect exact-head CI, fix before merge.

## END / PAUSE
- TBD when merge/CI outcome is known.
