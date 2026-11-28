# FAC POS Backend

> **AI developer / autonomous agent? START HERE:** [AGENTS.md](AGENTS.md) → [AI_HANDOFF.md](AI_HANDOFF.md) → [SESSION_STATE.md](SESSION_STATE.md) → [Agent START / DURING / END protocol](docs/agent/SESSION_PROTOCOL.md). Before editing, verify GitHub state and commit a unique checkpoint under `docs/agent/sessions/`; at pause or finish record branch, PR, exact-head CI, blockers and next actions. This is a snapshot handoff, not permission to enable finance or close hardware/provider acceptance.
> Integrations: `CLAUDE.md`, `GEMINI.md`, `.github/copilot-instructions.md` and `.cursor/rules/fac-pos.mdc`; tools without repository-instruction support must read `AGENTS.md` explicitly. Older readme status below can be historical.


> **22 Kasım 2026 güncel kontrol:** Tamamlanmış kimlik/taslak geliştirmeleri, kesin `main` CI kanıtı ve kalan satış/ödeme/cihaz güvenlik kapıları için [CURRENT_CHECKPOINT_2026_11_22](docs/CURRENT_CHECKPOINT_2026_11_22.md) belgesini oku. Aşağıdaki eski CI ve staging anlatımları tarihsel kayıt niteliğindedir; son durumu temsil etmeyebilir.

Java 25 / Spring Boot 4.1.2, PostgreSQL 16 and Flyway based modular-monolith POS backend.

## Architecture
Java package and Maven groupId are **`com.fac.pos`**. Feature-first module packages follow FAC ERP and Porsuk conventions (controller, service, repository, entity and DTO as needed). Legacy reference app `kemallaydn/mobile-sales-new` is read-only.

## Shared authentication
The existing, independently released `identity-login-spring-boot-starter:1.0.0` is consumed **as a dependency**. Shared library source and interfaces are not changed for POS. Private GitHub Packages publication was successful: [run #43597458980](https://github.com/kemallaydn/identity-login/actions/runs/43597458980).

The local `CurrentPosIdentity` adapter requires the library's verified principal. `GET /api/v1/auth/me` needs an active, explicitly provisioned POS user; read-only `GET /api/v1/auth/context` supplies strictly scoped merchant/store choices. Pre-provisioned email/password login and session logout are merged as POS-BE-012 (PR #36), default OFF and production hard-OFF. Broad identity-login self-registration/OTP/social/refresh web endpoints remain disabled; all unlisted business routes are denied.

## Development prerequisites
- Java 25, Maven, Docker and PostgreSQL 16 for integration tests
- Private GitHub Package **read** access for `kemallaydn/identity-login` (Maven repository id `github-identity-login`)
- `IDENTITY_LOGIN_JWT_SECRET` set to a random secret of at least 32 characters before app startup, not committed to source
- `DB_URL`, `DB_USER`, `DB_PASSWORD` with a disposable local database
- Staging password login only: `FAC_POS_AUTH_RATE_LIMIT_HMAC_KEY` is a shared, base64-encoded **32+ byte** random secret (e.g. generate privately with `openssl rand -base64 32`). Never commit a real key.

```sh
docker compose up -d postgres
mvn -B -ntp clean verify
```

The self-hosted GitHub Actions verification workflow uses `self-hosted, macOS, ARM64, fac-pos-backend`, a `packages: read` token and Docker for Testcontainers. Check actual CI results rather than assuming the environment works.

## Documentation
- [AGENTS.md](AGENTS.md): mandatory development rules
- [ARCHITECTURE.md](ARCHITECTURE.md): modules and finance/security boundaries
- [API_CONTRACTS.md](API_CONTRACTS.md): legacy endpoint inventory and unknowns
- [docs/IDENTITY_LOGIN_INTEGRATION.md](docs/IDENTITY_LOGIN_INTEGRATION.md): starter, principal, schema and CI integration
- [contracts/legacy/OBSERVED_ENDPOINTS.md](contracts/legacy/OBSERVED_ENDPOINTS.md): source-checked legacy API inventory
- [docs/CATALOG_LEGACY_MAPPING.md](docs/CATALOG_LEGACY_MAPPING.md): safe barcode response mapping
- [docs/PMS_CATALOG_CONNECTOR.md](docs/PMS_CATALOG_CONNECTOR.md): optional HTTPS-only PMS getItem adapter and admission requirements
- [docs/OPENAPI_V1_CONTRACT.md](docs/OPENAPI_V1_CONTRACT.md): currently implemented HTTP API contract
- [docs/TERMINAL_PROOF_PROTOCOL_V1.md](docs/TERMINAL_PROOF_PROTOCOL_V1.md): Ed25519 device proof and one-time challenge
- [docs/TERMINAL_ACTIVATION_V1.md](docs/TERMINAL_ACTIVATION_V1.md): fail-closed V7 activation gates and sales eligibility
- [IMPLEMENTATION_PLAN.md](IMPLEMENTATION_PLAN.md): ordered tasks
- [PROJECT_STATUS.md](PROJECT_STATUS.md): actual implementation and verification status

## Current scope
The database, guarded auth, tenant/terminal lifecycle, legacy status/catalog response mappers, OpenAPI v1 and gated internal PMS getItem connector are **merged into main** (PRs #1, #4, #7, #8, #9, #10, #12, #13). Latest PMS feature CI passed **64 tests**. PMS network access is OFF by default; there is no verified live provider connection, product pricing service, sale/payment API, fiscal/receipt integration or production deployment.

## Device trust (staged)
Flyway V5 stores public key trust bindings; manufacturer issuer and registry are OFF by default. V7 adds an internal activation service, but it is disabled and cannot authenticate a real vendor receipt. See [device key trust v1](docs/DEVICE_KEY_TRUST_V1.md).

## Terminal revocation (V6 merged)
Terminal revocation also revokes its locally trusted public key and records
a durable, tenant-scoped **PENDING** external credential-cleanup obligation.
No external provider call or acknowledgment is implemented yet. See
[remote terminal revocation](docs/TERMINAL_REMOTE_REVOCATION.md).

## Terminal activation (V7 feature)
The internal activation gate and sale authorization checks were verified by 97 Java25/PostgreSQL16 tests in Actions #43756071556. No activation HTTP route or live provider authority exists. Activation defaults OFF and no real terminals can be approved through current wiring.


## POS-BE-008 scoped read-only merchant/store selection

After identity-login has authenticated a token and the POS user exists and is active, `GET /api/v1/auth/context` returns `{userId, merchants: [{id, name, role, stores: [{id, code, name}]}]}`. Only authorized active merchants and stores can be listed. A cashier/auditor without an active same-merchant store assignment receives no merchant entry. A valid token alone cannot grant POS permission. This is discovery only; it does NOT activate a terminal, provision an identity, or enable sale/payment/capture/refund. Client-provided tenant, user and store IDs are ignored. No changes to `identity-login`.

## POS-BE-012 password session (staging-only)

Two POS-local routes: POST /api/v1/auth/password-login (pre-provisioned verified email, server-side POS admission; default OFF and hard OFF in production), POST /api/v1/auth/logout (verified bearer session revocation). No general identity-login web registration, OAuth, OTP, refresh, or public provisioning endpoints. Read docs/POS_PASSWORD_SESSION_V1.md before enabling staging. Access token is noncacheable; no refresh token is returned.

## 2026-11-19 code-main CI checkpoint

Backend `main` `02a7769e` has Java25/PostgreSQL16 Testcontainers main CI [#44337816478](https://github.com/kemallaydn/fac-pos-backend/actions/runs/44337816478) **SUCCESS 275/275**. This proves source/test verification only: operator provisioning, ingress brute-force controls, staging device authentication, human security approval and payment/fiscal/provider release remain OPEN. See [status](PROJECT_STATUS.md) and [password session admission](docs/POS_PASSWORD_SESSION_V1.md).

## POS-BE-013 staging password rate limits

Every staging-enabled password login checks atomic PostgreSQL16 V15 counters for both normalized EMAIL (8/min) and servlet socket SOURCE (30/min). HMAC-SHA256 fingerprints prevent storage of raw e-mail and IP; no token, user password or customer data is saved in these rows. A bad/missing HMAC key or DB outage returns 503 *before* the password library is invoked, too many attempts return 429. Stale rate-limit rows are pruned after 48h on an hourly scheduled cleanup when login is explicitly enabled. Auth is still forcibly disabled in production. **These app-side limits do not replace trusted-ingress WAF/rate limits**, especially when proxies share an IP. See [login throttling runbook](docs/POS_LOGIN_THROTTLE_V1.md).

## POS-BE-013 verified main (2026-11-19)

[PR #38](https://github.com/kemallaydn/fac-pos-backend/pull/38) merged as `bb464a44`; [Java25/PostgreSQL16 main CI #44509990150](https://github.com/kemallaydn/fac-pos-backend/actions/runs/44509990150) SUCCESS. Production login stays OFF. Test success is not perimeter security or POS/PSP approval.

## POS-BE-014 internal operator provisioning (staged)

`OperatorProvisioningService` is a non-HTTP, non-CLI server-internal service for a FUTURE reviewed trusted OWNER workflow. It requires a previously active identity-login identity and verified email/password local method, never signs up users or grants OWNER/MANAGER role. Only active same-tenant store assignments, CASHIER/AUDITOR and atomic audit are supported. Enabled only by `FAC_POS_OPERATOR_PROVISIONING_ENABLED=true` outside production after explicit approval; default and production profile remain OFF. This is **NOT** self-service registration or production readiness. See [operator provisioning rules](docs/POS_OPERATOR_PROVISIONING_V1.md).
