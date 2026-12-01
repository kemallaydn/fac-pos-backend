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

## CHECKPOINT 2026-12-01T14:03:23.554Z | SOURCE AND HTTP SECURITY CONTRACT AUTHORED, CI NOT RUN

- Conditional `InternalCatalogAdminController` POST only; strict five fields, authenticated principal, B1.1 owner/manager service, no-store response and sanitized duplicate error. Explicit SecurityConfiguration bearer admission/CSRF exception.
- Exact OpenAPI v1 path, annotation contract tests, default flag-OFF route inventory regression, direct controller JUnit, and flag-ON real JWT/MockMvc + PostgreSQL Testcontainers tests authored.
- `.env.example` remains false, `docs/POS_ARCH_003_B12_INTERNAL_CATALOG_ADMIN_API.md`, plan/status updated. No product listing, price/stock, source routing, mobile or payment activation. Local tests NOT RUN; exact HEAD full CI required before expected-SHA squash and scoped issue close.

## SOURCE REVIEW 2026-12-01T14:11:40.976Z | DEFAULT-OFF SECURITY REGRESSION

- Current `SecurityConfiguration` ends in `anyRequest().denyAll()`. When feature is disabled, controller is absent, and the POST is denied by security as HTTP 403 rather than MVC 404. Corrected the disabled-feature MockMvc expectation to 403; bean/route absence is also asserted directly, so financial admission is still closed.
- Earlier PR HEAD `9c69742d8fe9752b63f46ce1f6004f76dba9a400` CI run #46663212909 was QUEUED behind backend main at source inspection. A new HEAD must run exact Java25/PostgreSQL CI before any merge.

## CI FIX 2026-12-01T14:42:20.395Z | Jackson 3 MVC request deserialization

- Exact previous HEAD `5e9ebc62803bb07055b56e71ec986047c405eca2`, full backend CI [#46669337332](https://github.com/kemallaydn/fac-pos-backend/actions/runs/46669337332) FAIL with **4/535 ERROR**, all in new flag-ON MockMvc integration due Spring Boot 4's Jackson 3 `tools.jackson.databind` converter failing to instantiate Jackson 2 `com.fasterxml.jackson.databind.JsonNode` parameter in new controller. Java25 compilation, pure tests and other integration tests PASS. Not an authorization or database constraint issue.
- Replaced only new controller request parameter with `Map<String, Object>`, exact five-key allowlist and strictly String values, updated direct controller JUnit and reflected `Map.class` OpenAPI test. No URL/auth/flag/price/payment behavior changed; no weak `Object` cast allowed. Fresh exact-head full Java25/PostgreSQL CI required before merge.
