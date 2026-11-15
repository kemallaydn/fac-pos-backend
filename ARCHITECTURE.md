# FAC POS architecture decisions — v1

## Approved package and repository boundaries
- Java package and Maven groupId: **`com.fac.pos` (DO NOT RENAME)**.
- One Java 25 / Spring Boot 4.1.2 modular monolith deployable in `kemallaydn/fac-pos-backend`.
- `kemallaydn/fac-pos-mobile`: separate React Native CLI TypeScript app.
- `kemallaydn/mobile-sales-new`: read-only contract/device/reference application.
- `kemallaydn/identity-login`: separate reusable shared starter repository, **never changed by POS work**.

## Package architecture: consistent with FAC ERP / Porsuk

```text
src/main/java/com/fac/pos/
  FacPosApplication.java
  config/
  security/
  common/
  identity/
    adapter/              # POS-specific bridge to published identity-login library
  authorization/
  merchant/
  store/
  terminal/
  user/
  catalog/
  inventory/
  pricing/
  customer/
  sales/
    controller/
    dto/
      request/
      response/
    entity/
    repository/
    service/
    mapper/
  payment/
    controller/
    dto/
    entity/
    repository/
    service/
    port/                 # Provider-independent contracts when needed
    adapter/              # Provider-specific implementation when needed
  refund/
  campaign/
  reporting/
  synchronization/
  audit/
  integration/
    legacy/
    pos/
    provider/
```

Not every directory exists yet. Create a module/package only when its first feature is implemented; no empty boilerplate.

## Class and dependency rules
HTTP controller -> application/business service -> repository, with DTO boundary and mapper if helpful. Services enforce tenant authorization. Domain logic must be unit-testable. Financial/provider integration uses narrow ports/adapters, no calls to another module's repository from controllers. The older universal `api/application/domain/infrastructure` package template is **not the default**.

## Shared identity-login integration (proposed, not installed yet)
- Publish/consume the already-existing `identity-login-spring-boot-starter` dependency as-is after compatibility and contract tests.
- Build `com.fac.pos.identity.adapter` to resolve authenticated actor and `com.fac.pos.security` for tenant/store/terminal authorization.
- Do not change shared library code, package, release version, authorization logic or interfaces solely for POS.
- Model hardware terminal authorization independently of employee login as needed. If the starter lacks a required contract, write a POS-local adapter or an explicit separate cross-project proposal.
- No authentication endpoint is functional yet.

## Topology
fac-pos-mobile (React Native CLI + SQLite journal/outbox + vendor-native SDK adapter)
  -> HTTPS / scoped authentication / idempotency-key
fac-pos-backend (modular monolith)
  -> PostgreSQL (transactional records and audit)
  -> external PMS/TMS/payment/e-invoice services via isolated adapters where permitted

## Sales and payment states — PROPOSED
CREATED -> PAYMENT_PENDING -> PAYMENT_CONFIRMED -> RECORD_PENDING -> RECORDED -> RECEIPT_PENDING -> COMPLETE
Uncertain provider result -> RECONCILIATION_REQUIRED; do not treat a network timeout as a confirmed failure.
A payment may be approved while a sale record is still pending. Never recharge because printing or TMS posting failed.

## Sync and idempotency
Client outbox is durable and transactionally written. Server deduplicates tenantId + terminalId + idempotencyKey, stores original response, and supports safe retries/backoff/manual reconciliation. No exactly-once network guarantee.

## Security and operations
Least privilege; HTTPS for remote API; redact logs; never persist PAN/CVV, credentials or signing secrets.
PostgreSQL 16, Flyway migrations and Hibernate `ddl-auto=validate` (currently existing bootstrap policy), health/metrics, Testcontainers and CI, gated release. No certification or hardware claims without actual tests.

## Open decisions
Application .properties versus .yml conventions, precise role model, auth-starter version/API compatibility, amount units and provider contracts. Existing bootstrap uses application.yml; do not silently switch configuration format when only reorganizing packages.
