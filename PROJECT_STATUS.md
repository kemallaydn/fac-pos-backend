# FAC POS Backend | Project status

Date: 2026-11-15
Current implementation branch: `feat/pos-be-003-identity-integration`

## PR stack
1. [#1 Bootstrap](https://github.com/kemallaydn/fac-pos-backend/pull/1) -> main (Draft)
2. [#4 Merchant/store/terminal foundation](https://github.com/kemallaydn/fac-pos-backend/pull/4) -> bootstrap branch (Draft)
3. [#7 Identity Login integration](https://github.com/kemallaydn/fac-pos-backend/pull/7) -> foundation branch (Draft)

Do not merge out of order. Review and pass CI first.

## Implemented in these branches
- Java 25 / Spring Boot 4.1.2 skeleton; Maven group and package `com.fac.pos`.
- Flyway V1, JPA for merchants/stores/terminals/users/memberships/assignments, composite FK merchant boundary.
- `PosAuthorizationService` and fail-closed role policy, no anonymous business endpoints.
- Identity Login 1.0.0 Maven dependency from private GitHub Packages (shared release's successful publish run #43597458980).
- POS-only `CurrentPosIdentity`, `PosUserService`, protected `GET /api/v1/auth/me`, Spring Security filter inside security chain with duplicate servlet registration disabled.
- Flyway V2: exact SQL from released shared identity-login v1.0.0 source tag. Shared library code unchanged.
- Unit tests for access roles/identity and Testcontainers PostgreSQL context+schema tests.
- Self-hosted workflow with label `fac-pos-backend` (GitHub run #43718496657 started on 2026-11-15).

## Verification
- Successfully completed upstream Maven **publish**: https://github.com/kemallaydn/identity-login/actions/runs/43597458980.
- FAC POS GitHub workflow run: https://github.com/kemallaydn/fac-pos-backend/actions/runs/43718496657 (IN PROGRESS at initial review; check live result).
- Maven compile/unit tests/Testcontainers application context and HTTP 401/403: **NOT VERIFIED** at time of this status update. No local Java25/Maven/Docker; use actual CI logs.
- No production data, real payment, fiscal, e-invoice, POS hardware or mobile integration tested.

## Blocking review
- Cross-repository private package read permissions; runner JDK/Maven/Docker.
- Confirm Spring Boot context discovers both shared and POS JPA repositories with released schema.
- HTTP integration test cases added for missing/forged token -> 401, valid identity without POS user -> 403, active POS user -> 200, revoked session -> 401. NOT RUN; exact expected behavior awaits CI.
- Terminal identity and user identity are distinct; first OWNER bootstrap / security provisioning and audit await design approval.
- RBAC default OWNER/MANAGER/CASHIER/AUDITOR is provisional, not customer-approved.
- Do not open money-moving endpoints before idempotency, reconciled provider states and hardware tests.

## Next
1. Inspect FAC POS workflow #43718496657, repair all failures and re-run until green.
2. Add 401/403 security integration tests; manage CI package access.
3. Deliver first OWNER initialization + terminal enrollment with explicit audit gates.
4. Extract source-derived legacy contracts (POS-INT-001), then catalog, sales and payment integrations.

## CI environment failure (2026-11-15)
- Run #43718496657: Java 25 setup succeeded; `docker` not found (exit 127), so tests were skipped.
- Run #43719300061: Java 25 setup succeeded; `mvn` not found (exit 127), before Java compile.
- Workflow now prepends macOS Homebrew and Docker Desktop CLI paths and installs Maven with Homebrew if it is missing; leaves explicit Docker Desktop engine gate after compile/unit tests. NOT VERIFIED until a new run executes.

## Integration test feedback (2026-11-15)
- GitHub Actions #43719537472: compile PASS, pure unit tests PASS (16/16), Docker engine PASS, PostgreSQL Flyway V1+V2 PASS.
- Full suite: 22 tests, 21 PASS, 1 ERROR; failure was a synthetic `identityId` test value longer than schema `varchar(64)`. Corrected the fixture in this follow-up commit; new CI result pending.
