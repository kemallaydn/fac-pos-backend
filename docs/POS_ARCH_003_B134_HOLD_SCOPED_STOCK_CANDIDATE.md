# POS-ARCH-003 B1.34 | Hold-scoped stock reservation candidate replay

**Status: SOURCE-ONLY, IN-MEMORY PROPOSED MODEL. NOT AUTHORITATIVE INVENTORY, CHECKOUT OR FINANCIAL APPROVAL.**

Parent: [internal POS catalog and inventory #178](https://github.com/kemallaydn/fac-pos-backend/issues/178); mobile [#327](https://github.com/kemallaydn/fac-pos-mobile/issues/327); official issuer/unit/legal price and inventory approval [#207](https://github.com/kemallaydn/fac-pos-backend/issues/207).

## Source-derived gap

`StockMovementArithmetic.State` safely tracks proposed `onHandAtoms` and `reservedAtoms` per merchant/store/product/unit. `StockMovementReplay.Event` has `requestId`, `expectedVersion`, kind and atoms but **no hold/reservation ID**; releasing one hold by consuming other reserved atoms is therefore indistinguishable at the aggregate boundary. These sources are *not* an approved stock ledger and cannot be used as proof of available sale stock.

## Candidate model

`StockHoldCandidateReplay.evaluate(initial, initialVersion, events)` is pure, unregistered and bounded to 1,000 immutable candidate events per invocation. It reuses the existing exact integer `StockMovementArithmetic.simulate`, with a separate, explicit immutable hold ledger.

- `Event(requestId,holdId,scope,expectedVersion,action,quantityAtoms)`, with `Action.PLACE | RELEASE | FULFILL`. It demands positive atoms within the model's 10^12 limit, exact four-dimensional scope, unique event UUID, and contiguous version CAS. A second request UUID never silently replays a previously attempted action.
- `PLACE` consumes available atoms into the **specific hold**; cannot exceed availability or reuse a hold ID, including a closed hold.
- `RELEASE` decreases **that hold's** remaining and total reserved, but does not change on-hand. `FULFILL` decreases **that hold's** remaining, reserved and on-hand by the same exact amount. Both support bounded partial consumption but reject over-release or over-fulfillment even if other holds have sufficient reserved quantity.
- `Hold(originalAtoms,remainingAtoms,releasedAtoms,fulfilledAtoms)` enforces `original = remaining + released + fulfilled`. Closed holds (`remaining = 0`) remain as **tombstones**, with no ID reuse.
- `Result` defensively copies the immutable hold map, returns the original simulated stock `State` and resulting version, and checks that sum of all remaining holds equals aggregate reserved atoms. Invalid events throw; no partially mutated input or successful partial result escapes.
- **Opening reservation MUST be zero.** Starting from unknown aggregate reserved atoms cannot reconstruct which hold owns them. A real restart/reconciliation would need trusted persisted opening hold records, not inferred values or unverified count proposals.
- The opening `onHandAtoms` remains hypothetical, never a verified warehouse balance. Other stock movement types (RECEIVE, DISPATCH, ADJUST) are **not handled** by this candidate hold-only lifecycle. Real expiry/TTL, partial refunds, lot/scale conversions and authorized reversal require separately approved business rules.

## Synthetic regression evidence

`StockHoldCandidateReplayTest` covers two interleaved holds, partial release and partial fulfillment with exact on-hand conservation, cross-hold over-release/fulfill denial, closed-hold reuse, duplicate request ID, stale/gap version, cross-merchant/store/product/unit scope, unknown hold, over-reserve, unknown opening hold, bounds/nulls, version exhaustion, 1,000-event limit, and immutable results. These are synthetic JUnit tests, **not** real merchant, terminal or inventory provider fixtures.

## Explicitly not delivered

No Spring bean, controller, HTTP, Flyway, SQL row locks, persisted journal, transactional idempotent replay receipt, durable hold lease, stock adjustment approval, actual SKU/unit certification, signed quote, price/tax, checkout, payment, PSP/TMS/fiscal, feature flag, production migration or Android hardware interaction. Production remains OFF where it was OFF. Neither this model nor a passing test grants release authorization.

**Next real gate:** Independently approved merchant/store/product/unit opening stock, unit/weight conversion and legal business policy; design durable append-only per-hold ledger and actor/terminal authorization with real PostgreSQL serializable/concurrent hold/release/fulfill evidence; only afterward integrate with signed authoritative server quote and fiscal/provider acceptance.

Require **exact PR HEAD** full Java 25 + PostgreSQL 16/Testcontainers CI SUCCESS before a source-only merge. Keep parent issues #178 / #327 / #207 OPEN.
