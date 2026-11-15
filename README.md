# FAC POS Backend

FAC POS platformunun backend uygulamasi.

## Scope
- Multi-tenant merchant/store/terminal, identity and access control
- Product, pricing, inventory, sales, payment orchestration, returns and reporting
- Reliable offline POS synchronization, idempotency and reconciliation
- Legacy mobile-sales-new service compatibility without copying credentials

## Target stack
- Java 25, Spring Boot 4.x (select a verified available patch)
- PostgreSQL 16, Flyway, Spring Security, OpenAPI
- JUnit 5, Testcontainers, Maven

## References
- Source of current mobile contracts: [mobile-sales-new](https://github.com/kemallaydn/mobile-sales-new)
- New mobile client: [fac-pos-mobile](https://github.com/kemallaydn/fac-pos-mobile)

## Status
Bootstrap and contract discovery. Not production-ready. No live payment or tax/fiscal integrations yet.

Read AGENTS.md, PROJECT_CONTEXT.md and PROJECT_STATUS.md before making changes.
