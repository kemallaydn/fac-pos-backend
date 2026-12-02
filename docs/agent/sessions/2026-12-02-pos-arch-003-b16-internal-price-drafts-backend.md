# POS-ARCH-003 B1.6 | Store-scoped INTERNAL DRAFT pricebook foundation

## STARTED 2026-12-02T11:44:39.651Z
- Connected GitHub source editing. Backend `kemallaydn/fac-pos-backend`, branch `feat/pos-arch-003-b16-internal-price-drafts` from verified exact main `8957c8236d0c7dcbb7f7a4a4c5f6e24061acfb91`; mobile main `42805d1ee64b8194f50b9c89991fe89a18aa1fdd`, both repos **zero open PR** at START. Backend scoped [issue #189](https://github.com/kemallaydn/fac-pos-backend/issues/189), parent epic #178 and mobile #327 remain OPEN.
- Confirmed backend B1.5 PR #188 merged with Java25/Postgres 563/563 PASS. Read mandatory AGENTS.md, AI_HANDOFF.md, SESSION_STATE.md, docs/agent/SESSION_PROTOCOL.md, source V1 and V36 Flyway, Store/Product entities, pricing exact minor unit models, PosAuthorizationService, audit, current plan/status and design.
- B1.6 deliberately restricts to **new store-scoped unapproved DRAFT price records only**. No sellable price, tax/rounding, units, provider, quote issuance, inventory, fiscal/PSP, production enablement or mobile code in this PR. Never treat a draft as a current price. New PostgreSQL V37 + Hibernate entity, source-only default-OFF admin service with MANAGE_CATALOG and @Version CAS, audit, unit/real-Postgres integration, typed documentation. Future authenticated REST and approved price activation separate issues.
- No local Maven/Java run; **full exact PR HEAD Java25/PostgreSQL Testcontainers CI SUCCESS** and expected-head merge required. No production/financial feature flag change. Existing M1-M3 POST/list/edit strict mobile DTOs immutable.

## CHECKPOINTS
