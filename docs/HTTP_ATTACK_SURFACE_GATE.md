# POS-BE-007J | Runtime HTTP attack surface CI gate

**Status:** DRAFT / TEST-ONLY / NO NEW HTTP ENDPOINTS / NO LIVE MONEY.
Stacked on PR #28, then PRs #27–#19.

## Why this is needed

`OpenApiV1ContractTest` already validates two intentionally published
routes, but it enumerates two known controller classes. If someone adds an
unreviewed `@RestController`, that test alone will not notice.

A feature-flagged payment service MUST NOT quietly become a public HTTP
handler merely because its service layer appears to work.

## Exact behavior

Two new tests extend the existing PostgreSQL16/Testcontainers-backed,
real-Identity-Login `IdentityLoginStarterContextTest`:

1. **Actual Spring MVC inventory:** after Spring startup, read
   `RequestMappingHandlerMapping.getHandlerMethods()`. Only mappings
   whose handler bean is part of the `com.fac.pos` application package
   are checked, to avoid treating actuator or Boot's own error handlers as
   FAC POS controllers. The required exact set is:

   - `GET /api/v1/system/ping`
   - `GET /api/v1/auth/me`

   Every matched route must declare precisely GET and a real path pattern.
   A new merchant, sales, provider, payment, terminal or global-auditor
   route, even if incorrectly added only to the source code, must make
   the CI assertion FAIL until someone explicitly reviews the security
   and updates the approved contract.

2. **Authenticated denial:** obtain a real Identity Login JWT backed by
   an active test session, then issue POST calls against sales, charge,
   refund, reconciliation resolution, reference-key rotation and global
   audit paths. Each MUST return `403 Forbidden`, not `200`, `202`,
   `400` or a provider call.

This is an **integration gate** over the actual Spring MVC handler
registry and Spring Security filter chain. It is stronger than checking
only the YAML flags or an OpenAPI file.

## What this does NOT prove

- A privileged person or plugin cannot add unrelated controllers in
  packages outside `com.fac.pos`; application-level code review is still
  mandatory.
- Spring actuator and framework handlers need their own exposure policy.
  Existing health/info actuator exposure is managed separately.
- Unreviewed filters, servlets, WebFlux handlers, external API gateways
  or reverse proxy paths would need separate infrastructure tests.
- Security authorities, bank/TMS credentials, independent signed evidence,
  production data grants and key lifecycle have NOT been completed.
- These tests do not create or approve financial APIs. Reconciliation
  outcomes and payment confirmation remain unavailable.

## Verification

Java25 compile and unit tests, and the same real PostgreSQL16 identity
starter context tests must pass on the exact commit. Parent PR #28 code
head `70b79053f9e7d566b88b9028d465687b0d19a8b9` already passed
[CI #43858111083](https://github.com/kemallaydn/fac-pos-backend/actions/runs/43858111083):
**241 tests, 0 failures/errors/skips, Flyway V1–V14**.

No merge and no default-off flag change is authorized by this document.
