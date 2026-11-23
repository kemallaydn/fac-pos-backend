# POS-BE-022 | OWNER operational audit read-only history

## Purpose

An active merchant OWNER can inspect already recorded role, operator and terminal lifecycle events without obtaining private approval details, provider references, identity-login data or any capability to change state. Audit events already exist in `pos_audit_events` (Flyway V3); this feature adds **no new write path**.

## HTTP contract

`GET /api/v1/merchants/{merchantId}/audit-events?limit=20&beforeAt=ISO_TIMESTAMP&beforeId=UUID`

- Requires a verified bearer principal, still-active shared identity, still-active POS user, active exact merchant and active **OWNER** membership for the merchant. The actor cannot be chosen via JSON, query or `X-Identity-Id`. A non-OWNER or foreign tenant sees 403, unauthenticated request 401, invalid bound/cursor 400.
- Response fields: `merchantId`, `events` array and nullable `nextBeforeAt`, `nextBeforeId`. Each entry is only `eventId`, `action`, `occurredAt`, `actorUserId`, `subjectId`, `storeId`, `terminalId`. Nulls are explicit, no raw `approvalReference`, `identityId`, `email`, provider reference or financial details.
- Action allowlist: MEMBERSHIP_GRANTED, MEMBERSHIP_ROLE_CHANGED, MEMBERSHIP_DEACTIVATED, OPERATOR_PROVISIONED, STORE_ASSIGNED, TERMINAL_REGISTERED, TERMINAL_SUSPENDED, TERMINAL_REVOKED, TERMINAL_ACTIVATED, DEVICE_KEY_ADMITTED, DEVICE_KEY_REVOKED. Other actions, including any provider/TMS/PSP or financial events, are invisible.
- The timestamp cursor binds as an explicit UTC `OffsetDateTime`/TIMESTAMPTZ value, never a driver-ambiguous local `java.sql.Timestamp` comparison. PostgreSQL integration verifies equivalent cursors with different timezone offsets.
- Flyway V17 adds a same-merchant compound `(merchant_id, created_at DESC, id DESC)` index matching the stable keyset order; the PostgreSQL integration test asserts that migration created it. Index supports deterministic paging without sorting an entire merchant's audit stream.
- Page size default 20, 1–50 accepted, SQL fetches limit+1. The cursor is a **pair**; neither can be omitted if the other exists. SQL always filters `merchant_id` and allowed actions, ordering `created_at DESC, id DESC` and applying the exclusive composite `(created_at,id)` bound. Supports equal timestamps without missing entries. No offset pagination assumptions. `Cache-Control: no-store`.
- Only GET is allowed by Spring Security. This is neither a full immutable compliance export nor a guarantee that the underlying database is tamper-proof; live auditor controls and retention policy require independent review.

## Verification

- Real PostgreSQL16 Testcontainers and Spring session integration checks: two same-time allowlisted events across pages, withheld `approval_reference` and forbidden provider action, owner JWT with a forged identity header ignored, foreign merchant event excluded, cashier denied, malformed cursor/limit rejected, POST denied, explicit no-store response.
- Contract test binds OpenAPI path and DTO to the actual new Spring controller. Actual runtime route inventory must match exact exposed verbs.
- Java25 exact-head CI and post-merge main CI remain mandatory. Device attestation, production login, trusted provider quotes/stock/payment and fiscal compliance remain BLOCKED. Do not retrofit this feature to `mobile-sales-new` (legacy read-only).
