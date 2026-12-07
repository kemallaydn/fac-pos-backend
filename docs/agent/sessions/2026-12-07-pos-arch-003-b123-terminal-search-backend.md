# FAC POS Backend | POS-ARCH-003 B1.23 merchant/terminal-scoped unpriced search

State: STARTED (2026-12-07 UTC).
Actor: ChatGPT connected GitHub, no local checkout.
Repo: kemallaydn/fac-pos-backend; branch: feat/pos-arch-003-b123-terminal-scoped-identity-search; main start: ad5b3ab191b6454c8f55bb7c972faa0af84437e7.
Mobile main at start: 284eca6580cf6196d16ae70a434680c69fc744de; mobile #355 source-contract PR currently OPEN CI IN_PROGRESS/QUEUED.
Backend issue #178, mobile #327. Backend open PR: 0 at start. Backend main postmerge CI #47833460147 IN_PROGRESS.
Goal: Existing default-OFF INTERNAL master gains terminal-verified keyword/SKU search endpoint, returning only active merchant-owned identity page (never price, stock, tax, quotes or sale). Reuse existing literal-description/SKU/exact-barcode merchant-scoped repository query and identical admin catalog listing implementation, enforcing SELL + trusted terminal BEFORE any DB reads. Bounded queries (2..64 trimmed printable chars), 20 results/page max, deterministic order/hasNext. Do not change existing manager search behavior.
Intended route: GET /api/v1/internal-catalog/items/search with merchantId, storeId, terminalId, query, page, limit. Existing /items/lookup and admin /products unchanged.
No upstream ERP/PMS fallback, no transaction/money, no device/issuer/production enabling, no schema migrations or UI hookup. Feature flag default OFF.
Local Java25/Maven/PostgreSQL NOT RUN; exact PR HEAD full backend Verify Java25/PostgreSQL16 Testcontainers SUCCESS mandatory; no Android/staging/device acceptance.
NEXT: service/controller/reflection/OpenAPI/security, positive negative and real JWT PostgreSQL tests, PR, CI.

## CHECKPOINT | IN_PROGRESS | 2026-12-07

- Controller `InternalCatalogIdentityLookupController.search`, service `InternalCatalogMasterService.searchForAttestedTerminal`, shared private authorized identity projection, unchanged manager search behavior.
- Exact default-OFF authenticated GET security, OpenAPI schema for bounded unpriced page and contract reflection inventory updated.
- Unit tests for positive bounded search and invalid/unauthorized before DB; real MockMvc/JWT/PostgreSQL16 with synthetic trusted terminal positive, foreign merchant denied, revoked terminal denied, unknown/deactivated product invisible, no money/stocks.
- PROJECT_STATUS and delivery docs updated. No release flag, device key or provider integration changed. Local Maven/Android tests NOT RUN.
- NEXT: create PR and inspect exact-head full Java25/PostgreSQL16 Testcontainers CI. Never merge on queued/incomplete/failure.

## CI failure + targeted fix | 2026-12-07

- Old exact-head `f1ff1a29372a23ae5aaa4149ab05f3e7b1dc0658` workflow [#47834337248](https://github.com/kemallaydn/fac-pos-backend/actions/runs/47834337248) **FAILURE** in full Java25/PostgreSQL16 Maven Verify: 773 tests, 2 failures, 0 errors. Compile and pure unit gate PASS; full suite must NOT be claimed green.
- Only failing tests `InternalCatalogIdentityLookupControllerTest.invalidSearchNeverUsesIdentityOrCatalog` and `InternalCatalogMasterServiceTest.unauthorizedOrInvalidTerminalSearchNeverReadsMerchantCatalog`. Both mistakenly passed Java string `"El\\nma"` (a literal backslash plus n), which is **valid** under printable query rules; the expectations asserted malformed. Unconfigured mock led to NPE in one case, while controller accepted the string.
- Test-only repair: change each source fixture from `"El\\nma"` to `"El\nma"` (the Java escaped newline character). No production endpoint, auth, flag or financial behavior changed. Require NEW head full Java25/PostgreSQL16 Testcontainers SUCCESS before merge. Prior failed run is superseded. Mobile #356 current `0d450c7e7652e38db9e99e151bc1f795a4f1d249` BOTH JS and source contract SUCCESS, but must wait for backend merge.
