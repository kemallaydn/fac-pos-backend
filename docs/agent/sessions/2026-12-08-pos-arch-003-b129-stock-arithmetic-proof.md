# POS-ARCH-003 B1.29 stock movement mathematical boundary

State: PAUSED_CI
As-of: 2026-12-08 UTC
Agent: ChatGPT connected GitHub editor
Repository: kemallaydn/fac-pos-backend
Branch: feat/pos-arch-003-b129-stock-arithmetic-proof-20261208
Baseline backend main: a25bee424df0d04a8c6a08d2825423d2851e0de5
Companion mobile main: 1ca7da9fc35a53e4def6a3fff319db315798794b
Refs: backend #178, mobile #327, issuer #207

## Objective
Create a pure, unconnected candidate mathematical boundary for store-scoped stock movements (receive, dispatch, reserve, release, fulfill) using integer atoms and same merchant/store/product/unit identity. Constrain underflow/overflow, prevent dispatch of reserved units, and prove reversibility and conservation by JUnit. Does NOT create an inventory ledger, HTTP, database, service bean, real stock balances, reservation rights, unit certification, price, quote, or payments.

## Starting verification
Mobile PR #367 exact-head source checks SUCCESS, SHA-locked squash merged. Backend last main #253 verify SUCCESS. No local git working tree; GitHub branch created from exact main.

## Committed source and checks
- Pure non-bean `src/main/java/com/fac/pos/inventory/model/StockMovementArithmetic.java`.
- Pure JUnit `src/test/java/com/fac/pos/inventory/model/StockMovementArithmeticTest.java`.
- Exact scope and missing issuer/unit/ledger gates in `docs/POS_ARCH_003_B129_STOCK_ARITHMETIC_PROOF.md` and PROJECT_STATUS.
- Local Maven/Java25/PostgreSQL16, physical hardware, staging: NOT RUN. CI not yet reported successful; must verify exact PR HEAD after opening.

## Next
1. Add side-effect-free math and scoped JUnit tests.
2. Update source-only scope documentation and checkpoint.
3. Require exact-head Java25/PostgreSQL16/Testcontainers CI SUCCESS before merging. No external approvals inferred.
