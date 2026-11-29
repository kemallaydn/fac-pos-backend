# POS-BE-006: Durable sale idempotency reservation (internal-only)

Status: IMPLEMENTED IN BRANCH, NOT RELEASED, NOT A PAYMENT SYSTEM.
Baseline: `fac-pos-backend` main `ebaf2fec066141f84adb31cd8e5c03974f920a40`.

## Scope and purpose

This is the **server-side** reservation foundation for a stable sale
`clientTransactionId`. It does not post a sale, perform a card/acquiring
operation, issue a receipt, or accept untrusted offline financial events.

- `V8__sale_idempotency_reservations.sql` persists immutable merchant-scoped
  transaction keys and a digest with a composite merchant/store/terminal FK.
- `SaleIdempotencyKeyRepository.insertIfAbsent` uses PostgreSQL
  `ON CONFLICT (merchant_id, client_transaction_id) DO NOTHING` to serialize
  concurrent submissions through the database uniqueness guarantee.
- `SaleIdempotencyService.reserve` first authorizes the active merchant,
  store, member, assigned terminal and valid terminal activation evidence
  via existing `requireActiveTerminalForSale`. This includes trusted key
  and provider credential expiry checks.
- Identical payload digest + scope: return the previously allocated server
  reservation ID with `duplicate=true`.
- Same client transaction UUID reused for another store, terminal or content:
  fail with `SaleIdempotencyConflictException`. Never overwrite the winner.
- Same UUID used by *different* merchants: separately scoped rows, without
  disclosing cross-merchant existence.
- Only `RESERVED` state exists. This is NOT a completed sale and not an
  entitlement to start payment. No TTL or automatic deletion is configured.

## Safety switches

The internal service requires `FAC_POS_SALE_RESERVATION_ENABLED=true`;
default false. No HTTP controller or OpenAPI financial endpoint is added.
No changes to the shared identity-login library or to the legacy
`mobile-sales-new` reference repository.

Even when the switch is enabled, terminal activation is still independently
gated by verified device key and provider receipt evidence. Real terminals
and authorized provider connectivity must be verified separately.

## Security requirements for subsequent integration

1. The client creates a strong, stable random transaction UUID **before**
   acquiring/payment begins and persists it across crashes and restarts.
2. The future server endpoint authenticates an identity-login principal
   and independently resolves merchant/store/terminal rights, device proof
   and trusted current activation. Do not authorize from headers/claims alone.
3. The server validates the complete sale document, price, currency,
   amount units, VAT and item ownership, then **computes the fingerprint
   from its own canonical document representation**. Never accept a
   client-supplied digest as truth.
4. The reservation must be bound to the payment state machine and a
   transactionally persisted delivery/outbox record before any provider
   action. A reserved key is not authorization to repeat the card charge.
5. After provider uncertainty, query provider status and reconcile. Never
   infer decline from timeout. Implement server replay/read outcome
   retrieval only after merchant/terminal access is rechecked.
6. Add immutable audit and explicit retention policy before progressing
   reserved operations to real financial state transitions. Keep ledger
   identity separate from the temporary mobile receipt code.
7. Add PostgreSQL concurrency test (two independent connections), native
   POS device replay tests, provider fixtures and signed terminal transport
   before any financial endpoint or public SDK exposure.

## Tests in this branch

- `SaleIdempotencyServiceTest`: disabled gate, authorization denial,
  fresh reservation, identical replay, mismatched content, cross-terminal
  and cross-store replay, malformed digest, missing stored row.
- `SaleIdempotencySchemaTest`: PostgreSQL16 Testcontainers + Flyway V1-V8,
  duplicate suppression, tenant FK scope, immutable first digest, CHECK and
  a two-connection concurrent insert race.
- `SaleIdempotencyRepositoryIntegrationTest`: Spring Data/Hibernate real
  PostgreSQL `INSERT ... ON CONFLICT` query and entity round trip.

Verified feature commit `ebf0ee5852a8bf2cc70a0b64b94371d8bf0b13df`:
[Actions #43761953330](https://github.com/kemallaydn/fac-pos-backend/actions/runs/43761953330),
**109 tests / 0 failures / 0 errors / 0 skipped; BUILD SUCCESS**.
No actual payment, POS device, provider calls, or production deployment tested.

## Contract status

- **DESIGN:** stable UUID, tenant-wide idempotency, `RESERVED` state.
- **OBSERVED:** legacy TMS `TMS_0000` success, native library and HTTP modes.
- **OPEN:** amount scales, currency, VAT, authorized vendor contracts, provider
  status lookup, fiscal delivery and settlement. None is invented by this PR.

Next: POS-BE-007 transactional outbox and server reconciliation, then
POS-INT-003 with `fac-pos-mobile`. Do not use the legacy mobile app as the
new production runtime.


## LEG-141 | Original POS actor-bound internal UUID replay fence (2026-11-29)

- [LEG-141 backend issue #145](https://github.com/kemallaydn/fac-pos-backend/issues/145): a stable client transaction UUID already has a tenant-wide PostgreSQL uniqueness constraint and immutable first digest/store/terminal/`created_by_user_id`. The existing `SaleIdempotencyService.reserve` now requires **same original server-authorized actor** on every same-UUID replay as well. This prevents a second authorized cashier at the same store and terminal from adopting a prior actor's transaction reservation. Exact same actor+scope/digest returns the first ID; other-actor, inconsistent stored merchant/UUID/state/actor or null ID rejects with generic `SaleIdempotencyConflictException` (no owner/digest disclosure). The source of `actor.userId` is the checked server-side `requireActiveTerminalForSale`, never client-supplied metadata.
- `SaleIdempotencyServiceTest` adds other-cashier exact replay, corruption/null identity/state and inserted-row mismatch tests. `SaleIdempotencyRepositoryIntegrationTest` adds a second legitimate POS user and confirms another actor's INSERT ... ON CONFLICT does not overwrite first author/digest in PostgreSQL16. [Verified legacy characterization, proof and explicit open gates](LEG_141_ORIGINAL_ACTOR_IDEMPOTENCY.md). No schema migration, public API, change to retention/idempotency key lifetime, payment/provider invocation, owner transfer or real financial authority.
- Original POS-BE-006 text above is a historical source checkpoint; this section supersedes its statement about exact replays by requiring the original actor too. LEG-141 is **P partial internal reservation protection**, NOT full production transaction idempotency; future audited handover, mobile stable-ID/restart flow, signed provider evidence/staging/security review and PSP/TMS/fiscal acceptance remain OPEN.
