# FAC POS | B1.30 candidate stock event replay

State: PAUSED_CI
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

## Implemented
- src/main/java/com/fac/pos/inventory/model/StockMovementReplay.java
- src/test/java/com/fac/pos/inventory/model/StockMovementReplayTest.java
- docs/POS_ARCH_003_B130_STOCK_EVENT_REPLAY.md and PROJECT_STATUS.md

## Validation
Local Java/Maven, PostgreSQL, Android, device/staging NOT RUN. Exact PR-head backend verify queued after PR creation; do not report PASS until verified. No production feature flag or real inventory authorization.

## Next
1. Check exact-head Java25/PostgreSQL16 CI.
2. Fix failures or SHA-locked squash only after SUCCESS and clean mergeability.
3. Preserve external approval blockers #178/#327/#207.

## 2026-12-08 follow-up
Before finishing CI, review found unbounded event-list traversal. Added MAX_EVENTS=1000 fail-closed guard and boundary tests for exactly 1000 vs 1001 events. Previous CI run #48053729365 belongs to an older PR HEAD and must NOT count for the new commit. Requires new exact-head CI SUCCESS; no runtime or production admission.
