# POS-ARCH-003 B1.2 | INTERNAL catalog management HTTP surface

## STARTED 2026-12-01T14:01:03.151Z
- Repo `kemallaydn/fac-pos-backend`; branch `feat/pos-arch-003-b12-internal-product-admin` from exact verified backend main `310bd0315fd59f38e393824f7c052796e2360a66`; mobile baseline `ac7db24ade28e471470c1853a114da6562d98985`; no open backend PR. Related [scoped #181](https://github.com/kemallaydn/fac-pos-backend/issues/181), parent epic #178 OPEN.
- B1.1 previous [PR #180](https://github.com/kemallaydn/fac-pos-backend/pull/180) merged after Java25/PostgreSQL full CI #46661974664 SUCCESS, scoped #179 closed. V36 and internal identity service are available, disabled by default.
- Read AGENTS, AI_HANDOFF, source modular monolith, SecurityConfiguration default deny + CSRF bearer API, OpenAPI v1 route/source checks, IdentityLoginStarterContextTest actual route inventory and existing controller strict JSON tests. No local code checkout/uncommitted state, GitHub connector only.
- Scope: add only **default-OFF** POST /api/v1/internal-catalog/products OWNER/MANAGER authorized identity-only registration through B1.1 service; server identity from verified principal only, reject unknown/money/stock fields, 400 invalid, 409 duplicate, 401/403 for authentication/authorization. No arbitrary source selection or provider key, no actual price/stock/payment. Document exact API/contract tests.
- Do not add a provider fallback or activate production; no public financial authorization. Test positive and negative Spring permission/flag coverage and contract reflection; maintain current route inventory when flag OFF. Mobile admin UI is future companion M2, not in this PR.
- Local Java/Maven NOT RUN; require exact PR HEAD full Java25/PostgreSQL CI SUCCESS before SHA-locked squash; parent #178 remains OPEN.
- Next: implement small controller/security/OpenAPI tests, review changed file list, commit, PR, CI, close scoped #181 only if green.

## CHECKPOINTS
