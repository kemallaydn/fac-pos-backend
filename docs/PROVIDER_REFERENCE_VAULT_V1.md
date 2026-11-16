# POS-BE-007D: Encrypted provider reference vault v1 (internal only)

**Status:** DRAFT / DEFAULT OFF / NO EXTERNAL PROVIDER ACTION.
Stacked on provider reference proof binding PR #22 (and preceding PR #21/20/19).
The legacy `mobile-sales-new` app and shared `identity-login` library stay unchanged.

## Why this exists

PR #22 stores an immutable, server-keyed HMAC correlation anchor for a
provider-issued transaction ID. An HMAC is non-reversible, so it cannot by
itself supply the original provider ID to an independently authenticated
READ-ONLY status inquiry. This feature adds an **optional encrypted escrow**
for an already-verified V10 provider reference.

This is **not** permission to charge a card, retry a TMS sale or mark a
reconciliation case complete.

## Database / cryptography

Flyway V11: `pos_sale_provider_reference_vault`.
- Primary key = exact V10 verified `binding_id`.
- Composite foreign key enforces `binding_id + merchant_id + store_id +
  terminal_id + sale_key_id + provider_kind` against the immutable verified
  V10 binding. Cross-tenant record swapping fails at the SQL level.
- `key_version=1`, fresh 12-byte nonce and AES-256-GCM `bytea` ciphertext.
  GCM tag is 128 bits. No raw reference/secret/customer/card data is stored.
- Additional authenticated data (AAD) includes length-framed version domain,
  binding ID, merchant/store/terminal, sale key, ACQUIRER/TMS type, verified
  issuer and immutable V10 reference HMAC. Any scope/issuer/HMAC substitution
  fails authentication even if DB access is compromised.
- Application-level insert-only record with `ON CONFLICT (binding_id) DO
  NOTHING`. On duplicate, decrypt the existing row and verify it is the SAME
  reference. No blind overwrite, no automatic deletion/TTL. **Database-wide
  immutability still requires restricted UPDATE/DELETE privileges or a trigger
  before production**; INSERT-only application logic is not a DB privilege.
- The key is an exactly 32-byte Base64-decoded **server-side secret**.
  The key is never logged, embedded in mobile code or saved in PostgreSQL.

## Integration

`SaleProviderReferenceBindingService.register()` still verifies a trusted
provider attestation, active terminal, merchant/store/user, sale reservation
and V10 HMAC/evidence binding FIRST. If vault escrow is enabled, it encrypts
the trusted provider reference and writes vault row and audit alongside the
V10 row in the **same Spring database transaction**. Any failed encryption,
duplicate conflict, audit failure or DB write rolls the unit back.

A previously verified HMAC-only binding can be escrowed only after new trusted
attestation of the EXACT SAME provider reference. If escrow is first created,
`PROVIDER_REFERENCE_VAULTED` is audited; duplicate escrow is not audited again.

`ProviderReferenceResolver.resolveForInternalInquiry()` is read-only. It:
- Requires server-side authenticated user, `VIEW_REPORTS`, merchant/store,
  OPEN reconciliation case, sale reservation and exact verified provider type.
- Does not resolve a revoked/closed/nonexistent case or a different terminal.
- Returns a reference in **server memory only** to a trusted internal adapter.
  It must NEVER be wired to REST/GraphQL, a customer/operator DTO, telemetry
  or logs. For a missing provider binding, it returns empty; for missing
  ciphertext or invalid key/integrity, it fails closed.
- Makes no provider network request and never publishes outbox records.

## Default OFF

Independent switches (all default false):
- `FAC_POS_PROVIDER_REFERENCE_BINDING_ENABLED` (existing V10)
- `FAC_POS_PROVIDER_REFERENCE_VAULT_ENABLED` (new)
- `FAC_POS_PROVIDER_REFERENCE_RESOLUTION_ENABLED` (new)

`FAC_POS_PROVIDER_REFERENCE_HMAC_KEY` (existing V10) must be 32+ bytes of
base64-decoded server key. `FAC_POS_PROVIDER_REFERENCE_VAULT_KEY_V1`
is an **independent** 32-byte base64 AES key. Never reuse the HMAC key.
Secret storage requires external secrets management. Do not enable this
feature until a real approved provider-signed verifier exists: the default
`ProviderReferenceAttestation` still denies every proof.

## Test plan

- `ProviderReferenceCipherTest`: random nonce, round trip, ciphertext/nonce
  tampering, wrong key, changed merchant/binding, invalid/oversize reference,
  malformed envelope and missing secret.
- `ProviderReferenceVaultTest`: first insert, duplicate same reference,
  conflicting duplicate, disabled vault, missing key/ciphertext, unknown version.
- `ProviderReferenceResolverTest`: permission, OPEN case, tenant/sale scope,
  missing provider binding and disabled resolution.
- `ProviderReferenceVaultIntegrationTest`: PostgreSQL16/Flyway V1-V11,
  actual encrypted row round trip, duplicate, merchant isolation,
  audit-and-vault transaction rollback.

Verified code commit `8536e9a6660c30a427887b2f380b5f9887184a41` on
[GitHub Actions #43837767459](https://github.com/kemallaydn/fac-pos-backend/actions/runs/43837767459):
**173 tests, 0 failures, 0 errors, 0 skipped; Java25 BUILD SUCCESS;
PostgreSQL16 Flyway V1-V11 PASS.** A subsequent documentation-only commit
requires its own CI to establish exact-head verification.

## Explicit operational blockers

1. No trusted real-world provider attestation, vendor reference, verified
   card-acquiring or TMS status protocol yet. No vendor I/O in this PR.
2. The AES key version is **v1 only**. Implement audited rewrapping, separate
   key-rotation schedule, key backup, lost-key recovery and restrictive DB
   UPDATE/DELETE privileges or immutable-row triggers before production.
3. Server may hold the clear reference briefly while a future trusted adapter
   queries the provider. Strict limits on logs, telemetry and provider
   credentials are mandatory.
4. No safe transaction outcome decision can be made from a single provider's
   response. OPEN reconciliation cases still require operator review.
5. No financial HTTP API, webhook, automatic outbox worker, provider capture,
   refund, status retry or fiscal transaction is enabled.
6. Mobile prepayment stable UUID, real terminal trust, PCI/PSD2 (if applicable),
   reconciliation evidence retention, provider idempotency and operator
   authorization remain separate product approval gates.

**A verified reference identifier is not proof of a captured payment.**
