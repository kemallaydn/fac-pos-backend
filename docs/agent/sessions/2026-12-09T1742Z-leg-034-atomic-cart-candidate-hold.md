# LEG-034 | PostgreSQL atomic multi-line candidate stock holds (B1.37)

State: STARTED
Started UTC: 2026-12-09T17:42:11.222Z
Agent: ChatGPT via connected GitHub tools (no local clone)
Repo: `kemallaydn/fac-pos-backend`; branch: `feat/leg-034-atomic-cart-candidate-hold-20261209`
Observed backend main/base: `619aa8b0fa9813ac3394a13945f4dfb505c24bfc`
Observed mobile main: `99f4bc128756dbb970031649f115b2af1e83f6db`
Live open PRs: backend=0, mobile=0. Exact backend main CI #48330786896 SUCCESS, mobile JS+Source Contracts at main SUCCESS.
Related active issue: [LEG-034 backend #104](https://github.com/kemallaydn/fac-pos-backend/issues/104). Backend #178 was closed by repository owner on 2026-12-09T15:00:12Z; **do not reopen or imply acceptance**. External issuer/price/unit approval blocker [#207](https://github.com/kemallaydn/fac-pos-backend/issues/207) OPEN; mobile catalog/stock epic [#327](https://github.com/kemallaydn/fac-pos-mobile/issues/327) OPEN.

## Frozen legacy source evidence
`kemallaydn/mobile-sales-new/src/network/NetworkProxy.js@6e58d67e28e2383cfb5152a43b7ae5d874d92718` `fakePLU.stockBarcode.quantity` is present but **has no proven inventory/availability semantics**; `getItem` is lookup and `DBModule.getItem` native inventory is vendor-dependent. Do not infer from these that checkout or reservation is authorized.

## Narrow scope and acceptance
Extend only dormant V56+V57 `SIMULATION_ONLY_UNVERIFIED` PostgreSQL concurrency proof with **atomic, single transaction multi-line basket holds** (B1.37). Prevent partial basket reservations when one line is insufficient, serialize shared product rows in canonical sorted order across backend instances to avoid opposite-order deadlock, provide durable idempotent success/denial replay, forbid cross-merchant/store and duplicate scope lines. Persist immutable candidate batch/line receipts; for successful lines use existing V56 receipt/finality/V57 hold state behavior IN ONE JDBC transaction. Real PG16 Testcontainers tests: two cashiers reverse line order, one final atom; partial-basket rollback, denial replay after restock, cross-scope/duplicate/invalid input, same-request race, distinct request same batchId, single-item interop and audit of final balance. Preserve existing endpoints and migrations, no replacement or mutation of V56/V57 SQL.

## Not authorized
No production Spring bean/controller or production DML grant to candidate tables, no merchant-approved opening stock, verified unit/price/tax, stock-publishing endpoint, PSP/TMS/fiscal actions, quote, payment retry, automatic release on UNKNOWN, approval or terminal/device evidence. No real checkout enablement.
Current tests: NOT RUN; require exact HEAD GitHub Java25 Maven + PostgreSQL16 Testcontainers full CI SUCCESS before SHA-locked merge. Real device/PSP/fiscal/staging NOT RUN.

## Work plan
1. Commit this START checkpoint.
2. Implement V58 batch schema, unregistered JDBC helper and defensive test coverage.
3. Update migration production-role boundary, docs, project status and implementation plan; open linked PR; wait exact-head CI and fix failures before merge.
4. END / PAUSE checkpoint on branch with outcomes, PR, blocking external gates.
