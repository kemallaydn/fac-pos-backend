# POS-BE-023 / POS-BE-002 #5 | Exact-scope draft history index

## STARTED | 2026-12-12 UTC

Connected GitHub editor; no local checkout. Backend main `825432d10a1b5e15da768f73b91ab8cc76761873` Verify 968/968 SUCCESS, latest schema V61; #297 and #299 queued, #298 full Maven/PG running. Mobile main `1af122df4c01191378e1af860e4fc35d2ecc459d` after #422 exact-head 2039/2039 Jest and source SUCCESS; main verification queued/running, #424 merged-head checks queued. POS-BE-023 own draft history uses equality on merchant/store/terminal/author and descending (updated_at,id) exclusive keyset, but V16 index omits terminal and UUID ordering. Add a new additive V62 B-tree index matching all four equality predicates and both order keys; retain V16 index for rollback/compatibility. No query/DTO changes, no privilege, data rewrite, financial or production activation. Verify exact index metadata and production migration version, and same-timestamp/foreign terminal behavior with a PostgreSQL fixture. No latency benchmark or production migration claimed; index build needs normal migration window on populated table. Local Java/PG/device/staging NOT RUN; exact-head Verify required.

## PAUSED_CI

V62 migration `a45de7cb`, production boundary verification `3875381a`, and PostgreSQL history/index regression `263034e5` committed. Additive nonunique index, old index retained. No query or DTO changes, no data or privilege changes. No local full Java/PG, device, staging, benchmark or production migration performed. Next: open PR, exact-head FAC POS Backend Verify SUCCESS before squash, verify main separately. Operator-approved migration window needed for index build; no runtime authority granted.
