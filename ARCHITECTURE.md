# FAC POS architecture decisions — v1

## POS-ARCH-003 | Multi-source business direction (2026-12-01)

**Accepted direction, proposed technical interfaces, NOT yet implemented.** One FAC POS modular monolith supports backend-owned INTERNAL catalog/price/stock, optional EXTERNAL ERP/PMS and explicit per-capability HYBRID policy for authorized merchant/store. Exact authority is versioned and server-owned; no silent fallback on external pricing/stock outage. Mobile uses the same backend API for all modes. See [canonical design and phased plan](docs/POS_ARCH_003_MULTI_SOURCE_CATALOG_PRICING_INVENTORY.md) and [mobile companion](https://github.com/kemallaydn/fac-pos-mobile/blob/main/docs/architecture/POS_ARCH_003_MULTI_SOURCE_CASHIER_MOBILE.md). No code/DB/flag/financial change in the design PR.


## Approved package and repository boundaries
- Java package and Maven groupId: **`com.fac.pos` (DO NOT RENAME)**.
- One Java 25 / Spring Boot 4.1.2 modular monolith deployable in `kemallaydn/fac-pos-backend`.
- `kemallaydn/fac-pos-mobile`: separate React Native CLI TypeScript app.
- `kemallaydn/mobile-sales-new`: read-only contract/device/reference application.
- `kemallaydn/identity-login`: separate reusable shared starter repository, **never changed by POS work**.

## Feature-first package pattern (FAC ERP / Porsuk consistent)
```text
src/main/java/com/fac/pos/
  FacPosApplication.java
  config/
  security/
  common/
  identity/adapter/           # Auth principal bridge, NOT YET INTEGRATED
  authorization/
    entity/                   # MerchantMembership, StoreAssignment, MerchantRole
    repository/
    service/                  # PosAuthorizationService, PosPermission
  merchant/{entity,repository}/
  store/{entity,repository}/
  terminal/{entity,repository}/
  user/{entity,repository}/
  catalog/
  inventory/
  pricing/
  customer/
  sales/{controller,dto,entity,repository,service,mapper}/
  payment/{controller,dto,entity,repository,service,port,adapter}/
  refund/
  campaign/
  reporting/
  synchronization/
  audit/
  integration/{legacy,pos,provider}/
src/main/resources/db/migration/V1__pos_tenant_store_terminal.sql
```

Only directories with implemented files exist. Controllers do not call JPA repositories directly. Domain services own authorization and transactions. Payment providers use narrow ports/adapters as needed. Do not automatically scaffold universal api/application/domain/infrastructure folders.

## Implemented v1 data boundaries (verified in CI #43721325523 and subsequent runs)
- `pos_merchants` is the merchant/tenant root.
- `pos_stores` belongs to merchant via FK. Unique (merchant_id,id) exists for composite FK references.
- `pos_terminals` has a tenant-scoped composite FK (merchant_id,store_id) -> pos_stores(merchant_id,id).
- `pos_users.identity_id` stores external identity-login string ID; no copy of shared library's auth tables.
- `pos_merchant_memberships` binds active role to (merchant,user). `pos_store_assignments` uses composite FK to merchant membership and store of same merchant, preventing crossed assignments in database.
- Role policy (OWNER, MANAGER, CASHIER, AUDITOR): PROPOSED only; CASHIER can sell and read catalog, AUDITOR may view reports; store-scoped roles require assignment; needs product-owner confirmation.
- `PosAuthorizationService` combines active user/merchant/store and role/assignment checks, with `requireActiveTerminalForSale` for sale operations. No public endpoints added yet.

## Identity-login integration
- Shared identity-login v1.0.0 was released 2026-11-07 and successfully deployed to private GitHub Packages 2026-11-14 (workflow run #43597458980). FAC POS declares the starter dependency; consumer Maven resolution, real bearer validation and PostgreSQL application startup have been verified on self-hosted CI (e.g. #43720122780, #43721325523).
- Verify the starter artifact is obtainable and its Java 25 / Spring Boot 4.1.2 auth filter, entity scan and security chain coexist with this application. The access-token claims contain String identityId.
- Provide a POS-only current identity adapter. **Do not accept caller-supplied identity IDs as authorization evidence**.
- Protect future management endpoints with explicit actor/merchant/terminal permissions; no anonymous provisioning.
- Do not modify or fork shared identity-login.

## Financial design (proposed)
CREATED -> PAYMENT_PENDING -> PAYMENT_CONFIRMED -> RECORD_PENDING -> RECORDED -> RECEIPT_PENDING -> COMPLETE
Uncertain provider -> RECONCILIATION_REQUIRED; do not recharge after a timeout. TMS posting and receipt printing are separate states.

## Operations
PostgreSQL 16 and Flyway, Hibernate `ddl-auto=validate`, tenant constraints and audits. At-least-once outbox plus idempotent server receipt. No exactly-once network guarantee.
HTTPS, redacted logging, deny-by-default, no raw PAN/CVV, Testcontainers, security and device tests before production.
The bootstrap currently uses application.yml; config file format remains a separate decision.

## POS-BE-003 staged integration
The starter remains unchanged. A POS-local CurrentPosIdentity adapter accepts only LoginAuthenticationPrincipal from the shared security filter. Identity endpoints are disabled by default. GET /api/v1/auth/me requires authentication and a provisioned active POS user. Flyway V2 creates released v1.0.0 identity schema. See docs/IDENTITY_LOGIN_INTEGRATION.md. Integration status: verified in Java 25 / PostgreSQL16 CI. First-owner operator workflow and terminal attestation remain closed.

## Legacy API migration status (merged 2026-11-15)
- PR #9: fail-closed response status interpretation for LOGIN/PMS/TMS/PAYMENT_START/PAYMENT_STATUS with explicit UNKNOWN for unrecognized codes and synthesized TMS fallback.
- PR #10: `catalog.adapter.LegacyPmsCatalogMapper` distinguishes FOUND, synthetic NOT_FOUND and UNKNOWN, because the old client can generate a SUCCESSFUL response with null item barcode/code.
- Only observed product identifiers and description are normalized. Currency, VAT, inventory and pricing units remain unverified; no provider request or public catalog API was implemented.

## POS-INT-008 | New AI execution and backend-mobile handoff

See [AI_HANDOFF.md](AI_HANDOFF.md) and [docs/POS_BACKEND_DELIVERY_PLAYBOOK.md](docs/POS_BACKEND_DELIVERY_PLAYBOOK.md) for the practical issue-driven server development/CI/acceptance algorithm, cross-repository API handoff and market-first modern POS UI relationship. The mobile [architecture evolution plan](https://github.com/kemallaydn/fac-pos-mobile/blob/main/docs/architecture/MOBILE_ARCHITECTURE_EVOLUTION.md) clarifies that target libraries/folders are **proposals**, not shipping implementations.

Some sections above describe **dated historical snapshots** (including early identity integration notes); always inspect current code/config, actual feature flags, head SHAs and test evidence. Source models, exact arithmetic and passing CI do NOT prove provider price/stock/tax authority, fiscal approval or working hardware. The fundamental approved modular-monolith, identity isolation, authorization, Flyway and fail-closed payment rules remain unchanged.
