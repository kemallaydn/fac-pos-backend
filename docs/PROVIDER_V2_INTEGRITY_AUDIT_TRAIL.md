# POS-BE-007I | Immutable access evidence for global V2 integrity scans

**State:** DRAFT / DEFAULT DENY / NO LIVE PROVIDER OR PAYMENT IO.
Stacked on PR #27 (POS-BE-007H) through PR #19.

## Problem and boundary

PR #27 cryptographically checks V2 escrow reference recoverability but has
no durable per-request evidence of who attempted the global scan or whether
the scan completed. In a financial back office, this access cannot be
silent even when it fails after decrypting data. This branch adds a
small, append-only event trail, WITHOUT returning/storing provider IDs,
card/customer data or AES ciphertext.

**Important:** A real independently verified global security-officer
authority remains unimplemented; its default still denies everyone.
The endpoint/control plane remains nonexistent and feature OFF.

## Flyway V14: append-only global scan events

`pos_provider_v2_integrity_audit_events`:
- `id` and server-generated per-page `scan_id` UUID
- `actor_hmac_sha256` derived with an **independent** 32+ byte server
  HMAC key, a framed actor domain and identity text; no raw identity
- `identity_verified`: false for DENIED/unverified claimed identities,
  true for successful independent security-officer authorization
- Optional HMAC of the requested cursor, never its raw V10 binding UUID
- `outcome` = DENIED | STARTED | SUCCEEDED | FAILED
- Bounded page size (1–100), examined count, UTC created timestamp
- One row per outcome per scan, plus a **partial UNIQUE index** that
  permits only one final outcome (DENIED/SUCCEEDED/FAILED) per scan ID,
  even when multiple processes race. DB CHECK constraints and append-only
  UPDATE/DELETE trigger (reusing Flyway V12 mutation guard)

The production DB role must be **non-owner** with SELECT/INSERT only and
NO UPDATE, DELETE, TRUNCATE or schema DDL. A superuser may still alter
triggers, so off-DB immutable evidence replication and retention controls
are outstanding.

## Runtime behavior

`ProviderReferenceV2IntegrityAuditService`:
1. Disabled feature, missing identity or invalid page size: reject BEFORE
   any global ciphertext query. Feature OFF makes no audit events.
2. Enabled audit with missing/malformed dedicated HMAC key:
   fail CLOSED. No global query, no undeclared audit bypass.
3. An independent security authority checks the actor. On denial or
   authority outage, append `DENIED`, with pseudonymized *claimed*
   identity and `identity_verified=false`. No provider ciphertext read.
4. Authorized actor: append `STARTED` in a separate database
   transaction, then decrypt at most 100 verified V2 records as before.
5. Success: append `SUCCEEDED` with examined count. Corrupt ciphertext,
   missing scope or other page failure: append `FAILED`; return a generic
   error that does not include vendor references/crypto internals.
6. Audit writes use `REQUIRES_NEW` via a separate Spring service. The
   `STARTED` event survives a rollback of the read-only page transaction.
   If the audit repository cannot write events, the scan fails CLOSED.
   `STARTED` without a terminal event is itself an incident to investigate.

No raw reference, actor identity, ciphertext or provider response is
stored in the journal. The service still returns only count/cursor/hasMore
and `v1KeyRetirementAuthorized=false` unconditionally.

## Secrets

`FAC_POS_PROVIDER_V2_INTEGRITY_AUDIT_ENABLED=false` by default.
`FAC_POS_PROVIDER_V2_INTEGRITY_AUDIT_HMAC_KEY` is a dedicated Base64
server-side secret with at least 32 bytes, never the provider reference
HMAC key or either AES V1/V2 secret. There is no key rotation support for
audit fingerprints in this PR. Implement versioning and recoverable KMS
secret lifecycle before enabling in production.

## Tests

- `ProviderReferenceV2AuditTrailTest`: absent/malformed/short HMAC key;
  unsafe actor, invalid page/count, denied row count and bounds.
- `ProviderReferenceV2IntegrityAuditServiceTest`: disabled access, denial
  and no scan, started+success with same scan ID, ciphertext error causing
  started+failed, missing audit key blocking all global DB reads.
- `ProviderReferenceV1WriteFenceIntegrationTest`: real PostgreSQL16 and
  Flyway V1–V14 with actor pseudonymization, append-only trigger, denied
  verification flag and a STARTED event surviving an outer DB rollback.
  Existing real AES-256-GCM multi-tenant pagination and wrong-key tests
  now persist V14 access events.
- Code and test HEAD `b473215e0b99f354a1bc0f1fa11d890592977069`
  passed [GitHub Actions #43855462265](https://github.com/kemallaydn/fac-pos-backend/actions/runs/43855462265):
  **239 tests, 0 failures, 0 errors, 0 skipped, BUILD SUCCESS,
  Java25 and PostgreSQL16 Flyway V1–V14**. Documentation-only commits
  after that HEAD need their own CI confirmation.

## Still missing before real security/officer operations

- Trusted, audited independent security officer identity issuer,
  server-side signed principal and per-action role review
- External immutable event replication, retention and HMAC key rotation
- Reliable application/DB least-privilege role separation and telemetry
  exclusion for sensitive scan parameters
- Fleet-wide consistent snapshot/coverage and dual-control approval before
  any V1 cryptographic key retirement
- Real signed bank/TMS status attestations, fiscal/payment semantics and
  safe reconciliation resolution

No key is retired, no V1 fence is closed, no payment/outbox worker is
enabled and no public financial/auditor HTTP route is introduced.
