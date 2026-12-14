# POS-ARCH-003 | Explicit filtered-history response contract

## STARTED | 2026-12-14 UTC

Connected GitHub editor; no local checkout. Backend main 6104031c9290db5bb540273cf1da25a589747f64, #303 989/989 exact-head Verify SUCCESS, post-merge run 49285372367 last observed in progress. Mobile main e6410339e1fac10b0917dbf2a82951cecef7dac8 green; independent mobile #437 head 6de4d498da0b486d873b8404c0bab4c07eeddbae awaiting CI. Existing #302 optional filter query leaves response shape unchanged, so old servers may ignore both selectors and matching/empty rows cannot prove supported filtering. Add X-POS-Stock-History-Filter: exact-product-unit-v1 only on successful authorized filtered GET after service return (including empty pages). No new body fields, unfiltered headers, query/write, migration, flag or stock/financial authority. This is a server contract/version marker, not proof of complete immutable history or real inventory. OpenAPI, controller unit and real JWT/PG contract coverage. Companion mobile verification separate after backend merge. Full local Java/PG/device/staging NOT RUN; exact-head Verify required.

## PAUSED_CI

Controller, unit and JWT/PG assertions, OpenAPI schema/test, API contract and status committed. No body changes. Full local Java/PG/device/staging NOT RUN. Require exact-head Verify and current base before squash. After merge, implement companion mobile marker validation; no automatic fallback. No production/financial activation.
