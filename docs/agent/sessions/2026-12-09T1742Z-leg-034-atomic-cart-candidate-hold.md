# LEG-034 | PostgreSQL atomic multi-line candidate stock holds (B1.37)

State: STARTED
Started UTC: 2026-12-09T17:42:11.222Z
Agent: ChatGPT via connected GitHub tools (no local clone)
Repo: `kemallaydn/fac-pos-backend`; branch: `feat/leg-034-atomic-cart-candidate-hold-20261209`
Observed backend main/base: `619aa8b0fa9813ac3394a13945f4dfb505c24bfc`
Observed mobile main: `99f4bc128756dbb970031649f115b2af1e83f6db`
Live open PRs: backend=0, mobile=0. Exact backend main CI #48330786896 SUCCESS, mobile JS+Source Contracts at main SUCCESS.
Related active issue: [LEG-034 backend #104](https://github.com/kemallaydn/fac-pos-backend/issues/104). Backend #178 was closed by repository owner on 2026-12-09T15:00:12Z; **do not reopen or imply acceptance**. External issuer/price/unit approval blocker [#207](https://github.com/kemallaydn/fac-pos-backend/issues/207) OPEN; mobile catalog/stock epic [#327](https://github.com/kemallaydn/fac-pos-mobile/issues/327) OPEN.

## Frozen legacy source evidence
`kemallaydn/mobile-sales-new/src/network/NetworkProxy.js@6e58d67e28e2383cfb5152a43b7ae5d874d92718` `fakePLU.stockBarcode.quantity` is present but **has no proven inventory/availability semantics**; `getItem` is lookup and `DBModule.getItem` native inventory is vendor-dependent. Do not infer from these that checkout or reservation is authorized.

## Narrow scope and acceptance
Extend only dormant V56+V57 `SIMULATION_ONLY_UNVERIFIED` PostgreSQL concurrency proof with **atomic, single transaction multi-line basket holds** (B1.37). Prevent partial basket reservations when one line is insufficient, serialize shared product rows in canonical sorted order across backend instances to avoid opposite-order deadlock, provide durable idempotent success/denial replay, forbid cross-merchant/store and duplicate scope lines. Persist immutable candidate batch/line receipts; for successful lines use existing V56 receipt/finality/V57 hold state behavior IN ONE JDBC transaction. Real PG16 Testcontainers tests: two cashiers reverse line order, one final atom; partial-basket rollback, denial replay after restock, cross-scope/duplicate/invalid input, same-request race, distinct request same batchId, single-item interop and audit of final balance. Preserve existing endpoints and migrations, no replacement or mutation of V56/V57 SQL.

## Not authorized
No production Spring bean/controller or production DML grant to candidate tables, no merchant-approved opening stock, verified unit/price/tax, stock-publishing endpoint, PSP/TMS/fiscal actions, quote, payment retry, automatic release on UNKNOWN, approval or terminal/device evidence. No real checkout enablement.
Current tests: NOT RUN; require exact HEAD GitHub Java25 Maven + PostgreSQL16 Testcontainers full CI SUCCESS before SHA-locked merge. Real device/PSP/fiscal/staging NOT RUN.

## Work plan
1. Commit this START checkpoint.
2. Implement V58 batch schema, unregistered JDBC helper and defensive test coverage.
3. Update migration production-role boundary, docs, project status and implementation plan; open linked PR; wait exact-head CI and fix failures before merge.
4. END / PAUSE checkpoint on branch with outcomes, PR, blocking external gates.

## CHECKPOINT 2026-12-09T17:45:14.743Z | IN_PROGRESS / SOURCE READY

- V58 proposed-only migration: `src/main/resources/db/migration/V58__stock_hold_candidate_atomic_basket.sql`, unique batch/request and immutable batch line snapshots; triggers reject forged final results or partial V56/V57 HELD line coverage. Never grants app DML.
- Pure unregistered JDBC `src/main/java/com/fac/pos/inventory/model/InternalStockHoldCandidateBasketAdmission.java`: exact merchant/store, product/unit scope and unique holds; normalized product/unit UUID locking; one JDBC transaction for all V56 receipts, V57 states, and balance increments; SAVEPOINT rolls back partial holds before committing durable INSUFFICIENT batch, idempotent retry compares all lines/UUIDs/amounts.
- Actual PG16 tests authored `src/test/java/com/fac/pos/inventory/InternalStockHoldCandidateBasketAdmissionIntegrationTest.java`: 2-cashier reverse-order last-unit race, same request concurrency/restart, second-line failure and denial replay, single-product admission coexistence, malformed/foreign scope, unique batch collision, forged terminal event and finalized line tamper, absent proposed balance.
- Production boundary `src/test/java/com/fac/pos/synchronization/service/ProductionMigrationBoundaryIntegrationTest.java`: V58, no Spring candidate bean, no production app INSERT/UPDATE/DELETE on either table, both finality triggers present.
- `docs/POS_ARCH_003_B137_ATOMIC_BASKET_HOLD_POSTGRES.md`, `PROJECT_STATUS.md`, `IMPLEMENTATION_PLAN.md` updated. No local Java/PG runtime and **CI NOT RUN** as of this checkpoint. Actual source/merchant stock/unit/price/PSP/TMS/fiscal and terminal/Android approval blocked.
- Next: open PR linked to active LEG-034 #104, inspect exact-head CI, patch failures without faking PASS, merge only on complete SUCCESS. Do not reopen closed #178.

## CHECKPOINT 2026-12-09T17:52:50.010Z | IN_PROGRESS / FIRST FULL CI FAILURE REPAIRED

- Initial exact-head full backend Verify [#48365533963](https://github.com/kemallaydn/fac-pos-backend/actions/runs/48365533963) on `0591389f16cf1cddb7a483d0ee766e89668dfa96` **FAILED**: 885 tests, 0 assertion failures, **1 error** in new `knownProductWithoutSyntheticScopedBalanceIsDeniedNotInventedStock`. Root SQLSTATE: V56 `fk_stock_hold_candidate_balance_scope` rejects admission receipt creation when the *candidate* balance row is completely absent, before a conditional UPDATE can return INSUFFICIENT. Other 8 new integration tests completed without error.
- Fix `src/main/java/com/fac/pos/inventory/model/InternalStockHoldCandidateBasketAdmission.java`: `scopedBalanceExists` checks only the FK-parent ROW EXISTENCE before creating V56 PENDING receipt, returning whole-basket insufficient when missing. The actual quantity still uses PostgreSQL conditional UPDATE/row locking, never SELECT-before-write availability. Concurrent delete after check remains fail-closed SQL exception/rollback.
- Extended `src/test/java/com/fac/pos/inventory/InternalStockHoldCandidateBasketAdmissionIntegrationTest.java` to assert absent candidate balance denial is persisted and replayed even after synthetic inventory later appears.
- New exact-head full Java25/PG16 CI **NOT YET VERIFIED** after these changes. No merge or real stock activation. Backend LEG-034 #104 / legal issuer #207 / mobile #327 remain OPEN; old #178 remains CLOSED.
- Next: inspect newest CI run for final head, fix any new failure, merge only on successful full suite.
