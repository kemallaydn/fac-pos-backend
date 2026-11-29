# LEG-141 | Original actor bound idempotency replay | START

| Field | Verified |
| --- | --- |
| Agent/tool | ChatGPT connected GitHub source connector |
| State | STARTED |
| UTC | 2026-11-29T13:10:30.675Z |
| Repo / branch | kemallaydn/fac-pos-backend / security/leg-141-original-actor-replay |
| Backend main at start | 7fae1c536e3608c17cad010be017b632b5120d41 |
| Mobile main at start | f0223ff9da5611429126f6cc695df5799413e7b7 |
| Open PRs | Backend 0 / Mobile 0 (verified before branch) |
| Issue | https://github.com/kemallaydn/fac-pos-backend/issues/145 (LEG-141; keep OPEN for full financial/provider acceptance) |
| Frozen source | read-only kemallaydn/mobile-sales-new@6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/TransactionService.js |
| Resumed from | Backend #170 merged main 7fae1c53; Mobile #217 merged main f0223ff9 |
| Required reading | AGENTS.md -> AI_HANDOFF.md -> SESSION_STATE.md -> docs/agent/SESSION_PROTOCOL.md -> docs/SALE_IDEMPOTENCY_V1.md -> live GitHub |

## OBSERVED legacy and verified new state

- Pinned `TransactionService.js` constructs `beginTransaction` as a POST with `paymentStatus:1`, a runtime date, requestHeader, and `transaction.header/discount/sale/payment`; no visible stable UUID or idempotency rejection, and the file has dynamically switched base URLs and unrelated daily closure logging. Never copy live URL, legacy auth or raw request/response.
- Current FAC POS already has Flyway V8 merchant-scoped UNIQUE `(merchant_id,client_transaction_id)`, single-winner `ON CONFLICT DO NOTHING`, composite merchant/store/terminal FK, retained immutable original `created_by_user_id`, canonical SHA256 digest; `SaleIdempotencyService.reserve` is internal, default OFF, authenticated/active-terminal scoped, and returns a duplicate reservation only if stored store, terminal, digest match. Database and service have race/duplicate tests.
- **Detected narrow gap**: replay check currently does not compare persisted `created_by_user_id` to the reauthenticated POS actor returned by `requireActiveTerminalForSale`. Thus another currently authorized cashier at the same store/terminal might replay a guessed/reused identifier and matching canonical digest; no takeover should be inferred from authorization to operate at a store.

## Proposed narrow change

- Preserve the existing unique index, conflict SQL and internal endpoint absence; fail closed for cross-actor replay **without exposing owner**. Compare persisted original actor to current authorized user on **every** reserve return; optionally validate returned merchant/client UUID and RESERVED state so corrupted or inconsistent row is never treated as success.
- Add source-only security regression tests: same original actor exact duplicate returns stable reservation; different actor with same UUID/store/terminal/digest yields uniform `SaleIdempotencyConflictException`; no additional key overwrite; missing or unexpected row identity/state fails closed; current unauthorized/disabled/default-off/foreign store/terminal remain blocked. Extend PostgreSQL repository integration to confirm duplicate insert with another author never overwrites first actor or digest.
- No new endpoint, backend/mobile DTO change, schema migration, operator role grant, PSP/TMS/fiscal API call, payment/refund initiation, automatic retry or provider fixture. Alternative actor takeover/reconciliation requires approved separate workflow. Keep LEG #145 issue OPEN after partial source proof.
- Update backend matrix LEG-141 N→P **only** for original-actor internal reservation guard, PROJECT_STATUS, IMPLEMENTATION_PLAN and docs/SALE_IDEMPOTENCY_V1.md; cross-repo canonical Mobile matrix needs a separate docs sync after merge.
- Current local Java/Maven/Postgres tests NOT RUN through connected GitHub source connector; require **exact current HEAD FAC POS Backend Verify** complete SUCCESS (Java25 Maven and PostgreSQL16 Testcontainers) and mergeable before squash.

## NEXT

1. Commit this unique session START record now, before code.
2. Change only internal reserve guard + tests/docs, open Refs #145 PR.
3. Review exact-head CI, repair red, merge squash only green; persist checkpoint and keep issue open.

## CHECKPOINT | 2026-11-29T13:11:51.216Z | IN_PROGRESS, source ready before PR

- `src/main/java/com/fac/pos/sales/service/SaleIdempotencyService.java` checks original authorized actor (first `created_by_user_id`) on every reserve response, in addition to persisted merchant/client UUID/store/terminal/digest, nonnull ID and RESERVED state. All scope discrepancies become generic conflict, no owner or fingerprint exposure.
- `src/test/java/com/fac/pos/sales/service/SaleIdempotencyServiceTest.java`: same first-author exact replay unchanged; different authorized actor at same store/terminal/digest -> generic conflict; mismatched stored owner/merchant/transaction/RESERVED/null ID -> fail closed; newly inserted wrong actor rejected.
- `src/test/java/com/fac/pos/sales/SaleIdempotencyRepositoryIntegrationTest.java`: second genuine POS user same merchant/store/terminal/client UUID cannot overwrite original row actor/digest; PostgreSQL16 `ON CONFLICT DO NOTHING` unchanged.
- `docs/LEG_141_ORIGINAL_ACTOR_IDEMPOTENCY.md` source characterization, append-only `docs/SALE_IDEMPOTENCY_V1.md`, PROJECT_STATUS, IMPLEMENTATION_PLAN, backend LEG-141 N→P partial source matrix committed. Last source/docs commit `7371cd467ef494c7286a4f8d5cab7f05de048d62`.
- No changed endpoint, SQL/Flyway, feature flag, default-off reservation posture, native/Android, PSP/TMS/fiscal or financial transaction call. Local Java/Maven/Postgres NOT RUN via connected GitHub; exact current PR HEAD required FAC POS Backend Verify Java25/Postgres16 complete SUCCESS, plus mergeable.
- NEXT: open `Refs #145` PR, inspect changed file paths and CI, fix any red on same branch; merge only success and keep backend LEG issue #145 OPEN. Canonical Mobile matrix still N until separate docs-only sync after backend merge.
