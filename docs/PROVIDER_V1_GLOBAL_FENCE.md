# POS-BE-007G: Global V1 write fence and fail-fast V2-only preflight

**State: DRAFT / DEFAULT OPEN AND DISABLED / NO KEY DELETION.**
Stacked on POS-BE-007F PR #25 (and PRs #24–#19).

## Why

PR #25 can encrypt NEW verified provider IDs in V2 by setting the V2 write
version. That alone does NOT stop an old/deployed V1 writer from creating
new V1 ciphertext after an operator has checked migration coverage.

This branch adds a one-way, DB-enforced **V1 INSERT fence** and an optional
boot-time preflight. Neither is automatically turned on.

## Flyway V13: default OPEN global fence

`pos_provider_reference_write_policy` has exactly one policy row.
The migration inserts `v1_writes_allowed=true`; **V13 never closes it**.

- A new `BEFORE INSERT` trigger on V11
  `pos_sale_provider_reference_vault` holds `FOR SHARE` on the policy
  row in the writing transaction. While V1 is allowed, the insert proceeds.
  Once the policy is closed, stale/old application versions cannot insert
  V1 ciphertext. They will fail rather than silently creating a dangerous
  unrewrapped reference.
- Closing the fence takes an UPDATE lock on the same singleton policy row.
  Existing V1 inserts holding SHARE locks must commit/rollback first.
  The validation trigger rejects closing while **any V1 record across any
  merchant/store** has no V2 counterpart.
- Policy re-opening via SQL UPDATE and policy-row DELETE are blocked by
  triggers; the change is a **one-way operational cutover**. No public
  controller, automatic job or app service changes the policy.
- A sufficiently privileged database owner/superuser can bypass or disable
  triggers; this is not a substitute for separate Flyway/migration accounts
  and application roles restricted to SELECT/INSERT only.
- V10 verified bindings, V11 legacy escrow and V12 V2 escrow remain
  separately append-only from the existing V12 evidence triggers.
- V2-only new writes are permitted after the fence closes. No vendor
  verification or financial action is introduced.

### Safe policy-change expectations

A security/DB operator, **not** the POS application or a merchant, must
control this one-way cutover. Before a manual update:

1. Inventory all stores and tenants with the DB-wide count and verify the
   missing V2 total is zero. Verify V2 decryptability with the true key in
   controlled tests; SQL row existence alone cannot prove key health.
2. Confirm every deployed process is running a V2-capable version with
   `FAC_POS_PROVIDER_REFERENCE_VAULT_WRITE_VERSION=2` and a recoverable
   V2 key. Agree on a rollback strategy **before** touching the policy.
   Older processes attempting V1 after closure will fail by design.
3. Confirm encrypted backups, least-privilege DB roles, hardware/vendor
   trust contracts and security/change-ticket approval.
4. In a controlled migration session, manually update the singleton row to
   `v1_writes_allowed=false` with a real change ticket and timestamp.
   Flyway does NOT make this change.
5. Enable the startup preflight below for V2-only deployments and monitor
   refused V1 inserts. No secret is deleted or revoked automatically.

**There is no automatic policy re-open or key removal.** A failed
production cutover requires an independently reviewed emergency migration,
not casually disabling triggers or changing environment variables.

## Optional application startup preflight

Set `FAC_POS_PROVIDER_V1_SAFETY_PREFLIGHT_ENABLED=true` (default false)
only after the DB fence is closed. The Spring `ApplicationRunner` fails
application readiness if any of the following is true:

- `FAC_POS_PROVIDER_REFERENCE_VAULT_ENABLED` is not true
- `FAC_POS_PROVIDER_REFERENCE_VAULT_WRITE_VERSION` is not exactly 2
- V2 AES key cannot be used
- Database global singleton fence still allows V1 inserts
- A V1-only row exists anywhere in this database, in any merchant/store
- Global policy is missing or the DB query fails

Disabled preflight performs **zero database reads**. When enabled, it
queries a single snapshot via `ProviderReferenceVaultRepository`:
`v1WritesAllowed`, `v1OnlyReferences`, `versionTwoReferences`,
`verifiedWithoutEscrow`.

It neither changes policy nor logs provider references. It returns NO
operator/customer-facing route. It grants NO V1 key deletion permission.

## What passing preflight does NOT prove

- All replicas, workers, regions, offline backup databases, or unknown
  previous application versions have been audited.
- Key backup, HSM/KMS key-version rotation, restoration testing or DR
  rehearsal has been completed.
- A vendor-signed reference has been received or a bank/TMS transaction
  outcome has been independently verified.
- All V10 provider bindings have encrypted reference escrow: a separate
  `verifiedWithoutEscrow` count is reported but is not necessarily a V1
  decryption dependency.
- **Retirement authorization**: this branch contains no V1 key destruction,
  key revocation, policy to erase old ciphertext, KMS integration or such
  public endpoint.

## Validation

- `ProviderReferenceV1SafetyPreflightTest`: disabled gate, wrong writer,
  missing V2 key, open fence, V1-only record, repository failure and
  zero-pending successful preflight.
- `ProviderReferenceV1WriteFenceIntegrationTest`: separate PostgreSQL16
  Testcontainers instance, Flyway V1–V13, default open state, cross-store
  global snapshot, rejection of premature close, successful rewrap-then-close,
  ability to continue V2 writes, stale V1 rejection, cannot reopen/delete
  policy row.
- Prior Java25 V1/V2 crypto, tenant FK, authorization and rollback tests
  must continue to pass.

Code/initial documentation commit `3ec03ac01e87e8056ef6d601b228130edf507ad9` passed [GitHub Actions #43847530760](https://github.com/kemallaydn/fac-pos-backend/actions/runs/43847530760): **217 tests, 0 failures, 0 errors, 0 skipped; Java25 BUILD SUCCESS; PostgreSQL16 Flyway V1–V13 PASS**. Any subsequent documentation commit requires its own head CI verification.

## Explicitly still blocked

No real provider-signed attestation, bank/TMS read-only inquiry adapter,
automatic reconciliation outcome, mobile financial API, payment retry or
capture is present. Both the merchant's financial data and KMS deletion
remain untouched. All provider enrollment/financial feature switches stay
default OFF.
