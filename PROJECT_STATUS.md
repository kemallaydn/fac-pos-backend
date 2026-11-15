# FAC POS Backend | Project status

Updated 2026-11-15
Active PR stack:
- #1 bootstrap -> main
- #4 tenant/store/terminal foundational model -> bootstrap
- #7 identity-login v1.0.0 integration -> foundation
- POS-BE-004 Owner + terminal lifecycle -> identity integration branch (new PR)

## Foundation already verified
- Java 25 / Spring Boot 4.1.2 / PostgreSQL 16 / Flyway, `com.fac.pos` package.
- Identity Login v1.0.0 from published private GitHub Packages, shared code **unchanged**.
- Tenant-scoped merchant/store/terminal/user/membership/assignment entities.
- Real JWT / session and provisioned POS user checks on `GET /api/v1/auth/me`; no publicly available sales endpoints.
- Previous run #43719741913: Maven `clean verify` step PASS; GitHub Actions post-step cache hung. CI cache subsequently removed; complete run state must be inspected again.

## POS-BE-004 implementation in new branch
- V3 `pos_audit_events` table and persistence.
- Initial OWNER bootstrap service DISABLED BY DEFAULT. Requires existing ACTIVE shared identity; creates merchant/store/user/OWNER and audit transactionally. No public bootstrap route.
- Owner membership service: OWNER-only grant/role/deactivation, merchant row lock and final-OWNER protection.
- Terminal pending registration, suspension and permanent revocation with tenant-scoped row locks and transactional audit. Activation stays closed until hardware attestation/credentials are built.
- Unit and PostgreSQL integration tests added.

## Verification gates
- POS-BE-004 source has been committed; `mvn clean verify` for this branch **NOT YET VERIFIED**.
- Out-of-band approval validation/provisioning CLI, hardware identity attestation, remote device credentials and true production provisioning remain unimplemented.
- Auth UI registration/login is disabled; no payment, fiscal or receipt endpoint available.
- Provisional RBAC policy awaits owner approval.

## Next
1. Open stacked Draft PR for POS-BE-004, run self-hosted CI and fix failures.
2. Review role permissions, auditable operator onboarding and safe terminal attestation.
3. Extract sanitized source-derived mobile-sales-new contracts (POS-INT-001).

## PR #8 first CI feedback
- Initial run #43721077466: Java compilation and pure unit tests PASS; PostgreSQL Flyway V1-V3 executed, but ApplicationContext failed because PosAuditService had two unannotated constructors, causing Spring to expect a no-arg constructor. Fixed by leaving one public constructor.
- Removed unused public Terminal activation primitive: PENDING remains unable to become ACTIVE until a verified hardware-enrollment flow is implemented.
- OWNER membership checks now require ACTIVE identity-login identity as well as a POS OWNER membership.
- New CI result REQUIRED before merge.
