# LEG-034 B1.40 | Atomic full-basket FULFILL versus RELEASE candidate
State: STARTED
Date: 2026-12-10 UTC
Agent: ChatGPT GitHub connector; no local checkout
Branch: feat/leg-034-b140-atomic-basket-settlement-20261210
Backend baseline: d38dfa5937487d356cdb9db9df0347094fa35a46
Mobile baseline: 99f4bc128756dbb970031649f115b2af1e83f6db
Prior #266 main CI #48522336665 SUCCESS; #267 exact-head CI #48522687963 SUCCESS and merged. New main CI #48527024636 IN_PROGRESS.
Tracking: LEG-034 #104 historic CLOSED without actual stock authority; #207 and mobile #327 external gates.
Goal: extend historical V59 immutable batch release table additively to support FULFILL under the same unique request/batch namespace; reuse one transaction implementation, explicit merchant/store and action, preserve RELEASE wrapper. All untouched holds only; both actions mutually exclusive. No rewriting applied migrations.
Scope: SIMULATION_ONLY_UNVERIFIED, no Spring bean/API/runtime write grant, signed quote, verified merchant stock/unit/price/VAT, payment UNKNOWN decision or real PSP/fiscal/device.
Tests planned: actual PG16 full fulfill/replay, wrong action on request, concurrent release versus fulfill, stale second line rollback, SQL outcome/action/evidence checks, production boundary V60.
Local JVM/Postgres/device/provider NOT RUN. Exact-head full Java25/PG16 CI mandatory before squash.

## CHECKPOINT | SOURCE READY / PAUSED_CI
- V60 migration commit 553334e14809a2b4c23932c386b9e2aa3c5082be; shared JDBC settlement fe594b11421147dfd1d081807b2a891a7e5d9f2c; compatible release facade d16c9342d972583c17e41dc19073486120b9786a; four new PG16 tests 6cb6c97b901e75063f787fdc9e4fb613d48a8889; production boundary c86456e624dc8a6988a05749fb8eb6e11212fa28.
- Existing V59 data and table names retained; no changes to applied migrations or new app grants. One request/batch namespace for both actions.
- Prior #267 merged after exact-head CI SUCCESS; main #48527024636 IN_PROGRESS at checkpoint. Local Java/Postgres/device/provider NOT RUN. Next: open PR, verify exact-head full CI, fix errors if necessary, merge only on SUCCESS. No payment decision/UNKNOWN mapping or actual stock authority.
