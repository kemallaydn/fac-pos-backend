# POS-ARCH-003 B1.29 | Scoped stock movement arithmetic proof

**Scope: source-only mathematical candidate. NOT inventory implementation or production acceptance.**
Backend epic [#178](https://github.com/kemallaydn/fac-pos-backend/issues/178), mobile [#327](https://github.com/kemallaydn/fac-pos-mobile/issues/327), external policy [#207](https://github.com/kemallaydn/fac-pos-backend/issues/207).

## Pure transition semantics

`StockMovementArithmetic` has no Spring annotation, HTTP, database persistence, migration, privileged query, feature flag or runtime call site. It is not a point-of-sale stock oracle. It uses integer quantity atoms, a mandatory immutable merchant/store/product/unit scope, and hypothetical `onHandAtoms`, `reservedAtoms` values with invariant `0 <= reserved <= onHand <= 10^12`.

The five candidate transitions are:
- RECEIVE: add atoms to on-hand, keep reservations.
- DISPATCH: subtract only currently unreserved atoms from on-hand.
- RESERVE: increase reserved atoms without increasing on-hand.
- RELEASE: decrease reserved atoms without changing on-hand.
- FULFILL_RESERVED: subtract the same reserved amount from both on-hand and reserved.

Each transition enforces positive bounded atoms and EXACT equality of merchant, store, product and unit identities. Invalid scope, underflow, overflow, over-release, over-fulfillment and dispatch/reserve above available are errors. All calculations are exact signed longs without floating-point.

## What remains explicitly missing

There is NO official product-unit relationship, no verified unit scale/metrology, no versioned stock movement ledger, no authoritative starting balance, no operator permission admission, no SKU/lot/serial/expiry policy, no concurrency lock/transaction/isolation, no durable reservation key/TTL/release, no audit/idempotency/failure recovery, no reconciliation from unverified count proposals, no integration with price, sale or fiscal transactions, and no hardware/staging proof. Mathematical consistency alone cannot authorize stock or real checkout.

## Next acceptance gates
1. Obtain merchant-approved unit and inventory rules without treating `PROPOSED_UNVERIFIED` data as approved.
2. Design and implement an independently authorized, transactionally serialized immutable stock journal with idempotent hold/commit/release, versioning, audit and real PostgreSQL concurrency tests.
3. Attach signed authoritative quote, terminal/store authorization, device/provider tests and explicit production approval separately.

JUnit checks are source characterization only. Require exact PR HEAD Java25/PostgreSQL16 full CI SUCCESS before source-only squash; keep #178/#327/#207 open.
