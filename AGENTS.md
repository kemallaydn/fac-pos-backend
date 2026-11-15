# Agent development rules — FAC POS Backend

Before implementation, read README.md, PROJECT_CONTEXT.md, ARCHITECTURE.md, BUSINESS_RULES.md, API_CONTRACTS.md, IMPLEMENTATION_PLAN.md and PROJECT_STATUS.md. Verify live GitHub branch, PR and CI state.

## Approved architecture and compatibility rules (2026-11-15)
1. **Keep the current Java package and Maven groupId exactly `com.fac.pos`.** Do not rename to `com.aes.facpos` or change the initial Spring Boot entrypoint package.
2. Follow the other Java applications' **feature-first modular monolith** pattern. Each feature may have `controller/`, `dto/request/`, `dto/response/`, `entity/`, `repository/`, `service/`, `mapper/` as needed. Use `port/` and `adapter/` for complex payment/third-party integration boundaries. Do not scaffold empty folders.
3. **`kemallaydn/identity-login` is a shared, independent library. Do not modify, fork, retag, or publish new versions of that repository as part of FAC POS development.** Integrate its published `identity-login-spring-boot-starter` dependency in the FAC POS backend only after verifying API, security integration, credentials and Java 25 / Spring Boot 4.1.2 compatibility. The FAC POS pom.xml now declares version 1.0.0, with its integration checked on the self-hosted runner. Do not modify the shared repository.
4. Implement POS-specific identity mapping, actor/store/terminal authorization and configuration in FAC POS `identity/` and `security/` adapters, **without changing the shared library**. If unsupported, document a separate proposal; do not silently change the library.
5. Keep `kemallaydn/mobile-sales-new` read-only. Do not copy legacy secrets, signing keys, production binaries or sensitive sample records.

## Financial and engineering rules
6. Each implementation PR has a stable POS-BE-### or POS-INT-### task ID, relevant tests and an updated PROJECT_STATUS.md.
7. Label external contract assumptions OBSERVED, MOCK, PROPOSED or OPEN. A mock is not a real production contract.
8. Never recharge after uncertain payment status; reconcile provider state. Persist idempotency keys, state transitions and audits for all financial operations.
9. Enforce merchant/store/terminal authorization in service/data boundaries; no controller to repository direct access. Never persist PAN/CVV or log credentials/PII.
10. Service layer owns business rules and transaction boundaries. Controllers handle HTTP/validation only. Prefer immutable DTOs and constructor injection.
11. No microservices, Kafka, Redis or shared-library changes by default. Use established `com.aes` common libraries as dependencies only when compatibility is verified and needed.
12. Database migrations currently follow the FAC POS bootstrap decision: Flyway and Hibernate `ddl-auto=validate`. Changing DB migration strategy requires an explicit decision; other projects differ.
13. Coordinate contract changes with fac-pos-mobile. Maintain compatibility adapters until new endpoints are verified.
14. Run tests/CI before claiming success; record NOT RUN truthfully. No real payment in CI; production deployment and destructive migrations require approval.
15. After each meaningful PR update PROJECT_STATUS.md, including commit, test evidence, blockers and next task.
