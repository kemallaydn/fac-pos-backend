# LEG-034 / POS-ARCH-003 B1.37 | Atomic candidate basket stock holds

**SOURCE/PG16 proof only. SIMULATION_ONLY_UNVERIFIED. NOT live stock, a sale, a payment, a merchant approval, or a release policy.**

Primary open tracking issue: [LEG-034 #104](https://github.com/kemallaydn/fac-pos-backend/issues/104). Related actual issuer/unit/price/tax external blocker: [#207](https://github.com/kemallaydn/fac-pos-backend/issues/207). Mobile product/stock UX epic: [mobile #327](https://github.com/kemallaydn/fac-pos-mobile/issues/327). Historic backend POS-ARCH-003 epic **#178 is closed by repo owner since 2026-12-09**, not treated as an active approval.

## Legacy evidence and an important absence of evidence

Frozen legacy source `mobile-sales-new@6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/NetworkProxy.js` has `getItem` lookup, native `DBModule.getItem`, and a synthetic `fakePLU.stockBarcode.quantity`. This field is **not evidence** of sellable store stock, approved unit conversion, warehouse location, available vs reserved quantities, or an authorized checkout. Vendor/firmware proof and legal/unit/price/tax approval remain open. We explicitly do not interpret any legacy payload as an authoritative balance.

## Why a batch is different from a per-item hold

V56/B1.35 proves **one** independent product/unit hold uses PostgreSQL conditional row UPDATE to avoid oversell. V57/B1.36 adds per-hold RELEASE/FULFILL and replay fences. Calling V56 `place()` twice in a loop from a basket is unsafe: the first item may remain held when the second item fails, and two cashiers presenting A→B and B→A might acquire locks in different orders.

This B1.37 **dormant** `InternalStockHoldCandidateBasketAdmission` accepts 1..16 immutable `Line(holdId, Scope(merchantId,storeId,productId,unitId), atoms)` entries and `requestId` / `batchId`. It rejects cross-store/tenant lines, duplicate product/unit scope (caller must aggregate), duplicate hold IDs, nonpositive or oversized atoms and unknown caller state.

All inputs are canonicalized to **productId + unitId UUID order**, regardless of phone/tablet or scan order. Every backend instance acquires the same PostgreSQL stock row locks in the same order. No JVM `synchronized` or Redis mutex is used. There is no multi-node control plane dependency other than the authoritative **same PostgreSQL database** for this hypothetical candidate.

## V58 candidate persistence

Two empty migration-owned tables, with **no production DML grants**:

- `pos_internal_stock_hold_candidate_batches`: `request_id` PK, `batch_id` UNIQUE, merchant/store FK, 1..16 line count, PENDING→HELD/INSUFFICIENT final outcome, fixed `SIMULATION_ONLY_UNVERIFIED`.
- `pos_internal_stock_hold_candidate_batch_lines`: immutable ordered line snapshot; exact scoped product FK; unique `batch_id+product_id+unit_id`; unique hold ID and V56 admission request ID. Its parent batch must still be PENDING to insert. PostgreSQL trigger rejects UPDATE/DELETE after creation.
- Batch trigger refuses forged direct HELD/INSUFFICIENT inserts, any mutation after final state, final state with incomplete line list, HELD without **every** matching V56 HELD receipt and V57 hold-state row, or INSUFFICIENT with any matching HELD line. No direct stock evidence is issued.

## Atomic algorithm and replay

In **one JDBC connection and transaction**, the unregistered `InternalStockHoldCandidateBasketAdmission.place()`:

1. Validate input before DB writes; attempt one unique PENDING header insert with `ON CONFLICT DO NOTHING` covering **both** unique indexes. An identical committed retry reads the original immutable ordered line snapshot/outcome. Changed line/quantity/hold/batch scope, or another request reusing batchId, fails closed.
2. Persist line specifications including distinct generated V56 sub-request IDs. Set one transaction **SAVEPOINT** after the immutable specs. Only these specs survive an insufficient-stock denial.
3. In deterministic line order, INSERT V56 PENDING receipt with unique hold/sub-request ID, conditionally UPDATE the specific V56 scoped balance if `on_hand - reserved >= atoms` with version increment, then finalize HELD. The existing V57 trigger materializes the line's hold state in the same transaction.
4. If *any* line is unavailable, `ROLLBACK TO SAVEPOINT` undoes **every** V56 line receipt, V57 state and reserved-balance increment. The batch header is finalized `INSUFFICIENT` and committed with the originally requested immutable lines for safe, durable retry. Even if stock later appears, the old requestId stays denied.
5. If all lines pass, finalize batch HELD, verifying exact coverage in PostgreSQL trigger, and commit all line reservations simultaneously. Any SQL/FK/trigger conflict fully rolls back header, specs, balances and holds.

**No per-item HTTP calls**, no payment/quote binding, no active inventory APIs, no expiry/autorelease, no PSP/TMS/fiscal operations and no production bean. No merchant can acquire live stock authority from this simulation. Financial UNKNOWN can never cause automatic stock release, and money cannot be retried from an ambiguous provider outcome.

## Acceptance: Java25, PostgreSQL16 Testcontainers source evidence only

`InternalStockHoldCandidateBasketAdmissionIntegrationTest` exercises real two-connection inverted-input final-unit contention (one full basket HELD, other fully INSUFFICIENT, no deadlock), second-line failure rollback with zero previous holds, denial replay after test-only restock, same-request concurrent duplicate, stable immutable fingerprint, cross-scope/duplicate/invalid input denial, overlap with one existing V56 single-item hold, V58 tamper/forged state protection, and missing synthetic balance denial.

The production migration boundary must verify V58 was migrated separately from app startup, the app runtime cannot INSERT/UPDATE/DELETE either candidate batch table, and no Spring candidate basket bean is registered. Full **exact-head** FAC POS Backend Verify Java25+PG16/Testcontainers SUCCESS is mandatory. Physical device, staging, certified PSP/TMS, legally approved stock/unit and merchant acceptance are **NOT RUN/NOT AVAILABLE**.

## Future actual POS integration remains blocked

An authorized merchant stock opening event/ledger, trusted unit and store scope, active role/terminal/session validation, immutable signed quote, payment UNKNOWN reconciliation, refund/expiry policy, audit/outbox, Android scanner/scale/printer and fiscal/PSP/TMS provider acceptance must exist independently. This PR does not close LEG-034 #104, mobile #327, or issuer blocker #207.

## PostgreSQL integration finding: absent balance FK boundary (2026-12-09)

The first exact-head full CI [#48365533963](https://github.com/kemallaydn/fac-pos-backend/actions/runs/48365533963) executed 885 tests, with one **real error** (not a race assertion failure): `knownProductWithoutSyntheticScopedBalanceIsDeniedNotInventedStock`. V56 receipt insertion has an FK to a scoped candidate balance, so attempting INSERT before the conditional balance UPDATE raises a foreign key exception when no balance row exists.

The fix checks **only existence** of the four-column scoped balance row before attempting the V56 receipt insert. Absence returns INSUFFICIENT, triggering the same V58 whole-basket SAVEPOINT rollback and immutable denial receipt. There is still **no SELECT of available quantity before write**: concurrency and actual stock admission remain guarded by the original conditional `UPDATE ... WHERE on_hand_atoms-reserved_atoms >= requested`, which rechecks after concurrent commits. A concurrent row delete after the existence check remains a fail-closed FK/transaction rollback, not a successful reservation. Extended real PostgreSQL test asserts denial is permanently replayable after an absent synthetic balance is later inserted. Full re-run against the **latest head** is required.
