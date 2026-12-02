# POS-ARCH-003 B1.8e.1 | Encrypted evidence vault, issuer not verified

## STARTED 2026-12-02 | Connected GitHub editor
- Backend `kemallaydn/fac-pos-backend`; branch `feat/pos-arch-003-b18e1-encrypted-evidence-vault` from live backend main `73945e66ebf8da3fb10c9f3a7cdd3b7eb6015e31`. Mobile main `2db95f60b0c16c23dc8d93ef01e3fc0e9e5d7cf6`. Both repo open PR count 0 at start.
- Issue [#201](https://github.com/kemallaydn/fac-pos-backend/issues/201), partial backend epic #178 / mobile epic #327 (both remain OPEN). Prior B1.8d [PR #200](https://github.com/kemallaydn/fac-pos-backend/pull/200) merged `73945e66ebf8da3fb10c9f3a7cdd3b7eb6015e31`, 112/112 unit and 635/635 full Postgres CI PASS.
- Read AGENTS.md, AI_HANDOFF.md, STALE 2026-11-28 SESSION_STATE, session protocol, newest B1.8d session and contract, V37/V38/V39/V40, source-owner/role guards, existing AES GCM ProviderReferenceCipher and private JDBC repository, production migrator test, and mobile architecture boundaries.
- Deliver separately default-OFF server-only V41 AES-256-GCM encrypted evidence blob vault, maximum 2 MiB, random nonce, strict claim/store AAD, key version, trusted submitter-only store, independent OWNER-only digest verification via existing V40. Append-only audit, no web/mobile/public document endpoint.
- Never claim verified source/issuer/legal truth, approved policy, price or tax; existing B1.8b BLOCKED persists. No production activation, real customer evidence, staging/provider/PSP/fiscal/device tests.
- Local Maven not run in connected GitHub editor. Gate exact PR-head Java25/PostgreSQL16 CI before any squash merge.
- First step: implement schema, crypto, repository, service, tests.

## CHECKPOINT
START file committed before source changes.

### SOURCE CHECKPOINT — 2026-12-02, CI NOT RUN
- Code commit `47cb1f01cdb9bfafc91b19811ffd27165344fbc1`: V41, cryptography, scoped JDBC encrypted repository and default-OFF service.
- Unit commit `e507adf36d2c36da9d7a14c850373d6380a95c41`: keys, nonce, AAD, tamper, buffers, permissions.
- Integration commit `75a19485e5c10acf66988bfb4dd826fb9dd5144c`: PostgreSQL V41, owner reviewer, stored bytes, tamper, duplicate, audit rollback and BLOCKED.
- Config/docs/production role gates follow in next commit. Open PR and verify exact-head Java25/Postgres CI before any merge.

## END / PAUSE
PENDING exact-head CI and PR result.
