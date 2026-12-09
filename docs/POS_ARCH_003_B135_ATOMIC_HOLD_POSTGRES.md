# POS-ARCH-003 B1.35 | PostgreSQL atomic stock hold race fence

**SOURCE / TEST-ONLY. Candidate balances are SIMULATION_ONLY_UNVERIFIED. NOT an authorized live stock, sale, payment or stock reservation feature.**

User-confirmed requirement: [backend internal POS inventory #178](https://github.com/kemallaydn/fac-pos-backend/issues/178) comment #7553439766. Official product unit / tax / price authorization blocker [#207](https://github.com/kemallaydn/fac-pos-backend/issues/207). This is a distinct branch from product barcode aliases #262 and mobile companion #371. Old B1.34 in-memory hold replay is not a database concurrency solution.

## Problem: two cashiers want the last item

Unsafe logic: SELECT current available=1; separately check; later INSERT/UPDATE. Two backend nodes may each read 1, both authorize the payment and oversell. A Java `synchronized` lock or mobile disabled button cannot serialize operations across processes; Redis-only locks do not make DB updates atomic.

## Tested PostgreSQL-only admission kernel

This **dormant** `InternalStockHoldCandidateAdmission` class is not annotated `@Service`, is not registered as a bean and has **no controller/HTTP**. Tests explicitly instantiate it with a DataSource. V56 adds **empty** tables `pos_internal_stock_hold_candidate_balances` and `pos_internal_stock_hold_candidate_receipts`; opening stock only created by synthetic test fixtures. Product and store FKs keep scope scoped to an existing merchant. `unit_id` is **not** a certified product unit; all rows are declared `SIMULATION_ONLY_UNVERIFIED`.

In one isolated JDBC transaction:

1. Insert `request_id` unique and `hold_id` unique with PENDING. Concurrent identical request ID inserts serialize on the unique constraint. A duplicate request with an identical exact scope/hold/quantity returns the original final outcome; mutated payload fails closed.
2. Perform **one** conditional PostgreSQL UPDATE:
    ```sql
    UPDATE pos_internal_stock_hold_candidate_balances
    SET reserved_atoms = reserved_atoms + :quantity,
        version = version + 1
    WHERE merchant_id = :merchant AND store_id = :store
      AND product_id = :product AND unit_id = :unit
      AND on_hand_atoms - reserved_atoms >= :quantity
      AND version < 1000000000000
    RETURNING reserved_atoms;
    ```
    PostgreSQL row locking and recheck after concurrent commit prevents two transactions from both claiming the last quantity under the default READ COMMITTED isolation. No SELECT-before-write race.
3. Exactly one updated row means HELD, zero means INSUFFICIENT; persist this outcome in the unique receipt and commit both. SQL error, duplicate hold ID, unknown scoped balance or any other failure rolls back both receipt and balance.
4. V56 CHECK enforces 0 <= reserved <= onHand <= 10^12 independent of Java code. No negative availability; no implicit retry on unverified network response. A denied request's ID stays denied after later inventory changes, even if retried.

This admission model does **not** implement RELEASE or FULFILL: those require independent, audited conditional hold-remaining updates and payment-state verification. Real checkout must NEVER automatically release stock on a provider UNKNOWN/HOLD result or auto-charge twice. Merchant authorization, official opening stock, certified measurement unit, quote validity, invoice/fiscal rules, actor/store/terminal role, recovery and idempotent cancellation are all still missing. No active stock sale has been enabled.

## Real PostgreSQL 16 regression plan

`InternalStockHoldCandidateAdmissionIntegrationTest` loads Spring DataSource with an actual PostgreSQL16 Testcontainer and Flyway migration. Fixtures manually seed **hypothetical counts**. Two independent backend admission objects/connections race for one on-hand atom: exact one HELD, one INSUFFICIENT, reserved=1, version=1, both receipts durable. Twenty simultaneous independent operations against five hypothetical atoms must produce exactly five HELD and never >5 reserved. Two concurrent attempts with the same request ID must be the same receipt and must increment once, surviving re-instantiation. Mutated request ID, conflicting hold ID, DB CHECK violation, forged cross-tenant scope, invalid atoms and denial replay are explicitly rejected.

**CI gate:** full FAC POS Backend Verify Maven/Java25 + PostgreSQL16 Testcontainers on exact PR HEAD SUCCESS; local JDBC and hardware tests NOT RUN by author. Even if CI passes, this is **not** acceptance of real stock or fiscal/PSP behavior.

## Next production steps (separate, independently approved PRs)

- Approved initial stock and unit/SKU mappings with trusted source and operational audit; design store/operator authority and high-integrity migrations.
- Durable hold release/fulfill/cancel CAS, expiry policy, one-time reservation by signed quote, authorization, audit and ordered multi-item transactions with deadlock/concurrency tests.
- Secure payment UNKNOWN reconciliation, verified success/failure, non-retry processing, hardware and fiscal staging with real merchant acceptance. Only then connect to cashier checkout. Keep #178, #327 and #207 open.

## 2026-12-09 | Concurrent same-request/hold unique-index regression

Post-merge full main CI [#48324407709](https://github.com/kemallaydn/fac-pos-backend/actions/runs/48324407709) exposed a real concurrency bug missed by the first green PR run: PostgreSQL may report the **hold_id** unique index conflict before the `request_id` index for two identical simultaneous submissions. `INSERT ... ON CONFLICT (request_id) DO NOTHING` consequently surfaced SQLSTATE 23505 instead of returning the original receipt. This is not proof of a double debit, but breaks the promised idempotent retry contract.

Correction (pending exact-head CI in combined barcode branch #262): use `ON CONFLICT DO NOTHING` to cover **both** uniqueness constraints, then read and compare the original requestId/holdId/scope/quantity. A collision on a different request using an existing hold ID remains a fail-closed error; only exactly equal request fingerprints replay a durable original outcome. New PostgreSQL test repeats 24 simultaneous identical request+hold pairs across two connection-owning admission objects, asserting one stock increment and one receipt per pair. No real stock endpoint or financial activation.
