# LEG-016/018 #100/#101 | Catalog label Unicode admission

## STARTED 2026-12-12 UTC

Connected GitHub editor, no local checkout. Backend main fb87e20409c404902e4c2929f238f899425830c1 after #293 exact-head Verify SUCCESS; main run 48981627489 pending at observation. Mobile #412 JS failed one integration fixture, corrected head be9911ccb043a2466add42fb19e40233d50553e2 with exact-head JS/source runs 48981680770/48981680802 in progress. Existing #291 search validation rejects unpaired UTF-16 surrogates but product create/rename and category proposal accept them through chars() control-only checks. Frozen Home/Small/index.js at 6e58d67e28e2383cfb5152a43b7ae5d874d92718 observes category/product identity reads; this is modern admission hardening, not an inferred legacy write contract. Share bounded text validation while preserving existing nonblank/strip/control/UTF-16 limits and valid literal Turkish/supplementary characters. No API shape, permissions, schema, financial, feature flag or provider change. No full local Java/PG, hardware or staging test. Next: regression across write admissions, exact-head Verify before squash.

## PAUSED_CI

Shared InternalCatalogText keeps search semantics unchanged and hardens product creation/rename and category write/constructor against malformed UTF-16. Two pure JUnit cases plus existing preauthorization/no-write regressions expanded. Source-only; local Java/PG NOT RUN. Next exact-head Verify, squash if green, main CI separately. No change to external gates.
