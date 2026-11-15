# Project status

Date: 2026-11-15
Active branch: feat/pos-be-001-tenant-foundation
PR stack: bootstrap draft PR #1 -> tenant foundation feature PR (to bootstrap branch)
Reference: mobile-sales-new main @ 6e58d67e28e2383cfb5152a43b7ae5d874d92718

## Implemented in branch
- `com.fac.pos` preserved; feature-first package structure consistent with FAC ERP/Porsuk.
- JPA models and repositories for merchants, stores, terminals, POS users, merchant memberships and store assignments.
- Flyway `V1__pos_tenant_store_terminal.sql` with PostgreSQL constraints including tenant-scoped composite FKs, role/status checks, unique and lookup indexes.
- POS-only `PosAuthorizationService`: requires active user, merchant, store, active merchant membership, role permission and (for cashier/auditor) store assignment.
- `requireActiveTerminalForSale` requires active terminal belonging to the same merchant and store, in addition to sale permission.
- Unit tests for role policy and tenant access; Testcontainers PostgreSQL schema FK test added.
- Spring Boot 4 dependency alignment: spring-boot-starter-flyway and Testcontainers 2.x coordinates/imports (source-checked; build NOT RUN).
- No changes to independent `kemallaydn/identity-login` shared library.

## Integration gate: identity-login
- Shared repo main README explicitly states v1.0.0 has **not been published**; starter dependency is therefore NOT added to FAC POS pom yet.
- Its `AccessTokenClaims.identityId` is String; POS `pos_users.identity_id` is varchar(64).
- `PosAuthorizationService` takes authenticatedIdentityId from a trusted server-side source; no public financial API is exposed until a verified identity adapter exists.
- Identity starter schema is independent, and its own migration is not bundled/copied into the POS V1 Flyway migration.

## Not verified / not complete
- Maven build, unit tests, SQL integration test and CI: NOT RUN. Current execution container has Java 21 and no Maven or Docker; project requires Java 25.
- No live database migration. No native POS/device, authorization endpoints, banking, payment, or e-invoicing functionality.
- Owner bootstrap/role changes/terminal enrollment and audit workflows still require design and tests.
- Proposed roles OWNER/MANAGER/CASHIER/AUDITOR and permissions must be approved before exposing them to production.

## Next
1. Build and run Java 25 `mvn -B -ntp verify` on a configured self-hosted runner with Docker/PostgreSQL support. Resolve failures before merging.
2. POS-INT-001: complete sanitized legacy contracts and data transfer units.
3. POS-BE-003: validate published identity-login release or local artifact, implement server-side principal adapter and protected management APIs without modifying library.
4. Add audit, merchant ownership bootstrap, terminal lifecycle/enrollment and same-tenant concurrency tests.

## POS-BE-003 on feat/pos-be-003-identity-integration (2026-11-15)

- Confirmed identity-login v1.0.0 is released and all Maven reactor modules deployed to **private** GitHub Packages in a completed successful workflow run #43597458980.
- Added starter 1.0.0 as dependency, FAC POS-only POS identity adapter, stateless SecurityFilterChain, protected GET /api/v1/auth/me; login/registration endpoints explicitly disabled.
- Added Flyway V2 with the released identity-login v1.0.0 schema (no edits to shared repo); context test checks identity and POS repository discovery.
- Configured Java 25 Docker/Testcontainers self-hosted workflow. Runner labels and private package access have NOT been verified.
- Build / Maven dependency resolution / Spring context startup / authorization HTTP behavior: NOT RUN, NOT VERIFIED.
- Next: run Java 25 Maven verify on self-hosted runner, fix any failures and confirm 401/403 responses, then review first-owner + terminal provisioning.
