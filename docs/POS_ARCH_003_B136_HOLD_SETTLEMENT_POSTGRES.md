# POS-ARCH-003 B1.36 | Durable candidate stock hold RELEASE / FULFILL

**Status: PROPOSED / SIMULATION_ONLY_UNVERIFIED / source-test-only. No live checkout, stock or financial authority.**

Parent: [backend internal POS #178](https://github.com/kemallaydn/fac-pos-backend/issues/178). Official issuer/unit/price/tax approval gate: [#207](https://github.com/kemallaydn/fac-pos-backend/issues/207). Prior PostgreSQL last-unit admission proof: [B1.35](POS_ARCH_003_B135_ATOMIC_HOLD_POSTGRES.md). Backend add-barcode and concurrent duplicate-request fix: [PR #262](https://github.com/kemallaydn/fac-pos-backend/pull/262), merged at `bbcc1423adbedfb53b6273e0c00fdbff9e11d461`.

## Why not just decrement reserved stock?

V56 atomically reserves a hypothetical count for a hold ID, but has no durable **per-hold** remaining/released/fulfilled balance. A release against the wrong hold could consume atoms reserved for another cashier; two distinct settlement requests could each consume the last hold atom. Replaying a previously completed release or fulfillment must not repeat the decrement, even if the backend process restarts.

## V57, kept permanently non-authoritative

The new migration creates `pos_internal_stock_hold_candidate_states` (one row per successfully HELD receipt) with `original_atoms = remaining_atoms + released_atoms + fulfilled_atoms` DB CHECK, nonnegative amounts and version. A trigger on the prior V56 PENDING→HELD admission finalization inserts this state **inside the same database transaction** as the original balance/receipt update. Existing V56 held simulation receipts backfill with remaining=original because V56 never implemented settlements.

`pos_internal_stock_hold_candidate_settlements` stores unique `request_id`, immutable `hold_id`, RELEASE/FULFILL action, requested whole atoms, exact expected hold version, and final result version. PostgreSQL CHECK plus a trigger prevent modification or deletion of an APPLIED event. No production application write grants are added; the production-role integration test verifies both tables reject INSERT, UPDATE and DELETE and that no Spring settlement bean is registered.

## Bounded JDBC transition

`InternalStockHoldCandidateSettlement.apply(requestId,holdId,scope,expectedHoldVersion,action,quantityAtoms)` is a **manually instantiated, unregistered helper**, with no controller or payment provider access. For a new request, a single SQL transaction:

1. Inserts a transient unique `request_id` PENDING event. An identical already-committed event returns its exact original receipt after comparing hold ID, merchant/store/product/unit, action, amount and expected version. Changed payload with the same request ID fails closed.
2. Conditionally updates the **specific hold state row** only when it is HELD, in the exact scope, has sufficient remaining atoms and current version equals `expectedHoldVersion`. PostgreSQL row locking makes two distinct requests for the same final hold atom mutually exclusive.
3. Updates the **same scoped aggregate stock balance** in the same transaction: RELEASE reduces reserved only; FULFILL reduces both reserved and on-hand by the same amount. Any mismatch, stale version, cross-hold fraud, FK/trigger failure or SQL error rolls back hold, balance and PENDING event together.
4. Finalizes the event APPLIED with the hold's exact next version, then commits. A closed hold (remaining=0) cannot be reopened or settled again. A successful event replay remains idempotent even after later events change the current hold state.

No automatic retry of a failed or UNKNOWN settlement; no TTL or lease expiry auto-release.

## Real PostgreSQL16 source acceptance (NOT real retail acceptance)

`InternalStockHoldCandidateSettlementIntegrationTest` runs against a real PostgreSQL16 Testcontainer: successful partial release then fulfill; idempotent repeat after re-instantiation; two independent connections racing RELEASE vs FULFILL of the final atom (only one can succeed); other hold over-release denial despite ample aggregate reserved; wrong merchant/store/product/unit scope; stale versions and overfulfill; mutated replay fingerprints; closed holds; deliberately corrupted aggregate triggering all-or-nothing rollback; CHECK and append-only trigger rejection; invalid values. Test fixtures alone create hypothetical opening balances, NEVER trusted merchant stock.

Require **exact PR HEAD complete FAC POS Backend Verify Java25/PostgreSQL16 SUCCESS** after integration with current main. Local JVM/DB/provider/hardware tests **NOT RUN** at authoring. A passing source test is not operator-accepted checkout.

## Still BLOCKED before real POS sales

Official merchant-approved opening stock and unit conversions, separate actor/terminal authorization, signed price/tax quote, transactional multi-line deterministic lock ordering, outbox/audit and refund/stock movement policies, verified provider PSP/TMS/fiscal outcome, explicit UNKNOWN/HOLD reconciliation, offline recovery, hardware acceptance, trusted expiry rules and live deployment approval. An uncertain payment result **must not release** its associated held inventory, and must never be charged twice. No current branch enables any of these.

## 2026-12-09 | Immutable receipt finalization hardening

PostgreSQL `CHECK` accepts NULL/UNKNOWN, so a forged `APPLIED` row with no result version could otherwise slip through without an explicit non-null predicate. V57 now enforces `APPLIED -> result_hold_version IS NOT NULL AND result_hold_version=expected+1` at CHECK and trigger boundaries. The database also forbids **any direct INSERT of APPLIED**, even with a mathematically valid version, by permitting only PENDING at INSERT; all APPLIED rows must pass the PENDING→APPLIED finalization trigger. Real PostgreSQL tests reject direct APPLIED inserts with both NULL and forged non-NULL result versions. These schema guarantees do not turn the candidate simulation into a payment/provider authorization or source of actual stock.
