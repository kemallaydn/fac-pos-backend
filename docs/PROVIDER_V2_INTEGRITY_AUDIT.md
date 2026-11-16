# POS-BE-007H: Internal-only bounded V2 vault integrity audit

**Status: DRAFT / OFF / DEFAULT SECURITY AUDITOR DENY / NO KEY RETIREMENT.**
Stacked on POS-BE-007G PR #26 (then PRs #25–#19).

## Problem

A V2 ciphertext row's existence, a globally closed V1 write fence and a
configured V2 key **do not prove that the stored ciphertext can be opened**
with the actual deployed key. Lost/incorrect key material, damaged ciphertext,
changed issuer/HMAC metadata or a mismatched authenticated context may
break decryption. This PR adds a bounded server-side read-only test of that
specific recovery property.

## Security boundary

- `FAC_POS_PROVIDER_V2_INTEGRITY_AUDIT_ENABLED=false` by default.
- `ProviderReferenceAuditAuthority.requireSecurityAuditor` is a separate
  fleet-wide security officer trust port. The default bean **rejects all**
  calls. A merchant `OWNER`/manager is NOT automatically a security officer.
- The caller identity must be independently authenticated by server security;
  no header/caller-provided identity or user-facing endpoint is included.
- Authorization runs BEFORE any global table read or ciphertext decryption.
  The service refuses to scan if the V2 AES key is unavailable.
- No acquiring/TMS calls, no payment, no merchant-facing route, no
  reconciliation case update, no provider reference in logs or DTOs.
- No persistent evidence of an auditor's authorization or per-page scan is
  written. Security-officer authorization and separate immutable access
  auditing must be integrated before an operational control plane is enabled.

## How it works

`ProviderReferenceV2IntegrityAuditService.inspectPage(identity, cursor, size)`:
1. Verify feature gate, nonblank verified caller, page size 1–100,
   independent security-officer authorization and V2 key.
2. Within one repeatable-read transaction, fetch at most `size+1` rows
   from `pos_sale_provider_reference_vault_versions`, ordered by binding UUID
   and optionally `binding_id > cursor`. No OFFSET or unbounded scans.
3. Batch-fetch parent verified V10 bindings by the requested binding IDs.
   Check exact merchant/store/terminal/sale/provider kind/issuer/HMAC scope.
4. Open each AES-256-GCM V2 envelope with the authenticated V10 binding as
   AAD. Incorrect key, tag corruption, swapped binding or invalid plaintext
   causes a generic failure. The decrypted reference is NOT returned.
5. Return count, last examined binding UUID cursor, `hasMore` and
   `v1KeyRetirementAuthorized=false` (hardcoded).

Only ciphertext and binding metadata are read from PostgreSQL. Results
contain **no provider identifier, ciphertext bytes, PAN, customer data,
provider signature or vendor token**. Errors are generic and do not
repeat sensitive cryptographic details.

## Important limits

- Each page is internally consistent; separate pages are **NOT** one
  global snapshot. Concurrent inserts after a page may not be included.
- A completed traversal does not prove global fleet coverage, independent
  attestation of vendor-signed references, HMAC rederivation from the
  original signed provider evidence, backup recoverability, KMS lifecycle,
  or that other deployment environments also have the right key.
- It provides a *test of AES-GCM decryptability and binding consistency*,
  not proof of a bank charge, fiscal registration, TMS success or a
  sufficient legal/security record for cryptographic key destruction.
- Do not tie a successful scan to automatically closing the V1 write
  fence or revoking/deleting keys. Those remain separately guarded.
- No real security-officer issuer is installed. The default authority
  remains fail-closed even with the feature flag set to true.

## Verification

- Unit tests for disabled feature, independent authorization, page bounds,
  missing key, exact scope, malformed/incorrect row, corrupted tag, generic
  non-leaking error and no plaintext in results.
- PostgreSQL16 Testcontainers proof for two merchants over two keyset
  pages, real AES-GCM decryption with the intended key, denial when a
  different valid-length V2 key is supplied.
- All Java25 / Flyway V1–V13 tests must remain green. Do not label the
  latest code verified until its exact-head CI passes.

## Future operational requirements

1. Independently established, audited global security officer authority.
2. Immutable audit of successful/failed officer authorization and scan
   provenance, with no raw reference in observability.
3. Fleet-wide migration checkpoint / snapshot and database-level role grants,
   nonowner app role, KMS encryption-key recovery rehearsal and backup proof.
4. Authenticated vendor evidence contract and independently verified
   read-only acquiring/TMS status adapters before financial reconciliation.
5. Vendor, fiscal, charge/refund, device trust and mobile payment sync
   remain disabled until separate approvals and integration tests.

**This feature must not retire the V1 key or start real payments.**
