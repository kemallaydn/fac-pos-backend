# LEG-138 | Structured audit text admission and sensitive logging boundary

Partial source security work for [LEG-138 #143](https://github.com/kemallaydn/fac-pos-backend/issues/143). Frozen legacy reference: `mobile-sales-new@6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/Logging.js`. That large source mixes payment/receipt calculations, raw Redux cart/discount data (including `addLog('mapDiscountData_item:' + JSON.stringify(item))`) and external TMS logging HTTP Authorization; none of its raw objects, production credentials, broad logging or native payment methods are copied.

## Existing backend audit boundaries, observed

- `PosAuditService.record` is an internal, transaction-coupled write to `PosAuditEventRepository`; `pos_audit_events` Flyway V3 stores UUID merchant/store/terminal/actor/subject IDs, a 48-char action code, optional 128-char approval_reference and created_at. No arbitrary JSON or PAN field exists in this entity.
- `OwnerAuditHistoryService` is a strictly merchant/active-OWNER-scoped GET projection. It SELECTs a hard-coded allowlist of 11 operational action codes and only `id, action, created_at, actor_user_id, subject_id, store_id, terminal_id`; `OwnerAuditHistoryResponse.Entry` deliberately lacks `approvalReference`, identity IDs, email, bank/provider payload, passwords and transaction amounts. No new HTTP endpoint or response field added.
- Operator and first-OWNER provisioning are **internal-only, disabled by default**; approval reference is a tracking ID, not cryptographic approval, and their existing approved fixture `APPROVAL-REF-001` is preserved.

## New narrow fail-closed write policy

- `PosAuditService.record` admits only ASCII uppercase underscore-coded audit actions `[A-Z][A-Z0-9_]{0,47}`. It rejects empty, lower-case, newline, embedded JSON, space and oversized action text **before DB write** without echoing attacker-provided text in an exception.
- Non-null `approvalReference` is admitted only for `OWNER_BOOTSTRAPPED` and `OPERATOR_PROVISIONED`. Both remain internal/disabled-by-default operator workflows. Reference must be a compact single-line 1–128-char ASCII ticket with simple `A-Z/a-z/0-9 . _ : / -` characters; direct URLs, emails, spaces, CR/LF, query strings, raw JSON and oversized values are excluded.
- Common secret-looking prefixes (`Bearer`, `Basic`, `eyJ` JWT-like) and pure >=11 digit references resembling a phone/PAN/TCKN are blocked, without exposing submitted text through error messages. A syntactically valid tracking reference could still contain a secret: **this is not a general-purpose PII detector or complete token redactor**, and trusted provisioning callers must supply approved non-sensitive IDs.
- All existing valid internal fixed action identifiers, stored UUIDs and owner history field projections remain intact. No database migration, logger package, provider API, token log, new port or financial event operation is added.

## Tests and release caveats

| Evidence | Gate |
| --- | --- |
| Existing OWNER_BOOTSTRAPPED tracking ticket persists unchanged, UUIDs retained | New `PosAuditServiceTest.acceptedAuditActionStoresOnlyTypedIdentifiersAndApprovedTrackingReference` |
| Existing null-reference membership/device events persist | New `PosAuditServiceTest.nullApprovalReferenceRemainsAllowedForExistingNonProvisioningEvents` |
| Malformed action, malicious reference, email, bearer/JWT, PAN-looking digits, script/JSON and excessive text all fail closed with no repository save, no echoed payload | New `PosAuditServiceTest` rejection tests |
| Owner history response DTO remains allowlisted and excludes sensitive fields | New reflection/source regression and existing `OwnerAuditHistoryService` + PostgreSQL integration checks |
| Java 25, Maven/JUnit/Mockito, Spring Boot 4.1.2, PostgreSQL, Flyway, source/contracts | Required backend **exact-head** self-hosted Actions SUCCESS; no local Maven execution claimed |
| Full application logback/slf4j, third-party stack traces, HTTP access logs, upstream `identity-login`, payment/fiscal provider log sinks, PII classification, prod retention | **NOT AUDITED / NOT RUN** by this PR |
| Real provider, terminal, financial messages and compliance/security review | **NOT AUTHORIZED**; no money/secret logging allowed |

## Backward compatibility and follow-up

A previously accepted free-text `approvalReference` containing spaces, email, URL or other characters is now deliberately rejected at the internal audit service; callers must supply a separate safe tracking ticket, not confidential approvals/PII. This is a security tightening and must be reviewed before enabling default-off provisioning. **Do not weaken it to silently scrub an approval identifier**: audit tracking referential integrity and exact text match are important, and indiscriminate masking changes business meaning.

Keep [LEG-138 #143](https://github.com/kemallaydn/fac-pos-backend/issues/143) **OPEN** for independent security review, full log sink and exception logging inventory, DB access/retention controls, approved redaction/audit policy and real provider/financial acceptance. This is only a bounded foundation, not general application logging certification.

## 2026-12-10 | Closed action vocabulary

The previous syntax-only action gate accepted arbitrary uppercase strings, including strings containing personal or payment data. `PosAuditService` now admits only the 34 fixed producer codes found in the 21 production caller files at main `9dbc5301cb42c667f3e0106f5be39858db5467c5`. New producer codes require explicit registry review. Unknown codes fail before persistence with the same generic message; the existing tracking-reference policy, UUID fields, read projection and historical records are unchanged. Two new unit tests preserve all observed codes and reject syntactically valid but unregistered action payloads. No direct SQL enforcement or general log sink/PII certification; #143 remains open. Full CI pending.
