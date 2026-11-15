# Agent development rules — FAC POS Backend

Before any implementation, read README.md, PROJECT_CONTEXT.md, BUSINESS_RULES.md, API_CONTRACTS.md, IMPLEMENTATION_PLAN.md, PROJECT_STATUS.md, and relevant sources in kemallaydn/mobile-sales-new.

1. Keep the legacy repository read-only. Do not copy credentials, URLs containing secrets, compiled binaries or signing keys into this repository.
2. Every implementation PR has a task ID (POS-BE-### or POS-INT-###), changes to tests, and updates PROJECT_STATUS.md.
3. Do not claim a route, business rule, SDK integration, deployment, or test is functional without evidence. Record NOT_VERIFIED and blockers explicitly.
4. Treat response examples and mocks as samples, never complete specifications. Unknowns go into API_CONTRACTS.md as OPEN.
5. No payment-provider re-charge on network timeout. Use stable idempotency keys, a reconciliation state and provider-specific status checks.
6. Enforce tenant/store/terminal scoping at the service and data access boundaries. Audit finance, permissions and refunds.
7. Do not store cardholder sensitive authentication data, CVV, or complete PAN. Card processing remains in approved device/PSP flows.
8. Prefer modular monolith packages: api, application, domain, infrastructure, integration. Do not create new microservices by default.
9. Database changes use Flyway and additive migration; never alter a live DB without an approved migration path.
10. Keep the backend contract versioned and coordinate breaking changes with fac-pos-mobile in a separate PR.
11. Tests: unit for each rule, integration via Testcontainers for PostgreSQL, contract fixtures for legacy adapters, no real payment in CI.
12. CI should eventually run on a dedicated, configured self-hosted runner. Do not state CI is green until it executes.
13. Update PROJECT_STATUS.md after every meaningful change, including task state, SHA/PR, test evidence, blockers, and next task.
14. Prefer explicit error types, structured redacted logging, short methods, constructor injection, immutability and least privilege.
