# POS-ARCH-003 | Historical stock observation dimension index

## STARTED | 2026-12-14 UTC

Connected GitHub editor; no local checkout. Backend main `3c91cb5c94376671e9408883f96b75ccb79b5f7b` (#302 exact-head Verify 988/988 SUCCESS; main Verify 49279042773 still running at baseline). Mobile #436 merged `e6410339e1fac10b0917dbf2a82951cecef7dac8` after exact-head 2091/2091 and Source Contracts SUCCESS. Both PR queues cleared. Ref #302 / POS-ARCH-003 #178 and mobile #327, not full epic acceptance. V47 existing merchant/store/createdAt/id history index supports unfiltered reads; exact product/unit filter added by #302 has no dedicated compound index. Add V63 nonunique full index on merchant/store/product/unit/status/created_at DESC/id DESC, retain V47 index. PostgreSQL metadata and deterministic equal-timestamp paginated isolation test; production-profile migration and default-OFF denial assertions retained. No query API or data changes, no performance claim without measured plans/representative data. Production index build requires approved maintenance window. Full local Java/PG/device/staging NOT RUN; exact-head full Verify required.

## PAUSED_CI

V63 SQL `3cc01380`, real PG metadata/tied-order/isolation regression `5a8bfc06`, production-profile checks `8e3de4ee`, latest migration assertion `864ea179`; status updated. No V47 rewrite, API or data semantics change. Full local Java/PG/device/staging NOT RUN. Require exact-head Verify SUCCESS and current-base check before squash; production index build only in approved maintenance window. No measured performance claim.
