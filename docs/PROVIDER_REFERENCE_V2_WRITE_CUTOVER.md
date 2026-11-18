# POS-BE-007F | Direct V2 provider reference writes + migration readiness inventory

**State: DRAFT / INTERNAL ONLY / DEFAULT V1 / PROVIDER INTEGRATION OFF.**
Stacked on POS-BE-007E PR #24 (and #23, #22, #21, #20, #19).

## Goal

V12 introduced append-only V2 ciphertext for one-at-a-time rewraps of
existing V1 references. New verified references still went to V1. This
branch adds a **feature-flagged writer cutover** for NEW independently
attested provider references, without overwriting old records, lowering
provider trust requirements, or implying the old key may be removed.

## Configuration and storage

`FAC_POS_PROVIDER_REFERENCE_VAULT_WRITE_VERSION=1` is the default.
- `1`: preserve the V11 V1 encryption and insert behavior when no V2
  row exists. If a valid V2 row exists, validate it and do not create
  a redundant V1 copy. If a V2 row is unreadable or corrupted, FAIL CLOSED
  instead of ignoring it or downgrading.
- `2`: require a valid server-owned V2 256-bit key and the trusted
  authenticated operator ID from `SaleProviderReferenceBindingService`.
  A new provider reference is sealed directly with the V2 AES-GCM key and
  independent V2 AAD domain. The V12 append-only row includes the actor.
  No V1 row is created for a new V2-only binding.
- Unsupported versions cause startup failure. A missing V2 key or missing
  trusted actor rejects V2 writes, even if a V1 key is present.
- V10's strict verified-reference HMAC/evidence check, V10/V11/V12 scoped
  composite FKs, immutable triggers and transaction+audit boundaries remain.
- `FAC_POS_PROVIDER_REFERENCE_VAULT_ENABLED=false` and
  `FAC_POS_PROVIDER_REFERENCE_BINDING_ENABLED=false` stay default OFF.
  The default provider attestor still DENIES all evidence. Enabling the
  write-version setting alone never starts a vendor query or payment.

## Mixed V1/V2 behavior

1. V2 row already exists: authenticate exact binding and compare its
   plaintext only in server memory, even if the deployment has rolled
   write-mode back to V1. If V2 is invalid, reject. No auto-repair.
2. Historic V1-only row + V2 write requested: decrypt original V1 first,
   require identical independently verified reference, then append V2
   and verify read-back. Both keys are required for this transition.
   The original V1 row is not modified or deleted.
3. Neither V1 nor V2 exists: V2 write needs only the V2 key. No V1 key is
   needed to store or later read this new reference.
4. V2 missing + V1 mode: retain original V1 behavior and checks.
5. All store operations are invoked inside the independently verified
   V10 registration transaction. Newly appended V2 and the
   `PROVIDER_REFERENCE_VAULTED` audit either commit together or roll back.

**No bulk rewrap, no key removal and no remote acquiring/TMS query.**

## Owner-scoped migration inventory

`ProviderReferenceVaultReadinessService.inspect` is a READ-ONLY,
owner-only internal service (no HTTP/controller) with independent
`FAC_POS_PROVIDER_REFERENCE_READINESS_ENABLED=false` flag.

It requires server-side `MANAGE_TERMINALS` and exact `OWNER` role
before querying **only the requested merchant/store**:

- `versionOneWithoutV2`: V11-only records still needing the V1 key
- `versionTwoRecords`: V12 records (whether rewrapped or created new)
- `verifiedWithoutEscrow`: V10 attested bindings with neither V11
  nor V12 ciphertext
- `globalV1RetirementAuthorized=false` is a hard constant. It is NOT
  computed from this store's counts.

Zero V1-only rows in one store are NOT deployment-wide retirement proof.
No endpoint for global inventory, no managed secrets rotation workflow,
no KMS approvals, no key backup or emergency restoration exists yet.

## Test plan

- `ProviderReferenceVaultV2WriteTest`: V2-only insertion and duplicate,
  legacy V1 equality required before V2 append, conflict, key missing,
  actor missing, no-downgrade when rolling settings back to V1, corrupted
  V2 and unsupported configured write version.
- `ProviderReferenceVaultReadinessServiceTest`: OWNER-only tenant scoped
  counts, denied manager/non-owner and disabled feature.
- `ProviderReferenceVaultIntegrationTest`: real PostgreSQL 16 /
  Flyway V1–V12, direct V2 insertion with no V1 row, mixed migration
  inventory, V1 ciphertext byte-for-byte unchanged and atomic
  V2 insert + audit rollback.
- All previous Java25/V10/V11/V12 tests must remain green.

Code commit `7617fb772ae4ea55dca278f9cf28afcd12558b05` verified on
[GitHub Actions #43845303029](https://github.com/kemallaydn/fac-pos-backend/actions/runs/43845303029):
**206 tests, 0 failures, 0 errors, 0 skipped; Java25 BUILD SUCCESS;
PostgreSQL16 Flyway V1–V12 PASS**. The subsequent documentation-only
commit needs its own exact-HEAD CI before merge.

## Remaining production blockers

- Independently signed, vendor-approved provider evidence/attestation,
  authenticated bank/TMS read-only status endpoints and verified correlation
- Secrets management with independent V1/V2 key generation, encrypted backups,
  monitored rotation and lost-key recovery testing
- Global multi-merchant migration inventory, verified cessation of V1 writes
  across ALL processes/versions, deployment-wide cutover/rollback and
  designated security-officer approval before contemplating V1 retirement
- Least-privilege Postgres owner grants / schema DDL segregation, tamper
  monitoring, cryptographic access logging policy, retention/legal controls
- Reconciliation case resolution policy, reliable provider status comparison,
  mobile terminal trust, financial settlement/fiscal certification

This is a server-side encryption workflow only. **A verified provider
reference still is not proof of a captured charge or recorded fiscal sale.**
