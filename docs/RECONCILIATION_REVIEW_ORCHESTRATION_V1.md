# POS-BE-063 | Atomic independent-session HOLD review (PROPOSED, dormant)

## Problem and behavior

The POS-BE-062 token/session verifiers were separate from the POS-BE-059 decision
transaction. Checking a session only before waiting for the reservation lock would
allow a revoked, expired or changed proof to reach the decision append.

`ReconciliationReviewDecisionCoordinator` now composes the existing verifiers with
the journal. It independently verifies both access tokens, requires distinct
identity IDs and session IDs, and snapshots those exact bindings for one synchronous
call. The journal no longer accepts raw requester/reviewer identity strings.

The package-private journal requires a `ReviewProof` callback. The coordinator is
its sole production composition caller. The callback verifies both tokens again,
rejects identity/session replacement, and rechecks active sessions, exact OPEN
case, RESERVED sale and current store permissions through the existing admission.
The resulting entire review context must remain identical.

All three callbacks execute inside the decision transaction:

1. Before any sale/request lock or mutation.
2. After the exact sale reservation and request have been locked.
3. After the decision and audit append, before returning from the transaction.

A failed final callback rolls back both inserts. An exact replay also requires all
three fresh proofs, produces no new audit, and returns the original decision time.
Conflicting actor/decision/evidence/scope fails. A new decision also rechecks request
expiry and positive-HOLD observation freshness after the final callback.

Tokens exist only as call arguments and a short-lived synchronous callback; they
are not logged, returned, retained in coordinator fields, or stored in the journal.
No shared `identity-login` library code is modified.

## Boundary and remaining dependencies

The coordinator and journal are package-private and are not Spring beans. This PR
adds no HTTP endpoint, scheduler, enabled flag, database grant or migration.
`APPROVE_HOLD` acknowledges continued HOLD. `REJECT` also keeps the case OPEN and
the sale RESERVED; neither permits settlement, retry, cancellation, refund, fiscal
issuance, device release or case closure.

Repeated access-token/session verification does not prove recent password
reauthentication. It detects loss of authority at the specified checks; it does not
serialize unrelated session revocations or claim a distributed atomic commit with
an external identity service. A future enabled workflow still requires reviewed
independent authentication/session policy, HTTP admission, production database
privileges and trusted provider evidence. The UI must not send a client-supplied
identity as proof or persist a second user's credential.

## Verification

- Six coordinator unit tests cover independent proof revalidation, self-review,
  reused sessions, missing proof, identity/session replacement, token revocation
  and permission loss. They run in the existing pre-Docker unit CI stage.
- Four PostgreSQL integration tests cover loss of proof after locks, failure after
  both inserts for each outcome, exact replay/conflicting decision, unchanged
  OPEN/RESERVED/HOLD state, and context drift with atomic rollback.
- Existing expiry, stale observation, exact replay and immutable journal tests
  use an explicit test proof callback after removal of the raw identity API.
- Local Maven/Java25/PostgreSQL execution was **NOT RUN** in this workspace:
  Maven is absent and only Java21 is installed. Exact-head GitHub Actions remains
  the verification gate; no successful run is claimed at authoring.

Sources: POS-BE-055 admission, POS-BE-059 V35 decision journal, POS-BE-062 published
`identity-login` v1.0.0 token/session adapters, backend main
`f8b7175b9b76a3beba8c38b870289180890c71c6`.
