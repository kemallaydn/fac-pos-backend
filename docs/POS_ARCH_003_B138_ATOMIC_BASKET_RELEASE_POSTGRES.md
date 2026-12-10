# LEG-034 B1.38 | Whole-basket explicit RELEASE candidate

**SOURCE-ONLY. SIMULATION_ONLY_UNVERIFIED. NOT an actual sale, stock reconciliation, payment reversal, quote, timeout policy, or production inventory.**

V56 proves scoped synthetic balance reservation, V57 a single hold's explicit RELEASE/FULFILL, and V58 all-or-nothing multi-line candidate admission. A per-line series of V57 `apply()` calls was not atomic for a full basket: line A could release while line B is stale/partly fulfilled. B1.38 closes that **hypothetical** gap with a dormant V59 schema and Java JDBC model, not a production endpoint.

- V59 `pos_internal_stock_hold_candidate_batch_releases` has unique requestId and unique batchId, immutable PENDING -> RELEASED. The matching `_release_lines` table stores original ordinal, hold UUID and exactly one matching V57 APPLIED RELEASE event per line. Triggers reject forged final inserts, partial coverage, mismatched quantity, post-final mutation and missing V57 hold terminal state.
- `InternalStockHoldCandidateBasketRelease.release(requestId,batchId,merchantId,storeId)` takes no payment status, terminal credentials or arbitrary line input. It rereads immutable V58 HELD basket lines in canonical order and, in **one JDBC transaction**, creates V57 RELEASE events, conditionally fully releases *each untouched hold at version 0*, decrements V56 reserved_atoms and finalizes the V59 receipt. A changed batch request or a second release request for the same batch is rejected. Exact successful request+batch+merchant+store replays original result without a second stock delta.
- Any settled, partially fulfilled, wrong, missing or raced hold aborts transaction, rolling back all previous lines and receipts. There is intentionally **no forced partial cancellation** of a financially ambiguous basket.
- Testcontainers PG16 cases: complete explicit release/replay, second-line stale/fulfilled rollback and SQL forgery denial. Production-profile test asserts schema V59, no Spring bean and no app INSERT/UPDATE/DELETE for either V59 table.

**Not proved:** installed merchant inventory feed, ownership of official unit price/VAT, terminal authorization, actual payment UNKNOWN reconciliation, fiscal certified flow, Android hardware, device staging, automatic release after timeout. An operator/processor UNKNOWN is never interpreted as permission to release. External issuer and legal policy issue [#207](https://github.com/kemallaydn/fac-pos-backend/issues/207) and mobile epic [#327](https://github.com/kemallaydn/fac-pos-mobile/issues/327) remain OPEN. Legacy issue #104 was CLOSED by owner, which does **not** make its external acceptance complete.

**Evidence gate:** full Java25/PostgreSQL16 Testcontainers CI on exact PR HEAD before merging. Local JVM, PostgreSQL, Android, PSP/TMS/fiscal verification NOT RUN.

## B1.39 scoped release and concurrency regressions (source only)

The candidate now requires both immutable V58 parent merchant/store IDs before inserting any V59 row or replaying a receipt. The result repeats the exact persisted scope; replay rejects a changed request/batch/scope. This scope check is **not** authenticated actor or terminal authorization. The existing V59 migration and production-denial boundaries are unchanged.

Added real PG16 integration tests: wrong merchant/store before write and after release, reused request across batches, identical simultaneous release replay, distinct concurrent requests with one winner, and concurrent single-line FULFILL vs whole-basket RELEASE with complete rollback if the latter loses. Tests inspect balance/version and immutable receipt counts. Exact PR-head CI not yet verified; local/device/provider verification NOT RUN. Prior #266 exact-head CI #48518954384 SUCCESS; merged as 4e8331fc211a3e89cbd834146730a7685a2b30f7. Production remains OFF.
