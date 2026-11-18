# POS-BE-007 | Durable reconciliation intake and sync outbox intent (v1)

Status: **INTERNAL-ONLY / DRAFT / DEFAULT OFF**. Based on POS-BE-006
`feat/pos-be-006-sale-idempotency`; not a live payment or synchronization receiver.

## Why

A TMS timeout can occur **after** the provider recorded the sale. A missing
response is not a charge failure. An earlier server-side transaction ID
reservation (`RESERVED`) does not prove payment or fiscal recording.

This change adds a durable, tenant-scoped obligation to investigate an
uncertain sale without recharging, resending, or inventing a provider response.

## Implemented

- Flyway V9 `pos_sale_reconciliation_cases`: one OPEN case per merchant and
  original `pos_sale_idempotency_keys.id`, with composite merchant/store/
  terminal/sale-key foreign key, reason and actor. No customer, card or
  provider secret is persisted.
- Flyway V9 `pos_sale_sync_outbox`: one `RECONCILIATION_REQUESTED` event
  per case. `delivery_state=PENDING` only. No publisher, acknowledgement,
  leasing, timeout, retry policy, or remote side effect is implemented.
- `SaleReconciliationService.openCase`: internal transactional API that
  requires a verified server-side principal, authorized ACTIVE terminal and a
  matching existing sale reservation. PostgreSQL unique-index first-writer
  wins. A second request returns the original case ID without writing another
  event or audit record. Initial reason is immutable.
- The successful first invocation writes case, outbox intent and
  `SALE_RECONCILIATION_OPENED` audit record in **one database transaction**.
  Any failure rolls back all three.
- `viewCase`: read-only operator view restricted by `VIEW_REPORTS` and
  merchant/store; returns a limited typed state, never payment customer data.
  It can be used after terminal suspension, because it does not grant payment
  permission.
- `FAC_POS_SALE_RECONCILIATION_ENABLED=false` by default.

## State and trust contract

```text
Sale key RESERVED (NOT a paid sale)
     |
     | authorized internal intake for a known existing sale key
     v
Reconciliation case OPEN + outbox PENDING + audit (atomic)
     |
     | future provider-backed reconciliation implementation (NOT PRESENT)
     v
No transition currently allowed
```

- Case reasons: `PAYMENT_UNCERTAIN`, `TMS_UNCERTAIN`, `TMS_REJECTED`,
  `LOCAL_ACK_LOST`, `DEVICE_RECOVERY`. These are **claimed observations to
  investigate**, not verified provider outcomes. Reason enum is never
  interpreted as permission to retry an acquisition/TMS request.
- This is **not an HTTP or mobile intake endpoint**. No caller-provided
  terminal, digest, receipt, reason or header is accepted as authorization.
  The future public endpoint must prove trusted identity/device and check
  server-canonical sale contents.
- There is no resolution endpoint and no outbox consumer. PENDING is not
  DELIVERED or provider-acknowledged.
- The same transaction ID across different merchants remains tenant-scoped.
  Same merchant/store/terminal/key can have only one case.
- No TTL/automatic cleanup of case, outbox or financial identity rows.
  Retention, remediation, operator UI, replay and external provider evidence
  need a separate approved design.

## Verification

Tests staged in this branch:
- `SaleReconciliationServiceTest`: first request, duplicate, invalid scope,
  absent sale key, unauthorized terminal, disabled switch, outbox failure,
  read-only report permission and isolation.
- `SaleReconciliationOutboxIntegrationTest`: real Java25/Spring Data/
  PostgreSQL16/Testcontainers/Flyway V1-V9; unique case and event inserts,
  typed Hibernate round-trip, audit persistence and rollback of all 3 writes.

Verified code commit `3b889d948f900b4a5ae447366fae1a5110d6a783`:
[GitHub Actions #43763284016](https://github.com/kemallaydn/fac-pos-backend/actions/runs/43763284016).
**121 tests, 0 failures/errors/skips, BUILD SUCCESS, Flyway V1-V9 PASS on PostgreSQL16**.
This documentation evidence commit needs a fresh workflow run if considered as
the final merge SHA. No real provider/payment/fiscal operation was exercised.

## Open blockers

1. Verified backend/server-canonical monetary and tax contract; client cannot
   unilaterally declare a sale amount or outcome.
2. Secure mobile-to-backend enrollment/authorization and terminal proof.
3. Authoritative independent provider/TMS transaction status lookup with
   idempotent commit, signed receipts if required, and bounded replay handling.
4. Operator review UI, independently verified resolution with immutable
   evidence, roles, metrics and alerts for stuck OPEN/PENDING records.
5. Queue leasing, fencing, backoff, crash and concurrency tests **only once**
   safe external status contract exists. Never retry card acquiring.
6. Full integration between the prepayment stable UUID, POS device journal
   and backend case/status protocol.
7. Fiscal/receipt/e-invoice, settlement and vendor hardware verification.

Business rules: BR-006/007/008/012/013 (DESIGN). Provider contracts OPEN.
`mobile-sales-new` remains a read-only historical reference; modern client
is `fac-pos-mobile`. No changes to identity-login.
