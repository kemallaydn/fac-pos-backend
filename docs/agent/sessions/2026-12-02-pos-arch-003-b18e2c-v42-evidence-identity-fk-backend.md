# POS-ARCH-003 B1.8e.2c | V42 full claim metadata DB foreign keys

## STARTED 2026-12-02 | Connected GitHub editor
- Backend `kemallaydn/fac-pos-backend`, branch `fix/pos-arch-003-b18e2c-v42-evidence-identity-fk` from verified backend `main` `1e29267148b95c8e4f4286ca55f78209baaca2cc`. Mobile `main` `2db95f60b0c16c23dc8d93ef01e3fc0e9e5d7cf6`. Open PR count backend/mobile = 0/0 at start.
- Scoped [backend issue #208](https://github.com/kemallaydn/fac-pos-backend/issues/208) partial backend epic #178/mobile epic #327, external issuer authority [#207](https://github.com/kemallaydn/fac-pos-backend/issues/207) OPEN. Last merged PR #206 662/662 full PostgreSQL16 and 112/112 unit PASS, merge `1e29267148b95c8e4f4286ca55f78209baaca2cc`.
- Reviewed root AGENTS.md, AI_HANDOFF.md, 2026-11-28 STALE SESSION_STATE.md, docs/agent/SESSION_PROTOCOL.md and SESSION_TEMPLATE.md, current project status/implementation plan, POS-ARCH-003 ADR, prior session #205, V39/V40/V41 SQL and service + Testcontainers test patterns. GitHub live truth supersedes dated snapshot.
- Safety observation: V40 and V41 child rows currently FK V39 by scoped claim UUID only, while repeating fingerprints, submitter and draft version. A malicious/direct SQL writer may insert inconsistent duplicated metadata. Implement Flyway V42 composite **validated** identity FKs without rewriting existing data.
- Boundary: do not change crypto, evidence status, approved policy, price, stock, quote, Kasa/mobile/provider, HTTP, production switch or official issuer key provenance. No real source authority exists. B1.8b readiness remains BLOCKED.
- Local Maven unavailable with connector-only editing; acceptance full exact-head Java25/PostgreSQL16 CI SUCCESS and expected-head squash, no approval from hash matching. Original V39/V40/V41 production-disabled scope preserved.

## CHECKPOINT
- START committed before V42 and PostgreSQL integration tests.

### SOURCE CHECKPOINT 2026-12-02 | CI NOT RUN
- Commit `2c257833da294bc36f3c63819c65fe1646f9f521`: V42 adds two parent V39 UNIQUE constraints and validated V40/V41 scoped composite FKs. Historical bad child rows cause migration failure, no silent corrections.
- Commit `2098494072a5ceb5637574a7427f64360139a2cf`: two PostgreSQL16 integration tests for forged child SHA/actor/version inserts and V39/child metadata updates; production migration gate version 42 and both convalidated foreign keys. Existing success/owner audit/BLOCKED tests remain in suite. No local Java/Postgres execution via GitHub-only editor.
- Docs/plan/status updated. Next open scoped PR and require exact current PR-head full Java25/PostgreSQL16 CI SUCCESS, then expected-head squash, close #208 only; #207/#178/#327 remain OPEN.

## END / PAUSE
PENDING source/CI outcome.
