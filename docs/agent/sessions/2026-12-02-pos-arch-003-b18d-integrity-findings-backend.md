# POS-ARCH-003 B1.8d | Independent digest integrity finding, not a price or legal approval

## STARTED 2026-12-02 | Connected GitHub editor
- Repo `kemallaydn/fac-pos-backend`; branch `feat/pos-arch-003-b18d-integrity-findings` from verified backend `main` `50b4b745fa781737e9363d69c94358aa40d15a02`. Mobile `main` `2db95f60b0c16c23dc8d93ef01e3fc0e9e5d7cf6`. Both repos open PR count 0 at start.
- Scoped issue [#199](https://github.com/kemallaydn/fac-pos-backend/issues/199); partial backend epic #178, mobile epic #327; both epics OPEN.
- B1.8c [PR #198](https://github.com/kemallaydn/fac-pos-backend/pull/198) exact-head Java25/Postgres16 618/618 PASS merged at `50b4b745fa781737e9363d69c94358aa40d15a02`. Verified live GitHub PR/main, read AGENTS.md, AI_HANDOFF.md, STALE 2026-11-28 SESSION_STATE, agent SESSION_PROTOCOL, latest B1.8c session/contract, V39 claim entity/service and V38 review, B1.8b BLOCKED readiness, RolePermissionPolicy/PosAuthorizationService, production DB migrator/gate tests, and mobile source ADR/AI handoff.
- Goal: V40 append-only OWNER-only independent **SHA-256 BYTES INTEGRITY** finding (not real source/issuer verification). Self-review denied. Source-only internal service, separately default-OFF/prod OFF, computes ephemeral bounded evidence SHA-256 from bytes, logs/persists only fingerprints. Two outcomes only MATCHED_UNVERIFIED or MISMATCH, state INTEGRITY_ONLY. No approved policy, document truth or Kasa authorization.
- Not authorized: new HTTP/mobile, changes to B1.8b BLOCKED behavior, tax/price/legal approvals, live quote, stock, provider, production flags, PSP/TMS/fiscal, external file store, actual uploaded customer data, hardware/device tests. No Maven locally in GitHub-only editor.
- First next: implement V40 entity/repository/service/pure digest with unit & PostgreSQL16 tests, exact-head CI before squash.

## CHECKPOINTS
- START checkpoint committed before substantial code.

## END / PAUSE
- TBD, record actual CI and merge outcome when available.
