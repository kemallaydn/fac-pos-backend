# Implementation plan (ordered)

- [x] POS-BE-000 Repository bootstrap: README, development rules and Spring Boot skeleton (draft PR #1; pending merge).
- [ ] POS-INT-001 Complete every legacy API and sanitized fixture, with verified money/date semantics.
- [ ] POS-BE-001 PostgreSQL + Flyway schema and Testcontainers: schema and tests committed in feature branch, **build NOT RUN**.
- [ ] POS-BE-002 Merchant/store/terminal/user models and tenant isolation: entities and authorization service committed, **integration and acceptance NOT VERIFIED**.
- [ ] POS-BE-003 Identity integration: use the published unchanged identity-login starter only after artifact+security compatibility verification. Then implement auth and secured CRUD APIs.
- [ ] POS-BE-004 Catalog and product lookup compatibility adapter.
- [ ] POS-INT-002 OpenAPI schema: normalized v1 contracts, versioning and error model.
- [ ] POS-BE-005 Sale aggregate/state machine, payment intent and audit.
- [ ] POS-BE-006 Idempotent sync receiver and outbox processor/reconciliation.
- [ ] POS-BE-007 Provider abstraction and contract harness for payment/refund; no real charges in CI.
- [ ] POS-BE-008 Verified promotions/pricing.
- [ ] POS-BE-009 Reports, settlement and end-of-day.
- [ ] POS-BE-010 Customer, tax/e-archive integration + compliance review.
- [ ] POS-INT-003 Integrate mobile against staging backend with parity tests.
- [ ] POS-OPS-001 Self-hosted CI, threats, security scan, rollback.

Delivery: branch -> PR -> build/tests/review -> merge. Every feature PR updates PROJECT_STATUS.md. Do not mark tasks done merely because code was committed.

## POS-BE-003 implementation note
- Code, Flyway v1 schema snapshot, test and CI configuration are present in a stacked Draft PR, **NOT tested**.
- Shared library v1.0.0 is published in private GitHub Packages (upstream run #43597458980); consuming repository still needs a successful Maven resolution and context test.
- Do not mark POS-BE-003 complete until protected endpoint and real bearer validation pass.
