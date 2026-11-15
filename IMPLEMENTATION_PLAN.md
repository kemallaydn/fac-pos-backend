# Implementation plan (ordered)

- [x] POS-BE-000 Repository bootstrap: README and architecture documents, minimal Spring Boot application skeleton.
- [ ] POS-INT-001 Inventory every legacy request/response and produce sanitized fixtures with source lines.
- [ ] POS-BE-001 Local PostgreSQL + Flyway schema, contract tests, Testcontainers.
- [ ] POS-BE-002 Merchant/store/terminal data model and tenant isolation tests.
- [ ] POS-BE-003 Authentication (identity integration decision), credential rotation, role policies, audit.
- [ ] POS-BE-004 Catalog and product lookup compatibility adapter.
- [ ] POS-INT-002 API schema: stable normalized v1 contracts, versioning, error model.
- [ ] POS-BE-005 Sale aggregate and state machine, atomic persistence, payment intent invariants.
- [ ] POS-BE-006 Idempotent sync receiver and outbox processing/reconciliation.
- [ ] POS-BE-007 Provider abstraction and payment/refund integration contract harness (no real charges).
- [ ] POS-BE-008 Promotions/pricing rule engine with verified fixture parity.
- [ ] POS-BE-009 Reports, settlement and end-of-day domain.
- [ ] POS-BE-010 Customer, tax/e-archive integration discovery and compliance gating.
- [ ] POS-INT-003 Integrate new mobile against staged backend, parity tests with legacy behavior.
- [ ] POS-OPS-001 Dedicated self-hosted runner, secure CI, threat model, release process.

Task rules: One independently reviewable PR per task; tests plus documentation; update PROJECT_STATUS.md including actual evidence and pending blockers.
