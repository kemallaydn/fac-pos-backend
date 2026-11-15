# FAC POS Backend

Java 25 / Spring Boot 4.1.2, PostgreSQL 16 and Flyway based modular-monolith POS backend.

## Architecture
Java package and Maven groupId are **`com.fac.pos`**. Feature-first module packages follow FAC ERP and Porsuk conventions (controller, service, repository, entity and DTO as needed). Legacy reference app `kemallaydn/mobile-sales-new` is read-only.

## Shared authentication
The existing, independently released `identity-login-spring-boot-starter:1.0.0` is consumed **as a dependency**. Shared library source and interfaces are not changed for POS. Private GitHub Packages publication was successful: [run #43597458980](https://github.com/kemallaydn/identity-login/actions/runs/43597458980).

The local `CurrentPosIdentity` adapter requires the library's verified principal. `GET /api/v1/auth/me` needs an active, explicitly provisioned POS user; additional business endpoints remain denied until reviewed. Self-service login/registration are currently disabled.

## Development prerequisites
- Java 25, Maven, Docker and PostgreSQL 16 for integration tests
- Private GitHub Package **read** access for `kemallaydn/identity-login` (Maven repository id `github-identity-login`)
- `IDENTITY_LOGIN_JWT_SECRET` set to a random secret of at least 32 characters before app startup, not committed to source
- `DB_URL`, `DB_USER`, `DB_PASSWORD` with a disposable local database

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
- [docs/TERMINAL_PROOF_PROTOCOL_V1.md](docs/TERMINAL_PROOF_PROTOCOL_V1.md): staged Ed25519 proof-of-possession protocol; terminal activation still closed
- [IMPLEMENTATION_PLAN.md](IMPLEMENTATION_PLAN.md): ordered tasks
- [PROJECT_STATUS.md](PROJECT_STATUS.md): actual implementation and verification status

## Current scope
The database, guarded auth, tenant/terminal lifecycle, legacy status/catalog response mappers, OpenAPI v1 and gated internal PMS getItem connector are **merged into main** (PRs #1, #4, #7, #8, #9, #10, #12, #13). Latest PMS feature CI passed **64 tests**. PMS network access is OFF by default; there is no verified live provider connection, product pricing service, sale/payment API, fiscal/receipt integration or production deployment.

## Device trust (staged)
Flyway V5 stores only independently approved public key bindings; default authority and registry are OFF. No hardware attestation issuer or terminal activation exists. See [device key trust v1](docs/DEVICE_KEY_TRUST_V1.md).

## Terminal revocation (V6 staged)
Terminal revocation also revokes its locally trusted public key and records
a durable, tenant-scoped **PENDING** external credential-cleanup obligation.
No external provider call or acknowledgment is implemented yet. See
[remote terminal revocation](docs/TERMINAL_REMOTE_REVOCATION.md).
