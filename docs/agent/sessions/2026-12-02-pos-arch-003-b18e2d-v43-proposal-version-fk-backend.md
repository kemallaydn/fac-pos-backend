# POS-ARCH-003 B1.8e.2d | V43 V39 evidence → V38 proposal version identity

## STARTED 2026-12-02 | Connected GitHub editor
- Backend `kemallaydn/fac-pos-backend`; branch `fix/pos-arch-003-b18e2d-v43-proposal-version-fk` from verified `main` `1df192525ed056488e1ad5b6cfa73bbe1e4bb739`. Mobile `main` `2db95f60b0c16c23dc8d93ef01e3fc0e9e5d7cf6`. Backend/mobile OPEN PR counts 0/0. Backend main [CI #46911523835](https://github.com/kemallaydn/fac-pos-backend/actions/runs/46911523835) SUCCESS.
- Scoped issue [#210](https://github.com/kemallaydn/fac-pos-backend/issues/210). Parent backend epic #178/mobile epic #327 remain OPEN; real-world official issuer/legal policy blocker [#207](https://github.com/kemallaydn/fac-pos-backend/issues/207) remains OPEN. Prior V42 [PR #209](https://github.com/kemallaydn/fac-pos-backend/pull/209) exact-head Java25 and 664/664 PostgreSQL16 PASS, merged `1df192525ed056488e1ad5b6cfa73bbe1e4bb739`.
- Reviewed AGENTS.md, AI_HANDOFF.md, stale SESSION_STATE.md, SESSION_PROTOCOL.md, latest B1.8e.2c session, V38/V39/V42 SQL, InternalPriceReviewProposal, InternalPriceDraft CAS, InternalPricePolicyEvidenceService and PostgreSQL16 test patterns.
- **Observed actual gap:** V39 references V38 by tenant/store/proposal UUID but its duplicated `draft_version` is not part of the DB FK. A direct SQL writer can forge version while retaining old FK scope, and V42 then preserves the forged V39 value. V43 must validate exact V39 draftVersion == V38 immutable proposal draftVersion.
- Scope V43 new composite UNIQUE on V38 and validated FK to V39; tests reject forged V39 insert/update & historical V38 version modification; old current V37 draft may legitimately CAS-revise independently. Production max Flyway 43/FK convalidated check. No new HTTP/mobile/feature flags/provider, real issuer identity/legality, price approval, inventory, quote or fiscal authority; B1.8b stays BLOCKED.
- GitHub-only editor: no local Maven; exact PR HEAD Java25/PostgreSQL16 workflow SUCCESS required before expected-head squash. Issue #210 only closes on tested merge.

## CHECKPOINT
START file committed before code.

### SOURCE CHECKPOINT — 2026-12-02, NOT TESTED LOCALLY
- `15d1fd2d7fbc98e35897951f392a500b8bccc363`: Flyway V43 new V38 version reference key + V39 exact scoped version FK, historical validated, no rewrite and no current V37 CAS constraint.
- `d20e3b9c4d4cf10fe24a95f7658f642d75fdf6d9`: real PostgreSQL16 test for forged V39 version, immutability of existing V38/V39 historical version, unchanged mutable V37 draft CAS; production migrator version 43 and validated FK test.
- Plan/status/contract and source checkpoint committed. No local Maven. Next: open PR, exact-head full Java25/PostgreSQL16 CI SUCCESS required before expected-head squash; close scoped #210 only, leave #207, backend #178, mobile #327 OPEN.

## END / PAUSE
PENDING source and CI evidence.
