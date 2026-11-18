# POS-BE-007B: Read-only operator inventory and independent status probes

Status: **DRAFT / INTERNAL ONLY / DEFAULT OFF**.
Stacked on `feat/pos-be-007-reconciliation-outbox` (PR #20),
which is itself stacked on POS-BE-006 (PR #19).

## Scope

This branch adds the following internal service contracts, without HTTP endpoints:

1. `SaleReconciliationInventoryService.listOpen`: verified `VIEW_REPORTS`
   permission in an active merchant/store, bounded page sizes (1–100), stable
   `createdAt DESC, id DESC` ordering, and OPEN cases only. Returns case
   ID, reservation ID, reason, current OPEN state and timestamp; never raw
   sale/customer/card data.
2. `AcquirerStatusProbe`: independent read-only acquiring inquiry port with
   `CAPTURED | DECLINED | PENDING | UNKNOWN` observations.
3. `TmsStatusProbe`: separate read-only TMS inquiry port with
   `RECORDED | REJECTED | PENDING | UNKNOWN` observations.
4. `ReconciliationProbeContext`: immutable **server-resolved**
   merchant/store/terminal, client transaction UUID and reservation ID.
   Client headers and supplied payment status are not trusted.
5. `SaleStatusInquiryService.inquire`: checks verified `VIEW_REPORTS`
   authorization, tenant/store/case scope and original reservation binding
   **before** any provider probe. Calls each adapter once with the same
   server-resolved context. Nulls, timeouts and runtime provider failures
   become `UNKNOWN` individually; the other provider can still be queried.
   Returns two independent observations and `manualReviewRequired=true`
   unconditionally.
6. `DisabledReconciliationProbeConfiguration`: zero-network default
   adapters for both ports return `UNKNOWN`. A real implementation must
   independently authenticate provider status and correlate its provider
   reference to the merchant, terminal and transaction. **No real provider
   adapter or credential is included.**

## Deliberate safety gates

- `FAC_POS_SALE_STATUS_PROBE_ENABLED=false` by default; inquiry rejects
  before repository/probe access. Case inventory uses the existing
  `FAC_POS_SALE_RECONCILIATION_ENABLED=false` gate.
- `VIEW_REPORTS` is read-only and does not imply `SELL` or `REFUND`.
- No acquiring start/capture/cancel/refund, TMS submit, receipt printing,
  reconciliation case resolution, outbox publication or retry.
- A returned `CAPTURED` observation is NOT evidence that TMS recorded a
  sale; `RECORDED` is NOT evidence that acquiring captured a payment.
- A returned `DECLINED` or `REJECTED` is not permission to retry a
  charge, because other financial operations may already have succeeded.
- Even matching observations **never** auto-close the OPEN case. A future
  independently verified, signed/audited resolution policy is required.
- No network calls occur while a database transaction is held by the inquiry
  service. No raw provider response/PII is returned in its result.

## Validation

- `SaleStatusInquiryServiceTest`: disabled flag, authorization, scope,
  missing case/key, cross-terminal, unknown, timeout, nulls, probe-once
  and independent acquiring/TMS states.
- `SaleReconciliationInventoryServiceTest`: bounded pagination,
  deterministic sort, denied viewer and disabled gate.
- `SaleReconciliationOutboxIntegrationTest`: real PostgreSQL16
  merchant/store isolation for OPEN case inventory in addition to V9 outbox
  rollback tests.
- Full CI result must be verified before merge.

## Unresolved dependencies

1. No authoritative provider transaction reference exists in the current
   reservation schema. A client UUID is insufficient to query a bank/TMS.
   Future financial integration must bind verified provider references
   under the correct merchant/terminal scope.
2. No real vendor-approved read-only inquiry endpoint or signed response
   schema is known. Both default adapters remain `UNKNOWN`.
3. No operator HTTP endpoint/UX, stable mobile auth/terminal transport,
   cryptographic evidence record, financial amount/tax contract, settlement
   or offline synchronization receiver exists yet.
4. A true outbox worker with safe leasing/fencing and verified provider
   idempotency needs a separate implementation. Do not retry a card charge.
5. Provisional OWNER/MANAGER/AUDITOR `VIEW_REPORTS` roles must be
   confirmed by product/business policy.

No changes to the legacy `mobile-sales-new` reference or the shared
`identity-login` library.
