# Project status

Date: 2026-11-15
Branch: chore/pos-001-bootstrap
Phase: POS-BE-000 bootstrap
Source reference: mobile-sales-new main @ 6e58d67e28e2383cfb5152a43b7ae5d874d92718

## Implemented in this branch
- Scope, contract inventory, evidence-based business rules, architecture, implementation and migration plan.
- Minimal Java 25 / Spring Boot 4.1.2 skeleton with health and secure default deny for non-health endpoints.
- Local dev PostgreSQL Compose definition and environment template.
- Small no-database unit test for health response.

## NOT VERIFIED / not complete
- Maven build and tests have not executed; CI runner not configured.
- No production database, Flyway business migrations, auth implementation or mobile/backend integration.
- No payment, fiscal, e-invoice, legacy PMS/TMS or POS device integration.
- Legacy schema is incomplete and contains hardcoded insecure credentials; not copied here.

## Next
POS-INT-001: enumerate legacy APIs and record safe request/response fixtures. POS-BE-001: DB schema and integration test runtime.
