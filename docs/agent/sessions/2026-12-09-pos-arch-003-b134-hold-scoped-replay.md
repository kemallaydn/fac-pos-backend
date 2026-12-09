# POS-ARCH-003 B1.34 | Hold-scoped candidate stock reservation replay

## START | 2026-12-09T13:44:41.474Z | STARTED

- Repo: `kemallaydn/fac-pos-backend`; branch: `feat/pos-arch-003-b134-hold-scoped-stock-candidate-20261209`.
- Observed backend main: `70c05594062cb9fbd0514b856283e95be4ae89c5`, exact-main full Java25/PostgreSQL16 CI [#48314677877](https://github.com/kemallaydn/fac-pos-backend/actions/runs/48314677877) SUCCESS.
- Observed mobile main: `0eb60d228c6375871cee1cb87df41c00bd1eca17`, exact-main JavaScript [#48312455113](https://github.com/kemallaydn/fac-pos-mobile/actions/runs/48312455113) and Source Contracts [#48312455114](https://github.com/kemallaydn/fac-pos-mobile/actions/runs/48312455114) SUCCESS.
- Both repos had **0 open PRs** at START. No checked-out worktree exists through the connected GitHub editor. `SESSION_STATE.md` is stale by design (2026-11-28).
- Issue: [internal catalog / inventory epic #178](https://github.com/kemallaydn/fac-pos-backend/issues/178); mobile counterpart [#327](https://github.com/kemallaydn/fac-pos-mobile/issues/327); external official source/legal approval [#207](https://github.com/kemallaydn/fac-pos-backend/issues/207).
- Resumed from backend [#261](https://github.com/kemallaydn/fac-pos-backend/pull/261) and existing pure stock arithmetic B1.29 / aggregate replay B1.30.
- Current gap: B1.29 `StockMovementArithmetic` tracks only aggregate `reservedAtoms`; B1.30 `StockMovementReplay` rejects duplicate request UUIDs but a RELEASE/FULFILL_RESERVED operation has **no hold identity**. The arithmetic alone cannot reject releasing one hold's atoms using another hold or reusing a fully released hold ID.

## Scope and acceptance

- Add strictly **pure, in-memory, unregistered** `StockHoldCandidateReplay` with per-hold UUID and per-event request UUID, version CAS, exact merchant/store/product/unit scope, partial fulfillment/release and immutable zero-remaining tombstones. A failed evaluation returns no partial result.
- Reuse `StockMovementArithmetic.simulate` to keep on-hand, available and aggregate reserved invariants, but require **zero initial reserved balance** (no unverified opening holds may be fabricated). Immutable input snapshots, bound event count/quantity and revision overflow checks.
- JUnit covers legitimate interleaved holds, cross-hold overrelease despite enough aggregate reservation, duplicate request/hold ID, reopen after closure, unexpected scope/version, over-fulfill, mutable-input isolation and boundary conditions.
- Change only source-only inventory model, JUnit, documentation and status. **No Spring bean, controller, repository, SQL/Flyway, financial flags, quote issuer, approved inventory balance, stock hold API, checkout, payment, refund or provider.**

## Verification and release gates

- Local Java25/Node/PostgreSQL and actual Android/hardware/provider staging: **NOT RUN**. No claims about approval.
- Exact PR-head **FAC POS Backend Verify** Java25 full Maven + PostgreSQL16 Testcontainers SUCCESS required before SHA-locked squash to `main`; no merge while queued/failed.
- External merchant-approved inventory opening quantity, authoritative product-unit conversion and reservation business rules, signed source/quote, concurrency/restart persistence, actor/terminal authorization, fiscal/PSP/TMS and real hardware remain BLOCKED by #178/#207.
- NEXT 1) Commit model and adversarial JUnit. 2) Publish PR/docs and run exact-head CI. 3) Merge only with completed SUCCESS, record outcome or PAUSED_CI.
