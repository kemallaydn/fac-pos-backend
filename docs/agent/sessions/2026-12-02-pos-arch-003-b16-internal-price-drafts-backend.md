# POS-ARCH-003 B1.6 | Store-scoped INTERNAL DRAFT pricebook foundation

## STARTED 2026-12-02T11:44:39.651Z
- Connected GitHub source editing. Backend `kemallaydn/fac-pos-backend`, branch `feat/pos-arch-003-b16-internal-price-drafts` from verified exact main `8957c8236d0c7dcbb7f7a4a4c5f6e24061acfb91`; mobile main `42805d1ee64b8194f50b9c89991fe89a18aa1fdd`, both repos **zero open PR** at START. Backend scoped [issue #189](https://github.com/kemallaydn/fac-pos-backend/issues/189), parent epic #178 and mobile #327 remain OPEN.
- Confirmed backend B1.5 PR #188 merged with Java25/Postgres 563/563 PASS. Read mandatory AGENTS.md, AI_HANDOFF.md, SESSION_STATE.md, docs/agent/SESSION_PROTOCOL.md, source V1 and V36 Flyway, Store/Product entities, pricing exact minor unit models, PosAuthorizationService, audit, current plan/status and design.
- B1.6 deliberately restricts to **new store-scoped unapproved DRAFT price records only**. No sellable price, tax/rounding, units, provider, quote issuance, inventory, fiscal/PSP, production enablement or mobile code in this PR. Never treat a draft as a current price. New PostgreSQL V37 + Hibernate entity, source-only default-OFF admin service with MANAGE_CATALOG and @Version CAS, audit, unit/real-Postgres integration, typed documentation. Future authenticated REST and approved price activation separate issues.
- No local Maven/Java run; **full exact PR HEAD Java25/PostgreSQL Testcontainers CI SUCCESS** and expected-head merge required. No production/financial feature flag change. Existing M1-M3 POST/list/edit strict mobile DTOs immutable.

## CHECKPOINTS

## CHECKPOINT 2026-12-02T11:47:11.742Z | B1.6 SCHEMA/SERVICE/TEST SOURCE AUTHORED; CI NOT RUN

- New `V37__internal_price_draft_master.sql` with tenant composite store/product FKs, unique scope, exact positive BIGINT, explicit currency scale, row_version, DRAFT-only check, timestamps. JPA `InternalPriceDraft` state only DRAFT and scoped repository. Default-OFF `fac.pos.pricing.internal-draft-enabled`; no HTTP, quote, price read or payment consumer.
- `InternalPriceDraftService` source-only trusted MANAGE_CATALOG active merchant/store + product guard, insert/read/expectedVersion revise, JPA optimistic CAS and transactionally audited writes. Unit `InternalPriceDraftServiceTest`, real PostgreSQL16 `InternalPriceDraftIntegrationTest` for tenant constraints, stale writes and audit rollback; default-off test asserts service bean absent.
- `docs/POS_ARCH_003_B16_STORE_PRICE_DRAFTS.md`, plan/status updated. Local Java/Maven NOT RUN. Exact-head CI mandatory before merge; product M1-M3 transport unchanged, parent #178/#327 OPEN.

## CI REPAIR 2026-12-02T11:50:32.546Z | V37 PRODUCTION-MIGRATOR EXPECTATION
- Exact PR #190 head `caaaacea33b7bb655574cd510d4552febafb70da`, full [Java25/PostgreSQL CI #46874704667](https://github.com/kemallaydn/fac-pos-backend/actions/runs/46874704667) FAIL only **1/576** assertion: `ProductionMigrationBoundaryIntegrationTest.productionProfileStartsOnlyAgainstAlreadyMigratedSchema` hardcodes last Flyway version `36`, but V37 correctly applies with separate migration owner; entire new unit/real PostgreSQL price draft suite passed, no other failing tests.
- Update production boundary assertion to V37, assert new draft table exists, default-off price service property false and nonowner runtime has no INSERT privilege on price drafts. Keep migrator vs runtime separation; no PROD grants, no financial feature enabled or migration deletion. Recheck full exact new-head CI before merge.
