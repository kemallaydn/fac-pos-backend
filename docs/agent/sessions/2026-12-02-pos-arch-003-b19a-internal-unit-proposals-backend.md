# POS-ARCH-003 B1.9a | Merchant-scoped unverified unit definition proposals

## STARTED 2026-12-02 | GitHub connected editor
- Backend `kemallaydn/fac-pos-backend` on branch `feat/pos-arch-003-b19a-internal-unit-proposals`, verified base `main` `85f57256c0380d9b28c0693314aeec1f1cad5036`. Mobile main `2db95f60b0c16c23dc8d93ef01e3fc0e9e5d7cf6`; both repos open PR 0/0 at start.
- Scoped [issue #212](https://github.com/kemallaydn/fac-pos-backend/issues/212), parent backend epic #178 and mobile epic #327 OPEN; unverified issuer / legal price blocker #207 OPEN.
- V43 [PR #211](https://github.com/kemallaydn/fac-pos-backend/pull/211) SHA locked merged to base, Java25 unit 112/112 and complete Postgres16 665/665 PASS. Backend main postmerge [workflow #46916180639](https://github.com/kemallaydn/fac-pos-backend/actions/runs/46916180639) in progress at initial check.
- Read AGENTS.md, AI_HANDOFF.md, stale SESSION_STATE.md, agent SESSION_PROTOCOL/TEMPLATE, README/CONTEXT/ARCHITECTURE/BUSINESS_RULES/API_CONTRACTS, IMPLEMENTATION_PLAN/PROJECT_STATUS, canonical POS-ARCH-003 ADR, V1/V36 schema, InternalCatalogMasterService and test fixture, PosAuthorizationService/RolePermissionPolicy/PosAuditService, proposed unit math, default + production config, production migrator test, mobile main/PR status.
- Scope: V44 append-only merchant-wide unit proposal ledger with code, dimension COUNT/MASS/VOLUME, 0..6 proposed fractional digits, origin store, independent proposer membership FK, state only PROPOSED_UNVERIFIED. Default OFF / production hard OFF server-internal OWNER/MANAGER MANAGE_CATALOG source service + tenant-safe read/list, audited insert; no HTTP/mobile. No independently verified unit mapping or physical conversion yet; unit code or precision is not official/approved.
- Exclusions: no guessed KG/G/L/mL/EA conversion, no price/tax/quote/stock/weight-barcode/product assignment, no actual sale, PSP/TMS/fiscal, no production admission, no external issuer/tax approvals.
- Tests needed: unit + Java25/Postgres16 real migration constraints, tenant/actor scope, duplicate, auth denial, audit rollback, production migrator V44/runtime denied INSERT/disabled bean, readiness BLOCKED remains unaffected.
- GitHub-only editor, local Maven NOT RUN. Exact PR-head Java25/PostgreSQL16 SUCCESS required before SHA-locked squash. This scoped issue may close on success, parent epics stay OPEN.

## CHECKPOINT
START committed before implementation.

### SOURCE CHECKPOINT — 2026-12-02 (local tests NOT RUN)
- `c38bb782d7d53e06752b331aec82564907cc57f5`: V44 exact tenant/store/actor DB constraints, fixed proposed status, Java JPA entity, scoped repository and default-OFF source service.
- `4a15326d0a5e2d0969fe53feaf356b9a55184aa3`: pure unit/Mockito and PostgreSQL16 Testcontainers coverage of proposed EA/KG/L, roles, scoped read/list, precision, unique/tenant FK and audit rollback.
- Final source patch separated a foreign MANAGER read from the auditor denied-role check; added production OFF flag, Flyway V44 migration/no runtime INSERT and Spring default-off context test. Contract/plan/status updated.
- No local Maven; require exact current PR HEAD Java25 + full PostgreSQL16 workflow SUCCESS before SHA-locked squash. #212 only closes after acceptance. Parent backend #178/mobile #327 and external #207 OPEN.

## END / PAUSE
PENDING CI/PR merge evidence.
