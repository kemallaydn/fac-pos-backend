# POS-ARCH-003 B1.5 | Guarded metadata-version HTTP admin

## STARTED 2026-12-02T11:27:33.659Z
- GitHub connector. Backend repo `kemallaydn/fac-pos-backend` branch `feat/pos-arch-003-b15-internal-product-http` from verified main `1c055e34ee5d90a9b9a9e813eb50cc0bfe4daf97`, mobile main `9025727d3ed7f0e32ee6e9c43a1345c74291fdd3`, backend has 0 open PR at START.
- Scoped issue [#187](https://github.com/kemallaydn/fac-pos-backend/issues/187) under backend epic #178; mobile epic #327 stays open. Parent B1.4 [PR #186](https://github.com/kemallaydn/fac-pos-backend/pull/186) exact-head Java25/PostgreSQL [CI #46870830737](https://github.com/kemallaydn/fac-pos-backend/actions/runs/46870830737) SUCCESS **554/554** and merged; scoped #185 closed.
- Read AGENTS, AI_HANDOFF, SESSION_STATE/session protocol, B1.4 service entity/tests, current InternalCatalogAdminController, SecurityConfiguration, OpenAPI v1 and default-off Spring context. Local Maven/JUnit NOT RUN (connected GitHub only).
- Scope: default-OFF additional `GET /api/v1/internal-catalog/products/{id}` versioned identity details; strictly guarded PATCH description and POST /{id}/disable using explicit expectedVersion and trusted verified bearer actor. Only OWNER/MANAGER, active tenant and store with MANAGE_CATALOG, generic missing/conflict statuses. Keep existing mobile strict create/list DTOs unchanged. No money, stock, VAT, units, quote, provider fallback or payment/fiscal.
- Need real JWT+Postgres integration, direct controller JUnit, OpenAPI versioned contract, default-off route checks, no extra flags or migrations; exact PR HEAD full Java25/Postgres CI required before SHA-locked squash and close only #187. Planned mobile companion distinct later.
- Next: implement minimal controller/security/OpenAPI/tests; PR; CI; fix source issues; merge only if green; parent epics OPEN.

## CHECKPOINTS

## CHECKPOINT 2026-12-02T11:30:23.448Z | B1.5 SOURCE + TESTS AUTHORED, CI NOT RUN

- Added conditional default-OFF `InternalCatalogMutationController`: exact GET detail, PATCH description and POST disable by ID; strict Map<String,Object> body fields to work with Boot4/Jackson3, UUID+expectedVersion guards, server JWT actor only, B1.4 CAS/transaction/audit, sanitized 400/404/409 and no-store 200. No new financial or provider authority.
- SecurityConfiguration explicit GET/PATCH/POST-/disable auth and stateless bearer CSRF exemptions; new OpenAPI 3.1 operations, reflection route set and feature flag tests, default-OFF Spring context no bean or routes.
- Direct Java unit `InternalCatalogMutationControllerTest` and signed JWT/MockMvc/PostgreSQL `InternalCatalogAdminControllerIntegrationTest` cover valid version/rename, stale/disable, inactive and preserved barcode, foreign tenant/role/no bearer, unknown financial fields, 201/GET list compatibility. `docs/POS_ARCH_003_B15_VERSIONED_PRODUCT_ADMIN_API.md`, plan/status updated.
- Java/Maven locally NOT RUN. Full current PR HEAD Java25/PostgreSQL Testcontainers CI mandatory, repair failures and re-run; no merge/issue close until success. Backend epic #178/mobile #327 remain OPEN.
