# Architecture decisions — v0

## Topology
fac-pos-mobile (React Native CLI, SQLite outbox + native POS SDK adapter)
    -> HTTPS + scoped auth + idempotency-key
fac-pos-backend (modular monolith)
    -> PostgreSQL (transactional state, audit, migrations)
    -> authorized external PMS/TMS/payment/e-invoice providers via isolated adapters

## Modular monolith
auth, merchant, store, terminal, catalog, pricing, inventory, customer, basket, sales, payment, refund, promotions, report, synchronization, audit, integration. Each module may expose api/application/domain/infrastructure packages; no cross-module database repository reach-through.

## Sales state machine (proposed, requires domain review)
CREATED -> PAYMENT_PENDING -> PAYMENT_CONFIRMED -> RECORD_PENDING -> RECORDED -> RECEIPT_PENDING -> COMPLETE
Timeout or uncertain PSP result -> RECONCILIATION_REQUIRED. Terminal failure -> FAILED only after authoritative confirmation.
A payment may be approved while TMS posting is pending. Do not charge again merely because TMS failed.

## Sync and idempotency
Client persists event+request ID to durable outbox; server uniquely constrains tenantId+terminalId+idempotencyKey and stores canonical response. At-least-once delivery plus idempotent processing, not a claim of exactly-once networks. Retry on retryable failures with jitter and capped backoff. Dead-letter/manual reconciliation for repeated failure.

## Security
No embedded shared credentials or signing material. Auth, short-lived tokens, terminal identity, tenant authorization, HTTPS-only for cloud interfaces, sanitized telemetry, rate limiting, audit on refunds and privilege changes. Do not persist raw PAN/CVV.

## Operations
Flyway migrations; health/readiness; JSON logging without PII; metrics; CI with Testcontainers; gated release and rollback. No production deployment until tests, security review and real device certification/compatibility review.
