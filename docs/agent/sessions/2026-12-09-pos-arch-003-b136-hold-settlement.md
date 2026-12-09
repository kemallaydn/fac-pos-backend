# POS-ARCH-003 B1.36 | Candidate PostgreSQL hold settlement fence

State: STARTED
UTC start: 2026-12-09T14:43:45.816Z
Agent: ChatGPT / connected GitHub tools; no local clone.
Repo: kemallaydn/fac-pos-backend
Branch: feat/pos-arch-003-b136-candidate-hold-settlement-20261209
Live base main: 00b261e56d70e02b02ea54f4801ea88211d45a8b
Latest stock PR #263 merged source-only with full PR-head CI #48321847228 SUCCESS. Its **main push CI #48324407709 FAILED** due two identical request+hold requests racing against PostgreSQL's hold_id unique index. A fix and 24-pair stress test are in backend open PR #262 at head 3cbf3830baaa2d31622fee4a6b373d22a29cd585; full exact-head backend run #48326671547 IN PROGRESS as of start. Mobile PR #371 exact-head JS+Source Contracts SUCCESS but still OPEN awaiting backend #262. Do not claim fix merged.
Primary issue #178 https://github.com/kemallaydn/fac-pos-backend/issues/178. External legal price/stock/unit/issuer blocker #207 OPEN; mobile #327 OPEN.

## Source and narrow objective
- V56 has only candidate `SIMULATION_ONLY_UNVERIFIED` scoped balance rows and uniquely indexed immutable admission receipts. A provisional hold can be created under PostgreSQL row locking, but **no durable per-hold partial RELEASE/FULFILL state** exists.
- Implement a **dormant** PostgreSQL-only candidate settlement fence, not a production sale. V57 schema adds per-hold immutable original + remaining/released/fulfilled accounting, append-only settlement event receipts with unique request IDs. An SQL trigger creates exactly one hold row in the same transaction as an admission HELD finalization, without modifying the V56 Java admission class (to remain independently reviewable from #262's race fix).
- A pure, unregistered JDBC helper should enforce exact merchant/store/product/unit, hold ID, positive atoms, expected version CAS, repeated request fingerprint and atomic stock balance + hold counters + event commit. Distinct concurrent release/fulfill attempts for the same last atom cannot both debit. Invalid/foreign/expired/UNKNOWN provider requests NEVER change inventory. This model has no payment-provider state and therefore cannot be used to authorize live release.
- Real PostgreSQL16 independent-connection JUnit tests: successful partial release and fulfillment, same event replay across processes, overconsume, cross-hold forgery, version race, wrong scope, malformed and transaction rollback, invariants.

## Limits and gates
No approved opening stock, database privilege grant to the production app, registered Spring bean/controller, API, quote/payment provider, actor permission, fiscal integration, automatic timeout release, stock source trust, auto-charge, production flag or actual sale.
Full exact PR HEAD FAC POS Backend Verify Java25/PostgreSQL16/Testcontainers SUCCESS before SHA-locked squash; local Java/DB/Android tests NOT RUN. Risk: base main CI has known same-request unique index bug; PR #262 must merge its fix and this branch must reconcile/revalidate before merge. Avoid stacking PRs with missing proof.
NEXT: 1) V57 + JDBC class + concurrent JUnit. 2) docs and PR. 3) reconcile with #262 when green, full new-head tests, merge only successful.

## CHECKPOINT | 2026-12-09T14:48:22.087Z | SOURCE READY / RECONCILE MAIN

- Backend barcode PR #262 **MERGED** as main `bbcc1423adbedfb53b6273e0c00fdbff9e11d461` after exact-head full Java25/PG16 [#48326671547](https://github.com/kemallaydn/fac-pos-backend/actions/runs/48326671547) SUCCESS, **864/864** JUnit; includes correction for duplicate request+hold unique-index race and 24-pair PG stress. Mobile barcode companion #371 **MERGED** as `99f4bc128756dbb970031649f115b2af1e83f6db` after exact-head JS/Jest 1563/1563 and Source Contracts SUCCESS. Post-merge main runs #48327944603 backend and #48328027383/#48328027174 mobile were in-progress/queued at checkpoint.
- V57 candidate-only migration `src/main/resources/db/migration/V57__stock_hold_candidate_settlement_fence.sql`: per-hold conservation state with HELD-creation trigger, append-only request events with finalization trigger and unverified-only CHECK.
- Unregistered, no-controller `src/main/java/com/fac/pos/inventory/model/InternalStockHoldCandidateSettlement.java`: per-hold CAS, exactly scoped RELEASE reserved-only / FULFILL reserved+onHand, durable event idempotency, complete rollback and no payment/network side effects.
- `src/test/java/com/fac/pos/inventory/InternalStockHoldCandidateSettlementIntegrationTest.java`: actual PostgreSQL16 coverage for partial release/fulfill, two different concurrent settle actions for final atom, denial/foreign hold, changed request ID fingerprint, version stale/overuse, all-or-nothing aggregate mismatch, CHECK+immutability, malformed inputs.
- `src/test/java/com/fac/pos/synchronization/service/ProductionMigrationBoundaryIntegrationTest.java`: expected V57 with production runtime no INSERT/UPDATE/DELETE on new tables and no settlement Spring bean.
- Design doc `docs/POS_ARCH_003_B136_HOLD_SETTLEMENT_POSTGRES.md`, PROJECT_STATUS, IMPLEMENTATION_PLAN updated. Local Java25/Postgres/Android/provider tests **NOT RUN**. This source-only candidate is NOT authorized real stock or checkout.
- NEXT: reconcile to backend main bbcc1423 without losing combined docs or V56 idempotency fix; open PR; require exact-head full Java25/PostgreSQL16 CI SUCCESS. Issue #178/#207 remains OPEN, as do hardware/PSP/fiscal gates.

## CHECKPOINT | 2026-12-09T14:52:20.493Z | NULL FINALITY HARDENING / PAUSED_CI

- On final PostgreSQL schema review, discovered CHECK expressions with NULL are UNKNOWN, not FALSE; the V57 `APPLIED` branch's missing `result_hold_version` could evade a CHECK and PL/pgSQL comparison. Added explicit `result_hold_version IS NOT NULL` in APPLIED CHECK and trigger in commit `47cfcaafc52b755c2e7023a1087b5c2afabfa35a`.
- Added adversarial real PostgreSQL direct INSERT test asserting `APPLIED` with NULL result version is refused (commit `c74164dd6f1024cdfa8c41b03c1e0ac423a46daa`). This is not local test proof: **local Java/PG NOT RUN**, full PR-head Java25/PostgreSQL16/Testcontainers CI required SUCCESS after latest commit.
- No production stock source, authorization, Spring wiring, payment/PSP/TMS/fiscal, unknown settlement auto-release or external unit/issuer rights. Keep #178/#207/#327 OPEN.
- Next: check exact head new full CI, inspect failures, repair if proved; only SHA-lock squash after complete success, report post-merge main CI separately.

## CHECKPOINT | 2026-12-09T14:54:58.498Z | FORGED FINAL RECEIPT CLOSED / PAUSED_CI

- In addition to APPLIED non-null check `47cfcaaf...` and null-version negative test `c74164dd...`, V57 finality trigger now forbids **direct APPLIED INSERT** even with a valid forged result version (commit `7d2a0ec132df4ddba99974b82ddf5289bc8953ca`). Real PG negative test added `9fbaba1dda7ff2308a3320b759c316be96ca8601`.
- Only PENDING event insert and unchanged-identity PENDING→APPLIED UPDATE can create completed settlement evidence. This is still unverified candidate data and not a signed/authorized provider receipt.
- Previous exact-head CI #48329207598 was for OLD head `3bb8f736...` and is STALE; require current exact-head full FAC POS Backend Verify Java25+PG16 SUCCESS, not simply compile or pure unit. No local JVM/PG. No checkout/PSP/fiscal/UNKNOWN automatic release.
- NEXT: verify newest PR head CI, inspect failures, squash merge only with complete SUCCESS; record final main or leave PAUSED_CI. Production approval blockers #178/#207 remain OPEN.
