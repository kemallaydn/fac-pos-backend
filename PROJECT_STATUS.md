# FAC POS Backend | Project status

Updated: 2026-11-15
Repository: kemallaydn/fac-pos-backend
Default branch: main
Java package and group: `com.fac.pos` (DO NOT RENAME)

## Merged and implemented
- PR #1: Spring Boot 4.1.2, Java 25, Maven, architecture and initial security.
- PR #4: merchant/store/terminal/POS user, memberships and tenant-scoped JPA + Flyway.
- PR #7: published `identity-login-spring-boot-starter:1.0.0` dependency, verified principal, session auth and guarded `GET /api/v1/auth/me`.
- PR #8: first OWNER service disabled by default, merchant/store bootstrap, last OWNER protection, terminal PENDING/suspend/revoke, transactional audit and Flyway V3.
- PR #9: source-line-checked legacy service inventory, `LegacyStatusInterpreter`, fail-closed UNKNOWN outcomes for unrecognized PMS codes and synthesized TMS fallback.
- PR #10: `LegacyPmsCatalogMapper`, `CatalogLookupResult`, FOUND/NOT_FOUND/UNKNOWN, specifically the legacy synthetic-not-found signature that carries a SUCCESSFUL header.
- No changes to shared identity-login implementation or legacy mobile-sales-new source.

## Verified tests and CI
- `#43720122780`: FAC POS identity integration Java25 CI success.
- `#43721325523`: 36 tests, PostgreSQL 16, Flyway V1-V3 and identity/OWNER/terminal integration success.
- `#43721728289`: merged foundation main CI success.
- `#43722837887`: legacy status mapper feature CI success.
- `#43723131545`: PR #9 merge main CI success.
- `#43723318524`: catalog mapper feature CI **46 tests passed; 0 failures/0 errors/0 skipped**, PostgreSQL16 Flyway V1-V3, BUILD SUCCESS.
- `#43723559479`: latest main CI after PR #10 merge; **check live status before asserting full green**. This documentation branch also requires its own CI.

## Remaining security gates
- No public administrative provisioning: bootstrap requires external trusted operator approval and is disabled by default; approval string is not cryptographic authorization.
- No active device enrollment until hardware attestation and provider credential issuance. Registered terminals remain PENDING.
- No money-moving, payment, refund, sales, receipt printing, fiscal, e-invoice or settlement endpoints have been activated.
- Roles remain provisional; update only after review. Keep last-owner and tenant protections.
- Identity HTTP registration/login remain disabled pending policy and rate-limit review.
- Legacy provider DTO semantics require sanitized real success/error responses and formal vendor entitlement; no production host/credentials were copied.

## Next development tasks
1. POS-INT-001: finish sanitized provider response fixture catalog with evidence and money-unit validation.
2. POS-INT-002: normalized API v1 OpenAPI schema, versioning and explicit UNKNOWN/RECONCILIATION error model.
3. POS-BE-005 remaining: real authorized PMS connector and catalog storage/price contracts, without enabling financial activity.
4. POS-OPS-001: secure first-owner operator tool, device attestation and audit retention policy.
5. POS-BE-006+: sale state machine with idempotency, outbox and provider-specific reconciliation before payment/return API.

## POS-INT-002 staged branch (2026-11-15)
- Last main CI #43723941966 PASS at SHA 0d582594 after PR #11 merge.
- Versioned OpenAPI 3.1.0 contract at `src/main/resources/contracts/openapi/fac-pos-v1.yaml` covers ONLY currently shipped GET ping and GET current user.
- Explicit PROPOSED schemas for future `ApiError`, `ExternalOutcome` and `FinancialOperationState`. No invented payment, store or catalog endpoint; no asserted standardized 401/403 JSON body.
- Tests check YAML shape, declared read-only paths/security, and actual Spring MVC endpoint list. CI for this branch NOT RUN yet.

## CI failure and fix: first POS-INT-002 run
- #43724739665: compile and pure unit tests PASS, full suite had six test setup errors because two Spring MVC `RequestMappingHandlerMapping` beans exist (`requestMappingHandlerMapping` and actuator `controllerEndpointHandlerMapping`).
- Fixed test-only injection using `@Qualifier("requestMappingHandlerMapping")`. No production security/HTTP behavior changed. New CI required before merging.

## CI follow-up (2026-11-15)
- Run #43725075370 did not complete the PostgreSQL step promptly. The OpenAPI route test has been moved to pure controller annotation reflection, removing any new Spring MVC handler bean injection and restoring the previous identity-login context test unchanged. This also prevents ambiguous Actuator mapping bean selection.
- Contract YAML and security are unchanged. The new commit requires a fresh full CI run; do not merge on the stalled run.

## POS-BE-005 PMS connector continuation (2026-11-15)
- Source legacy: `mobile-sales-new/src/network/NetworkProxy.js:getItem`. Observed body: requestHeader(storeNo,posNo,cashierCode,securityInfo,providerId) + barcode.
- New `catalog/port/PmsCatalogPort`, internal `PmsCatalogLookupService`, HTTPS-only `LegacyHttpPmsCatalogPort`, bounded `JdkPmsJsonTransport`, disabled default bean and Spring config. **No public catalog or sales endpoint.**
- External authorization is mandatory, loaded from deployment secret; never copied from old app. URL must be HTTPS, redirects disabled, one request, 5-second timeout, 256 KiB response limit.
- Requires POS user store permission AND active same-tenant terminal before provider call; storeNo/posNo from persisted store/terminal codes, not mobile headers.
- Timeout, malformed payload, unknown PMS codes, non-200 => UNKNOWN. Synthetic not found remains NOT_FOUND only with exact legacy null signature. No price, money or inventory inferred.
- Source implementation and unit tests added; **Java 25 CI for this branch not yet verified**.
- Prior POS-INT-002 PR #12 merged successfully (feature run #43725815700, 50/50 tests). Main run #43726271049 was in progress at initial review.

## POS-OPS-002 terminal proof foundation (2026-11-15)
- PR #14 PMS documentation was merged at commit `5f6c810ddbfa5f58b8b94946353d0ea4a85fb6ce`; doc-head CI #43727811123 PASS.
- Working branch `feat/pos-ops-002-terminal-proof` adds Flyway V4
  `pos_terminal_enrollment_challenges` with tenant/store/terminal composite
  FK, expiring nonce SHA-256 digest and one-time consumed_at.
- Pure `Ed25519TerminalProof` signs canonical v1 scope; internal
  `TerminalProofService` issues 120-second challenges only for PENDING
  authorized terminal, requires independently trusted Ed25519 key to
  redeem proof and writes audit records.
- Default `DisabledTrustedTerminalKeyResolver` returns no key. **Even valid
  signatures cannot unlock a production terminal**. No activation method or
  HTTP endpoint added, no device keys/credentials or real provider calls.
- Unit tests for valid proof/replay/scope/expiry/revoked/unauthorized and
  Testcontainers PostgreSQL V4 persistence test added; branch CI NOT YET RUN.
- Actual hardware issuer, device key registration, signed enrollment transport,
  activation, rate-limiting, credential revocation remain OPEN.
