# LEG-016 #100 / LEG-017 | Consistent category identity read admission

## STARTED | 2026-12-12 UTC

Connected GitHub editor; no local checkout. Backend main `825432d10a1b5e15da768f73b91ab8cc76761873` Verify pending; #297 queued. Mobile main `e8e298003965433a3d5035a6be6a9e388e14b038` Verify pending; #422/#423 queued. Frozen Home/Small/index.js lines 132–141 and 148–163 loads categories/product identities; no approved routing/financial authority inferred. V48 category display-name constraints and V36 product description constraints are weaker than current UTF-16 label admission in some historical/import cases. #295 already rejects invalid persisted descriptions in internal catalog list/search/barcode lookup. Apply the same admission to proposed category list receipts and reverse category product identities; reject rather than normalize or silently truncate. No schema, authority, flag, provider, price, inventory or financial changes. No repair/deletion of immutable category history. Unit and actual PG fixture regressions; full local Java/PG/device/staging NOT RUN; exact-head Verify required.

## PAUSED_CI

Service 4888d7e5, two unit regressions 4c21d0da and PostgreSQL fixture c31d2bac committed. Existing literal Unicode label admission now protects category receipts and reverse category identity projections. Invalid category labels prevent new assignments. Valid literal labels/links retained; no automatic data changes. Full local Java/PG/device/staging NOT RUN. Next: open PR, require exact-head Verify SUCCESS before squash; verify main separately. No schema, provider, financial, API or production changes.
