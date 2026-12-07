# FAC POS Backend B1.21 session

State: STARTED, 2026-12-07 UTC
Repo: kemallaydn/fac-pos-backend
Branch: feat/pos-arch-003-b121-internal-barcode-lookup-20261207
Main at start: 37a750926800f60feb097ab91675d6b9ac9d66db
Mobile main: 1271d25baf898dc4ab1c1645feef1867a585b6a0
Backend issue: #178; mobile issue: #327
Open PRs checked: 0 in both repositories.
Backend main postmerge verification #47820550845 in progress. Mobile postmerge checks successful.
Goal: Implement optional authenticated exact INTERNAL barcode identity-only GET, verifying scope and terminal before repository access. No approved price, stock, VAT, payment, quote, or retail activation. Feature flag stays default OFF.
GitHub connector, no local checkout. Local Java and PostgreSQL tests NOT RUN; require exact PR HEAD Java25/PostgreSQL16 success.
NEXT: Code, tests, OpenAPI, review, PR, CI.

## CHECKPOINT | IN_PROGRESS (2026-12-07T12:33:53.233Z)

- Initial code/tests committed on branch as `7e80b86d5e3a6ac8eec1a98c497d9fab76dc4b35`.
- New controller `InternalCatalogIdentityLookupController.java`, `InternalCatalogMasterService.lookupForAttestedTerminal`, new controller tests and service positive/negative tests.
- This checkpoint adds strict authenticated GET security allowlist, OpenAPI and contract reflection, real JWT/PostgreSQL negative route test, project status and delivery doc.
- Exact-head Java25/PostgreSQL16 CI NOT RUN at this checkpoint; local JVM/physical hardware NOT RUN. Neither production flag nor sale/money authority enabled.
- NEXT: create PR, inspect current exact-head CI, repair if necessary and merge only green.

## CI REPAIR | 2026-12-07

- Old PR HEAD `e3c38cf497837ff441afeecacb58091fa44d0dc8` workflow [#47821580758](https://github.com/kemallaydn/fac-pos-backend/actions/runs/47821580758) FAILED: pure unit `OpenApiV1ContractTest.advertisedPathsMatchTheVersionedControllerAnnotations`, 112 tests / 1 failure. Java compile PASS. Full PostgreSQL suite SKIPPED; absolutely not considered green.
- Cause: OpenAPI paths now included new internal lookup but final `annotatedRoutes` reflection set omitted `internalBarcodeRoot/internalBarcodeGet`. Add that reflected path to final route inventory. No production behavior/flag changes.
- Must verify a NEW exact current-head CI full Java25/PostgreSQL16 Testcontainers SUCCESS before merge; local Maven NOT RUN. NEXT: new HEAD CI, diff/security review, squash only green.
