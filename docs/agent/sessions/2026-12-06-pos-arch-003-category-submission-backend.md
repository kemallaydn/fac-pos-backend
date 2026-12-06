# FAC POS backend session: authorized UNVERIFIED category proposal submissions

- Started: 2026-12-06 (UTC)
- State: STARTED
- Agent: ChatGPT via connected GitHub connector; no local git checkout is available
- Branch: `feat/pos-arch-003-category-unverified-submissions-20261206`, exact base main `4b6179ee9d4210f9f89424c2ba195c46bf696b51`
- Mobile main at START: `9f7ddbc8181a0b2297a6cb2a0b4bc344e8a5bc04`
- Epic: https://github.com/kemallaydn/fac-pos-backend/issues/178; mobile counterpart #327
- Resumed after merged backend #239 and mobile #347 with exact-head CI success.
- Existing source: `InternalProductCategoryProposalService.proposeCategory` and `proposeProductCategory` already implement merchant/store `MANAGE_CATALOG`, strict unverified records and audit, default OFF flag; neither had HTTP write routes. GET-only controller under `/api/v1/internal-category-proposals` is already merged.
- Goal: narrow authenticated explicit POST category and product-category association proposals, strict JSON field allowlists, 201 no-store, duplicate 409 and authorization/negative tests, OpenAPI and security allowlist additions.
- Explicitly excluded: approved/published category, automatic assignment, live stock, tax, price, quote, payment, provider/ERP or default flag activation.
- Local Maven, PostgreSQL, device and staging NOT RUN. Exact PR HEAD backend verify (Java25/Postgres16) must PASS before squash merge. Never merge if queued/failed.

## Next tasks
1. Implement minimal HTTP POST controller, security and OpenAPI declarations; add controller and contract tests.
2. Review branch diff, record checkpoint, open small PR with #178 reference.
3. Verify exact-head CI; repair failing checks or leave PAUSED_CI with GitHub comment.

## 2026-12-06 checkpoint | PAUSED_CI

- New `InternalCategoryProposalWriteController` POST category and product association, strict JSON/UUID allowlist; service owns MANAGE_CATALOG and audit. `SecurityConfiguration` admits these exact POSTs with stateless bearer CSRF exemption.
- OpenAPI v1 adds GET+POST at each existing category proposal path, strict `additionalProperties:false` JSON schemas, 201/400/401/403/404/409. During manual review the first generated YAML replacement unexpectedly duplicated source content; repaired from exact main using literal callback replacements, verified 85 intended lines and one of each route before PR.
- `InternalCategoryProposalWriteControllerTest` covers 201/400/403/404/409, service actor, no-store and unapproved-only status. `OpenApiV1ContractTest` updated for GET+POST and reflection.
- Latest implementation before this checkpoint: `139aeeec6f3a69fbcc88bf2f350b2809db442e5d`. Java/Maven/PostgreSQL NOT RUN locally; requires new PR exact HEAD Verify SUCCESS. Real device/staging/merchant taxonomy approval NOT RUN.
- NEXT: open PR; inspect exact-head CI; repair, then squash merge only green and conflict-free. All feature flags remain default OFF.
