# POS-ARCH-003 B1.31 | Immutable candidate inventory-event evidence

State: PAUSED_CI
Date: 2026-12-08 UTC
Repository: kemallaydn/fac-pos-backend
Branch: feat/pos-arch-003-b131-immutable-stock-candidate-journal-20261208
Base main: 9c283b2d0cf75366e1cff388e9186dc7428524c7
Related: backend #178, mobile #327, external unit/issuer policy #207

Goal: create an isolated PostgreSQL 16 append-only unverified candidate inventory-event evidence table, enforcing merchant/store/product/unit FK, unique request UUID, scoped monotonic VERSION uniqueness and database immutable delete/update/truncate boundaries. Do not add a Spring bean, controller, runtime writer, balance or sale API. Production app remains SELECT-only under independent migrator role.

Starting CI: backend #255 HEAD 96e04e71808c117a964bc661b09a3d59dcd960ae still testing; no dependency on this pure migration slice. No local Java/PostgreSQL test performed. Exact PR-head CI required.

Next: implement V54 migration, integration negative tests, production-role boundary, documentation, PR and CI verification.

## Implemented checkpoint
- V54 candidate events migration, scoped FK, checked version/kind/atoms, immutable evidence triggers; no runtime grants.
- PostgreSQL integration test cases in InternalStockCountProposalIntegrationTest; production runtime-role check and Flyway max version 54.
- Source-only status doc and PROJECT_STATUS updated. Local Maven/Java25/PostgreSQL16, staging/device NOT RUN.
- CI must be verified at exact final PR head before SHA-locked merge; avoid claiming stock availability or actual ledger delivery.
