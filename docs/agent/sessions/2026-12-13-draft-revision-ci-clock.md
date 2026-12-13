# POS-BE-018 | Draft revision CI fixture repair

## STARTED | 2026-12-13 UTC

Resumed #297 from [previous session](2026-12-12-draft-revision-exhaustion.md). Connected GitHub editor; no local checkout. Backend main `7640f9e4af40f93956f812292896999f81562450` Verify 48997513480 SUCCESS; mobile main `61358d1d1a4575bbf13dfa2f48d1d0debc59a8ef` source SUCCESS, JS in progress. #297 exact head `f0dfb58f9fbfe130e5b27ba05c7d7c646de3a8a9` Verify 48994355557 failed with one error in existing catalog snapshot fixture: `ck_pos_internal_product_dates` (`updated_at >= created_at`). #299/#300 old exact-head Verify SUCCESS, both behind current main. The fixture uses database wall clock for an update of a row created using JVM clock. Repair fixture with a row-relative monotonic timestamp; retain the lock, concurrent reader and post-commit assertions. No production source, migration, date constraint or financial/provider authority changes in this repair. Require full exact-head Java/PG CI; no local suite/device/staging.

## PAUSED_CI | 2026-12-13 UTC

Test-only fix `80e950cc`: advance persisted updated_at by one microsecond instead of using Docker wall clock; database check unchanged and concurrent snapshot assertions retained. No full local tests. Merge current main `7640f9e4` for exact-head Verify. Recheck all required workflows before squash; device/staging/provider gates unchanged.
