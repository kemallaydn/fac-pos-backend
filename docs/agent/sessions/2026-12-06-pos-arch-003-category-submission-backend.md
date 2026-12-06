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
