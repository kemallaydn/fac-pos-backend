# Project status

Date: 2026-11-15
Branch: chore/pos-001-bootstrap (draft PR #1)
Phase: POS-BE-000 bootstrap and architecture clarification
Source reference: mobile-sales-new main @ 6e58d67e28e2383cfb5152a43b7ae5d874d92718

## Implemented
- Initial Java 25 / Spring Boot 4.1.2 skeleton with `com.fac.pos` package and matching Maven groupId.
- Health/ping example, secure default-deny for non-public endpoints.
- PostgreSQL local Compose, Flyway placeholder, minimal unit test.
- Legacy API inventory, architecture, business rules and migration plan.
- Architecture clarification: original package **must stay `com.fac.pos`**; feature-first modules mirror FAC ERP/Porsuk.
- Recorded boundary: `identity-login` stays an independent, unchanged shared repo; POS integrates via dependency and a local adapter after compatibility verification.

## Not implemented / not verified
- No feature modules yet beyond system/security bootstrap; directory tree in ARCHITECTURE.md is a target structure only.
- No identity-login starter dependency in POS pom.xml; compatibility not tested.
- Maven build, tests, CI have not executed.
- No Flyway business migrations, production database or mobile/backend integration.
- No real payment, native POS device, fiscal, e-invoice, legacy PMS/TMS integration.

## Next
1. POS-INT-001: source-derived legacy API fixtures and documented unknowns.
2. POS-BE-001: Flyway tenant/store/terminal baseline schema and integration tests.
3. POS-BE-002: identity-login dependency compatibility review, POS-local identity/authorization adapter; shared repo left untouched.
4. POS-MOB-001: coordinate real React Native CLI bootstrap in mobile repository.
