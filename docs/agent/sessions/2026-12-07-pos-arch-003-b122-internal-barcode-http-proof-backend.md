# FAC POS Backend | POS-ARCH-003 B1.22 exact INTERNAL barcode HTTP regression

State: STARTED, 2026-12-07. Repo: kemallaydn/fac-pos-backend. Agent: ChatGPT GitHub connector, no local checkout.
Branch: test/pos-arch-003-b122-internal-barcode-attested-http-proof from main 1d87a69552a751438d1e431ad251c912732bee65.
Mobile main verified: 284eca6580cf6196d16ae70a434680c69fc744de.
Tracking: backend #178 and mobile #327; prior dependency backend PR #245 merged to main 1d87a69552a751438d1e431ad251c912732bee65, mobile #354 merged.
At START: backend and mobile 0 open PR. Backend post-merge push CI #47831159752 IN_PROGRESS; mobile post-merge #47831187635 IN_PROGRESS / #47831187787 QUEUED.
Goal: test-only full HTTP/JWT/PostgreSQL16 exercise of B1.21 INTERNAL identity GET using SYNTHETIC test-only active-terminal/trusted-key/consumed-challenge/activation fixture. Positive exact leading-zero FOUND and NOT_FOUND after soft-disable, strict no-store/no finance fields, trusted revocation and cross-tenant denial. Existing negative HTTP test covers absent trust and missing bearer.
No production activation, no actual vendor attestation or live terminal, no price/stock/tax/quote, no third-party ERP/PMS, no finance/fiscal, no schema or prod flag changes.
Tests locally NOT RUN (GitHub connector only); require exact PR HEAD Java25/PostgreSQL16 full Verify SUCCESS, reviewed diff/security before SHA-locked squash. Physical device/operator/staging acceptance NOT RUN.
NEXT: implementation/tests and PROJECT_STATUS, PR, exact CI, merge only full green.

## CHECKPOINT | IN_PROGRESS | 2026-12-07

- Test-only synthetic challenge, key, terminal activation and real verified JWT HTTP paths added to `src/test/java/com/fac/pos/catalog/controller/InternalCatalogAdminControllerIntegrationTest.java`.
- Added two PostgreSQL tests for identical barcode across merchant tenants, retired product NOT_FOUND, forged header denial, no-store/no financial shape and revocation 403. All new objects are synthetic controlled test fixtures, not production device/provider approval.
- PROJECT_STATUS updated. Local Java25/Maven/PostgreSQL16 NOT RUN; require exact-head FAC POS Backend Verify SUCCESS including full Testcontainers.
- Backend B1.21 main merge `1d87a69552a751438d1e431ad251c912732bee65`; mobile main `284eca6580cf6196d16ae70a434680c69fc744de`.
- NEXT: open PR, inspect exact-head CI, repair failures or merge only full green.
