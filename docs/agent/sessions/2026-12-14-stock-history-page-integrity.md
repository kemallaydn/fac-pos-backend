# POS-ARCH-003 | Historical observation page integrity

## STARTED | 2026-12-14 UTC

Connected GitHub editor, no local checkout. Backend #304 verified 991/991 Java/PostgreSQL and merged b0862e360d986d722bc74bdfd706963a1c5f46e4; post-merge Verify separate. Mobile #438 repaired TS7023, exact head b57481c9ceeaa681e194d366f2eddb5b1da31826 requires fresh JS/Source Contracts. Refs historical stock observation #178, no withdrawn ERP scope. Existing service checks returned merchant/store/status and exact dimensions but forwards duplicate IDs, oversized slices or short slices that advertise continuation. Add fail-closed shared page validation and service regression tests for filtered/unfiltered reads, preserving valid terminal and bounded page-1000 semantics. No API shape, DB migration, stock availability/financial authority, flags or production change. Local Java/PG/device/staging NOT RUN. Plan: implementation, regression tests, PROJECT_STATUS, exact-head CI PR.
