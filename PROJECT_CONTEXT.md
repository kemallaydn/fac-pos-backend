# FAC POS | Permanent project context

Last review: 2026-11-15. Inspect actual source, commits, PRs and CI before believing any status snapshot.

## Repositories
- `kemallaydn/fac-pos-backend`: this Spring Boot application
- `kemallaydn/fac-pos-mobile`: React Native CLI mobile client
- `kemallaydn/mobile-sales-new`: read-only legacy API/device/UX reference @ 6e58d67e28e2383cfb5152a43b7ae5d874d92718
- `kemallaydn/identity-login`: independent reusable shared library, **never change its functional code for FAC POS**

## Approved
- Java 25, Spring Boot 4.1.2, Maven, PostgreSQL 16, Flyway, Spring Security, modular monolith
- Maven group and Java package stay **`com.fac.pos`**, not com.aes.facpos.
- Feature-first packages following FAC ERP and Porsuk: controller/service/repository/entity/dto/mapper as needed; ports/adapters only for complex integrations.
- Preserve legacy mobile contracts via adapters, not wholesale binary copies, secrets or unauthorized endpoints.
- No open financial endpoints until session, terminal authorization, idempotency and reconciliation are verified.

## Verified shared library status
- Identity Login [v1.0.0](https://github.com/kemallaydn/identity-login/releases/tag/v1.0.0) released 2026-11-07.
- Private Maven registry deployment verified by [successful workflow run #43597458980](https://github.com/kemallaydn/identity-login/actions/runs/43597458980) on 2026-11-14.
- FAC POS identity integration is staged in Draft PR #7: dependency, POS-only principal adapter and Flyway V2 official schema snapshot. **Consumer build and app startup are not yet confirmed** until CI finishes.

## Business boundaries
A verified Identity Login user is not automatically a POS user. A POS user must exist and be active, and merchant/store/terminal permission checks are separate business rules. Only an identity-login principal verified server-side may identify an actor. Tenant/store/terminal identifiers from the client cannot grant permissions.

## Open decisions
OWNER bootstrap, RBAC and last owner guard, terminal enrollment/revocation, tax and fiscal obligations, bank/provider status and settlement, money units, offline outbox and retry policies, live OTP/social provider configuration. No production certification is claimed.
