# POS-ARCH-003 B1.30 | Candidate stock event stream replay

**Status: SOURCE CHARACTERIZATION ONLY. NOT a real inventory ledger or production stock admission.** Backend #178, mobile #327, issuer #207 stay OPEN.

## Candidate in-memory replay

`StockMovementReplay.evaluate(initial, initialVersion, events)` applies B1.29 exact integer transitions to an ordered, finite hypothetical event list (maximum 1,000 events per evaluation). Oversized lists are rejected before traversal; this is a local computational bound, not an authorization, rate limit or durable replay policy. Each event carries UUID `requestId`, exact merchant/store/product/unit `scope`, `expectedVersion`, `kind` and positive bounded `quantityAtoms`. Every expectedVersion must equal the immediately preceding candidate version. Repeated request UUIDs (even exactly identical repeats) are rejected, not silently re-applied. Overflow, invalid quantities, gap, stale expectedVersion and mixed scope fail closed with no successful result. State records are immutable and no mutation is published before the full evaluation succeeds.

This is not real idempotency or an authoritative stock balance: a replayed duplicate UUID is REJECTED, whereas an actual durable API would need an explicit persisted request identity and matching-payload replay receipt in a database transaction.

## Explicitly absent

No Spring bean, controller/API, Flyway table, persisted movement ID, unique database constraint, row locking or serializable transaction, merchant/terminal authorization, independently verified product-unit policy, adjustment approvals, lot/expiry, reservation TTL, retry/recovery, outbox, price/tax, settlement or fiscal. No calls from cashier/mobile. All unverified stock proposals remain independent observations and may not be included as opening stock.

## Gates before any real inventory system

Independently approve store/product/unit authority and stock initialization. Design append-only movement journal with uniqueness, tenant/store/product/unit constraints, expected revision CAS, transactional balance projection and concurrency tests against PostgreSQL 16. Add authenticated role/terminal checks, audit and reversal semantics. Only after tests and external sign-off bind to a signed authoritative quote and sale. Production feature flags remain OFF.

Exact PR-head Java 25/PostgreSQL16 Testcontainers CI SUCCESS required to merge this source-only slice; Android, scanner, merchant staging and real stock acceptance NOT RUN.
