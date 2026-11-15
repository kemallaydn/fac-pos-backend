# Implementation plan (ordered)

- [x] POS-BE-000 Repository bootstrap: README, development rules and Spring Boot skeleton (draft PR #1; pending merge).
- [ ] POS-INT-001 Complete every legacy API and sanitized fixture, with verified money/date semantics.
- [ ] POS-BE-001 PostgreSQL + Flyway schema and Testcontainers: tests PASSED on feature branch in run #43719741913, merge pending.
- [ ] POS-BE-002 Merchant/store/terminal/user models and tenant isolation: unit/FK tests PASSED on feature branch, provisional RBAC review and merge pending.
- [ ] POS-BE-003 Identity integration: starter 1.0.0, POS principal adapter and secured GET /auth/me tested in CI, but registration/login endpoints, provisioning and admin CRUD remain blocked pending design and review.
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
- Code, released Flyway v1 schema snapshot, tests and self-hosted CI are staged in Draft PR #7; Maven clean verify step passed in run #43719741913.
- Shared library v1.0.0 is published in private GitHub Packages (upstream run #43597458980); consumer Maven resolution and PostgreSQL Spring context passed in run #43719741913.
- Bearer JWT and authorized/missing/unprovisioned/revoked HTTP test cases passed, but end-to-end login/onboarding and production security review are not yet complete.
