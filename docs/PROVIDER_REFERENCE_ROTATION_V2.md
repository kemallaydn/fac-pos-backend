# POS-BE-007E | Immutable provider evidence + append-only AES key rotation

**Status: DRAFT / INTERNAL ONLY / ALL RECONCILIATION FEATURES DEFAULT OFF.**
Stacked on POS-BE-007D PR #23 and, transitively, PRs #22–#19.

## Reason

V11 supports only an AES-256-GCM V1 secret. Replacing that secret in place
would make historical encrypted provider references unreadable. Updating the
old ciphertext in place would destroy a useful audit trail. V12 adds a
**non-destructive, versioned V2 rewrap**, while leaving the original V1
record byte-for-byte unchanged.

This is key-version **staging**. It is NOT a complete KMS-based rotation
procedure and does NOT permit deletion of the old key.

## V12 schema and immutability

New `pos_sale_provider_reference_vault_versions`:
- One `(binding_id, key_version=2)` row per independently verified V10
  provider reference binding; no card data or plaintext provider IDs.
- Composite FK binds merchant/store/terminal/sale/provider kind to the
  original verified V10 binding. Parent row cannot be reassigned.
- Stores fresh 12-byte nonce and AES-256-GCM ciphertext with 128-bit tag.
  `created_by_user_id`, creation time and original verified binding scope
  are preserved. It contains no secrets.
- `INSERT ... ON CONFLICT DO NOTHING` followed by a read-back and decrypt /
  fixed-length digest comparison. A duplicate never overwrites ciphertext.

Flyway V12 also installs `BEFORE UPDATE OR DELETE` reject triggers on
**all three** evidence tables: V10 bindings, V11 vault, V12 vault versions.
Application-side checks alone do not make an audit record immutable.

**Operational caveat:** The database owner or sufficiently privileged DBA
can still drop a trigger. Production roles must be restricted: the app
should be a non-owner with INSERT/SELECT only on evidence tables, never
DDL, UPDATE or DELETE. Configure and test grants before production.

## V1 and V2 cryptographic domains

- `FAC_POS_PROVIDER_REFERENCE_VAULT_KEY_V1`: original 32-byte Base64
  server key for V1.
- `FAC_POS_PROVIDER_REFERENCE_VAULT_KEY_V2`: independent, different
  32-byte Base64 server key for V2.
- V2 uses a distinct AES-GCM authenticated-data domain
  `fac-pos-provider-reference-vault-v2`. The same binding scope, issuer
  and HMAC are included in the length-framed AAD.
- V1/V2 ciphertext cannot be cross-decrypted, even if someone accidentally
  configures matching key material. A production secrets policy must
  additionally prohibit actually reusing V1 key bytes as V2.
- A fresh nonce is created for each V2 encryption.
- **Read priority:** If V2 exists, decrypt V2 ONLY. Missing/incorrect
  V2 key, malformed envelope or corrupted authentication tag fails closed;
  NEVER downgrade to V1 merely because V2 is broken.
- If no V2 exists, the original V1 path is retained. A V2 reference can be
  read with V1 secret absent once that specific row was rewrapped.

## Owner-authorized rotation flow

`ProviderReferenceRotationService.rotateForOwner`:
1. Requires `FAC_POS_PROVIDER_REFERENCE_ROTATION_ENABLED=true`
   and separately enabled vault with both encryption keys available.
2. Requires an authenticated merchant/store user with
   `MANAGE_TERMINALS` AND exact `OWNER` role. Managers, cashiers,
   auditors and outsiders are denied. No REST endpoint or scheduler exists.
3. Loads an existing, exactly tenant/store-scoped verified V10 binding.
4. Decrypts original V11 V1 escrow in server memory, seals with V2 domain
   and key, appends a V12 row, then reads back and verifies identical content.
5. Records `PROVIDER_REFERENCE_REWRAPPED_V2` audit **in the same transaction**
   as the V2 insert. A failed audit, ciphertext verification or DB write
   rolls back the new row. Repeated rewrap is idempotent with no new audit.

No provider API, card charge, TMS submission, refund, outbox worker, case
resolution or mobile controller is added.

## Required rollout sequence (not executed)

1. Review the provider contract, evidence authority and production financial
   controls before any enrollment or live financial operation.
2. Provision independently generated V1 and V2 AES keys in a proper server
   secrets manager / KMS. Store immutable, access-controlled encrypted backups;
   never commit keys to Git or mobile code.
3. Verify V12 migration and DB grants. Enable vault and rotation **only**
   within an approved maintenance control plane and restrict who can invoke.
4. Rewrap V1 records explicitly, one at a time, with transaction/audit.
   Record progress and verify decrypted equality before marking each done.
5. Keep V1 for any record not rewrapped and for **new escrow writes**, because
   the normal `ProviderReferenceVault.storeIfEnabled` path remains V1 in this
   PR. A separate feature must cut NEW writes over to V2 and verify full
   coverage before considering retirement of the V1 secret.
6. Build recovery rehearsal, monitoring for incomplete migration, KMS key
   rotation versions >2, retention/redaction approval and DB grants audit.

**Never remove V1 key automatically or claim full key retirement based on
this PR.** No bulk migration job exists.

## Verification

Automated tests cover:
- `ProviderReferenceVaultRotationTest`: V1 preserved, V2 write/read,
  duplicate safety, no silent downgrade, V2-only read after old key removal,
  missing key and cross-domain decryption denial.
- `ProviderReferenceRotationServiceTest`: OWNER only, disabled switch,
  denied store access, absent binding, immutable duplicate, failed audit path.
- `ProviderReferenceVaultIntegrationTest`: PostgreSQL16 Flyway V1–V12,
  V1/V2 byte-for-byte comparison, merchant FK, UPDATE/DELETE triggers,
  atomic V2/audit rollback and scoped encrypted round-trip.
- Prior Java25/crypto/V11 security tests remain in the full suite.

Code commit `61b6e4253ad8fa9e4f95516b7a6b4603361d8757` verified by
[GitHub Actions #43840709787](https://github.com/kemallaydn/fac-pos-backend/actions/runs/43840709787):
**190 tests, 0 failures, 0 errors, 0 skipped; Java 25 BUILD SUCCESS;
PostgreSQL 16 Flyway V1–V12 PASS**. A subsequent documentation-only HEAD
commit requires its own CI result. Even green unit/integration tests are NOT
a real bank, TMS or hardware certification. This is foundational only.

## Remaining financial blockers

- Provider-approved signed transaction evidence and independently authenticated
  READ-ONLY query API / correlating bank and TMS results
- Live terminal and identity attestation, customer/payment/fiscal contract
- Server-canonical monetary units, settlement ledger, secure mobile sync
- Provider outbox worker with fencing, reconciliation evidence and approvals
- Dedicated key-management roles, approvals, immutable audit storage,
  KMS-backed key lifecycle and incident recovery
- Full V2 write cutover before actual V1 key retirement

No `identity-login` or legacy `mobile-sales-new` code changes.
