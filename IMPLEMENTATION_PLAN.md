# FAC POS Backend implementation plan

Updated: 2026-11-15. Source of truth for actual runtime evidence is PROJECT_STATUS.md.

- [x] POS-BE-000: Spring Boot 4.1.2 / Java 25 bootstrap. Merged PR #1.
- [x] POS-BE-001: PostgreSQL 16 + Flyway + Testcontainers baseline, migrations V1-V3. Merged PRs #4/#7/#8; CI #43721325523 passed.
- [x] POS-BE-002: Merchant/store/terminal/POS user and tenant-scoped authorization services. Merged PR #4; RBAC still provisional.
- [x] POS-BE-003: Identity Login published starter 1.0.0 integration and protected GET /api/v1/auth/me. Merged PR #7; full registration/login remains disabled.
- [x] POS-BE-004: Owner/bootstrap, last-owner protection, terminal pending/suspend/revoke, audit records. Merged PR #8; operational bootstrap and attested activation remain disabled/open.
- [ ] POS-INT-001: Source-derived legacy HTTP contract inventory and sanitized fixtures. Observed call inventory and fail-closed status interpreter **merged in PR #9** (CI #43722837887 PASS); full real-provider fixtures and authority still OPEN.
- [x] POS-INT-002: OpenAPI 3.1 contract for shipped GET routes merged PR #12, feature CI #43725815700 passed (50 tests). Structured 401/403 response format remains separate work.
- [ ] POS-BE-005: Legacy catalog mapper merged PR #10, internal gated HTTPS PMS getItem adapter merged PR #13 (64 tests, CI #43727108213). Disabled by default. Authorized staging connectivity, contract, price/stock authority and hardware attestation OPEN.
- [ ] POS-BE-006: Sales state machine, amount units and transactional idempotency.
- [ ] POS-BE-007: Durable outbox receiver and synchronization/reconciliation.
- [ ] POS-BE-008: Provider-specific payment/refund/cancel status adapters; no actual charges before hardware and compliance approval.
- [ ] POS-BE-009: Campaign/pricing and stock ownership policy.
- [ ] POS-BE-010: Reports, settlement and end-of-day.
- [ ] POS-BE-011: E-archive, fiscal and regulatory integrations.
- [ ] POS-INT-003: Mobile-to-backend staging integration and parity tests.
- [ ] POS-OPS-001: Secure release process, endpoint admission, terminal attestation, audit retention, threat model.

Every implementation PR updates PROJECT_STATUS.md with commit, exact run/test evidence and remaining risks. All financial endpoints remain closed until verified.
- [ ] POS-OPS-002: Signed one-time terminal proof foundation staged in PR #15; V4 + PostgreSQL16 tests PASS in CI #43729165256 (73 tests). Trusted device key issuer, safe enrollment delivery and audited activation remain OPEN.

- [ ] POS-OPS-003: V5 trusted-key registry, independent attestation port and audited key revocation staged in PR #16; Java25/PostgreSQL16/Flyway V5 CI #43730977223 PASS (85 tests). Real issuer/root CA, remote credential, activation and fiscal certification remain OPEN.

- [ ] POS-OPS-004: Atomic local terminal/key revocation and persistent remote
  credential-cleanup intent staged in PR. External provider revoker/ACK,
  retry and reconciliation remain OPEN. Java25/PostgreSQL16 V6 feature CI
  #43732664403 PASS (87 tests); final docs-head CI required before merge.

- [ ] POS-OPS-005: Controlled terminal activation and provider issuance evidence. V7 model, fail-closed internal service and sale authorization evidence checks staged. Await CI. Real certificate/receipt authority, provider revocation and fiscal approval OPEN.
