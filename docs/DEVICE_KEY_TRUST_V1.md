# POS-OPS-003: independently verified device public-key registry

Status: **staged for review, default-deny, NOT real hardware attestation**.

## Persistent key model (Flyway V5)
`pos_terminal_trusted_device_keys` stores only the Ed25519 **public** key in
canonical Base64 X.509 SPKI DER form, SHA-256 key fingerprint, SHA-256 of the
attestation evidence, independently verified issuer ID, verification period,
trusted operator ID, and `revoked_at`. It never stores any device private key,
raw manufacturer attestation data, or authorization credential.

- Composite `(merchant_id, store_id, terminal_id)` FK enforces tenant scope.
- A partial unique PostgreSQL index permits at most **one non-revoked key
  per terminal**, including under simultaneous admissions.
- Revocation is recorded rather than deleting the binding. A revoked key
  cannot be silently reactivated. Separate key rotation may admit another
  independently verified public key after revocation.

## Admission (internal service, no HTTP endpoint)
`TerminalDeviceKeyService.admit()`:
1. Requires server-verified actor identity with OWNER role and
   `MANAGE_TERMINALS` permission in the tenant/store.
2. Locks the terminal row and requires status `PENDING`; duplicates denied.
3. Passes bounded base64url signed evidence to
   `DeviceAttestationAuthority.verify(merchantId,storeId,terminalId,evidence)`.
4. Accepts **only** the verified issuer/key/validity returned by the
   independent authority. The client cannot submit an arbitrary public key
   and make it trusted.
5. Validates canonical Ed25519 SPKI, expiry, issuer format; writes
   attestation fingerprints and transactional audit event.

The production `DisabledDeviceAttestationAuthority` ALWAYS returns empty.
There is no integrated root CA, manufacturer service or trusted key issuer.
Therefore there is currently no way to admit a key using production default
wiring. Test mocks are **not a manufacturer attestation mechanism**.

## Operational toggles (both default false)
```text
FAC_POS_DEVICE_TRUST_REGISTRY_ENABLED=false
FAC_POS_DEVICE_TRUST_AUTHORITY_ENABLED=false
```
- A production registry resolver exists but requires **BOTH** flags true.
- The default `DisabledTrustedTerminalKeyResolver` denies all keys.
- Enabling authority without deploying its independently verified
  implementation fails startup. Neither flag is an attestation shortcut.
- Registry resolver rejects unknown, revoked, expired, malformed public keys
  and any terminal not `PENDING`.
- The resolver only supports future proof-of-possession checks. It does NOT
  activate terminals or provide sale rights.

## Revocation
- `TerminalDeviceKeyService.revoke()` is OWNER-only, scoped to an actual
  merchant/store/terminal, sets `revoked_at` and writes audit in the same
  transaction. Repeating revocation is idempotent.
- Revocation of terminal status independently prevents key resolution, but
  **out-of-band vendor certificates and remote credentials are not yet
  revoked**. This requires a separate integration and acknowledgment.
- Administrator/DB privileges must be restricted in production to protect
  the trust registry from unreviewed direct inserts or updates.

## Still blocked
- Independently trusted device attestation provider/root trust store;
  certificate chain, nonce and manufacturer certificate revocation checks.
- Approved key provisioning and secure distribution channel, client device
  proof enrollment UX, server rate-limits and certificate expiration cleanup.
- Hardware and fiscal certification, validated provider credentials.
- Audited PENDING -> ACTIVE transition with hardware attestation AND remote
  credential activation; no activation method or HTTP route was added.
- Settlement, fiscal recording, sale and payment operations stay closed.

## Tests
- Owner-only enrollment, disabled authority denial, malformed evidence,
  expired attestation, duplicates, terminal revocation and OWNER-only key
  revocation.
- DB-backed resolver has positive/negative test-only key fixtures.
- PostgreSQL Testcontainers verifies V5 composite FK, partial uniqueness and
  revocation followed by replacement, while production default resolver
  remains denying even existing fixtures.
- No real provider or manufacturer endpoints are contacted by CI.
