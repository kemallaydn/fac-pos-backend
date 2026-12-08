# FAC POS | B1.30 candidate stock event replay

State: STARTED
As-of: 2026-12-08 UTC
Repo: kemallaydn/fac-pos-backend
Branch: feat/pos-arch-003-b130-stock-event-replay-proof-20261208
Starting backend main: 9c283b2d0cf75366e1cff388e9186dc7428524c7
Mobile main: 1ca7da9fc35a53e4def6a3fff319db315798794b
Issues: backend #178, mobile #327, external policy #207

## Objective
Test strict replay of an in-memory hypothetical stock movement stream over B1.29 candidate integer transitions. Require exact scope, unique request identifiers, ordered zero-based expectedVersion and fail-closed all-or-nothing mathematical replay. Never infer durable journal/idempotency, certified units, inventory quantities or selling authority.

## Non-goals
No Spring, SQL/Flyway, web controller, production flag, price, cart, payment or fiscal operation. Local Maven/staging/device NOT RUN. CI exact-head Java25/PostgreSQL16 required before merge.

## Next
Implement pure evaluator and JUnit regressions, document limits, open PR, verify CI.
