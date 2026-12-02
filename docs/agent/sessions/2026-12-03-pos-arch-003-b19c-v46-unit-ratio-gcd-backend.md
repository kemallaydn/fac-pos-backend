# FAC POS | POS-ARCH-003 B1.9c: PostgreSQL GCD invariant

**STARTED** 2026-12-03 UTC | GitHub connected editor
Issue: [#218](https://github.com/kemallaydn/fac-pos-backend/issues/218)
Repo: `kemallaydn/fac-pos-backend` | branch: `fix/pos-arch-003-b19c-v46-unit-ratio-gcd`
Base main: `fe5d4172d100186488a476ed595caae448ca6781`
Previous #217 PR HEAD and merge CI SUCCESS; latest main push run [46971472665](https://github.com/kemallaydn/fac-pos-backend/actions/runs/46971472665) was IN_PROGRESS when starting. Backend open PRs 0. The B1.9b #214 is CLOSED; official issuer/metrology #207 remains OPEN.

Scope: V46 replace misleading V45 `ck_unit_conversion_reduced` (currently positivity only) with built-in PG16 bigint gcd=1, validating historical rows without repair. Direct SQL PostgreSQL16 Testcontainers regression, production read-only role and version 46. No Java service/provider/mobile API or payment alteration.

CI: NOT RUN at START. Merge exact-head Java25/PostgreSQL16 CI green, conflict-free, squash with expected SHA. No real hardware/provider/legal acceptance.

## IN_PROGRESS | first source checkpoint
Implemented additive Flyway V46 CHECK, real PostgreSQL direct-SQL regression and production schema/privilege assertions; updated plan/status/architecture notes. No local Maven run; CI needed. No production flags activated.
