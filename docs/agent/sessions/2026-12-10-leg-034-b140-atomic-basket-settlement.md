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
