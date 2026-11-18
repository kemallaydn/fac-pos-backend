# FAC POS + identity-login v1.0.0 integration

## Verified upstream distribution
- GitHub Release v1.0.0: https://github.com/kemallaydn/identity-login/releases/tag/v1.0.0
- Private GitHub Packages Maven publish success (2026-11-14): https://github.com/kemallaydn/identity-login/actions/runs/43597458980
- Repository stays unchanged; this is a dependency-only integration.

## Configuration
- Maven repository id: `github-identity-login`, URL `https://maven.pkg.github.com/kemallaydn/identity-login`.
- Dependency: `com.aes.identitylogin:identity-login-spring-boot-starter:1.0.0`.
- `IDENTITY_LOGIN_JWT_SECRET` **must be set** to a secret >=32 characters before starting the backend; never commit an actual value.
- Identity HTTP registration/login endpoints remain **disabled** pending policy review (`identity.login.web.enabled=false`).
- Shared JWT/session validation filter is inside Spring Security's filter chain; a disabled servlet registration prevents running outside that chain.
- `GET /api/v1/auth/me` is the only newly enabled secured endpoint. Requires a valid session and an explicitly provisioned, active POS user. No automatic POS user creation.
- Client-provided `identityId`, user ID or store ID is **not** authentication evidence.
- POS business permissions stay in `PosAuthorizationService`, independent of shared identity-login.

## Database schema
- `V2__identity_login_v1_schema.sql` is an explicit copy of the published `identity-login-jpa` v1.0.0 SQL schema. Source Git blob `649e4bfc8db822037e830db3262dd4c1bce8a364`.
- This affects only FAC POS's database. No identity-login source, package or schema file was edited.
- Flyway V1 creates FAC POS models; V2 creates identity_login_* tables. Hibernate validates both.
- Future starter upgrades must compare release schema and add **additive** migrations; don't mutate existing release migration.
- OTP outbox remains opt-in and is **not** enabled by this release.
- Verified against PostgreSQL 16 using Testcontainers on the macOS ARM64 self-hosted runner. CI run #43719741913 completed the `mvn -B -ntp clean verify` step successfully after fixture correction; check final overall run result in GitHub Actions.

## CI
The workflow requires a dedicated runner with labels:
`self-hosted, macOS, ARM64, fac-pos-backend`.
Install JDK 25, Maven and a working Docker runtime on it (setup-java provides Temurin).
Grant `fac-pos-backend` access to the private `identity-login` GitHub Package in package settings. CI uses `GITHUB_TOKEN` with `packages: read`, not a committed PAT.
Run `mvn -B -ntp clean verify`. The Testcontainers startup test checks shared starter + POS JPA packages + Flyway together.

## Gates still closed
- First OWNER bootstrap, role assignment, cashier store assignment, terminal enrollment, revocation and audit workflows.
- User registration/login endpoint exposure, password/OTP settings, auth rate limiting, complete security review and real provider integration. HTTP 401/403/200 JWT+POS account tests were added and passed in CI.
- Real POS payment devices, fiscal compliance, retries, reconciliation.
- **Do not merge** before CI and full endpoint/security verification.

## POS-BE-012 scoped session admission

This historical document predates the staging-only POS password adapter. See docs/POS_PASSWORD_SESSION_V1.md. The shared identity-login web controller remains disabled, production sign-in remains disabled, and session logout is POS-local only.
