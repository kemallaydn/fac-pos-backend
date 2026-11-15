# FAC POS Backend | Verified project status

Updated: 2026-11-15
Working feature branch: `feat/pos-be-003-identity-integration`
Java group/package: **`com.fac.pos`**, unchanged

## Dependency and repository boundaries
- `kemallaydn/mobile-sales-new` is read-only.
- `kemallaydn/identity-login` shared code is unchanged; v1.0.0 is a published GitHub Release, and Maven packages were successfully deployed to GitHub Packages in https://github.com/kemallaydn/identity-login/actions/runs/43597458980.
- FAC POS consumes `identity-login-spring-boot-starter:1.0.0` from its private Maven registry, with a POS-specific `CurrentPosIdentity` adapter.

## GitHub PR stack (do not merge out of order)
- Bootstrap PR #1 -> main: https://github.com/kemallaydn/fac-pos-backend/pull/1
- Tenant/terminal foundation PR #4 -> bootstrap: https://github.com/kemallaydn/fac-pos-backend/pull/4
- Identity integration PR #7 -> tenant foundation: https://github.com/kemallaydn/fac-pos-backend/pull/7

## What is implemented
- Spring Boot 4.1.2, Java 25, PostgreSQL 16, Flyway + JPA.
- Migration V1: 6 tenant-scoped POS tables and foreign keys, including users, memberships and store assignments.
- Migration V2: exact released identity-login v1.0.0 schema for this POS deployment only.
- POS `merchant`, `store`, `terminal`, `user`, `authorization`, `identity` modules.
- POS `PosAuthorizationService` validates merchant/store/terminal and role+store assignment.
- Identity JWT/session integration, stateless security filter, guarded `GET /api/v1/auth/me`, no open money movement API.
- Tests cover forged identity header, missing bearer (401), revoked session (401), active shared identity without POS user (403), and active POS user (200).
- macOS ARM64 self-hosted CI discovers Maven/Docker Desktop paths, installs Maven via Homebrew only when missing, compiles, runs unit and PostgreSQL integration tests.

## Evidence
- Run #43719537472: 16 pure unit tests passed, PostgreSQL Docker was usable, migration V1+V2 passed, one intentionally generated test fixture exceeded 64-char identity_id and full suite failed (21/22 passed).
- Run #43719741913: `Compile Java sources and tests` **PASS**, `Run pure unit tests` **PASS**, `Docker info` **PASS**, `Run complete Maven + PostgreSQL Testcontainers suite` **PASS**. Check entire job's final overall conclusion after action post-job cleanup: https://github.com/kemallaydn/fac-pos-backend/actions/runs/43719741913.
- CI is on the feature branch. Every merge/rebase or new commit must have its own verified run.

## Still open
- Draft PR review and ordered merge.
- Role policy OWNER/MANAGER/CASHIER/AUDITOR is provisional and needs product approval before management APIs are opened.
- First OWNER setup, safe onboarding, last OWNER protection, terminal provisioning/revocation and audit.
- Identity Login HTTP registration/login remains disabled until login/OTP and rate-limiting requirements are reviewed.
- Legacy API fixture extraction and normalization, catalog, sale/payment/idempotency/outbox/reporting, financial reconciliation and POS hardware certification.
- Production database deployment and payment provider integration NOT performed.

## Next
1. Verify last GitHub Actions conclusion for latest commit; fix any remaining failure.
2. Complete PR review and merge stacked PRs in order when green.
3. POS-BE-004: first OWNER and terminal lifecycle with audited, non-anonymous provisioning; preserve tenant authorization.
4. POS-INT-001: full legacy API request/response fixture inventory.
