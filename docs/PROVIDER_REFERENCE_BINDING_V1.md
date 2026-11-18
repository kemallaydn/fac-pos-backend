# POS-BE-007C: Provider reference proof binding (internal-only, V10)

**Status:** DRAFT / DEFAULT OFF / NO PAYMENT / NO PROVIDER REQUEST.
Stacked on POS-BE-007B PR #21, POS-BE-007 PR #20 and POS-BE-006 PR #19.

## Purpose

A device-created sale UUID is NOT the provider's independently issued
transaction identifier. To reconcile an uncertain card charge or TMS commit,
future provider adapters need a verified provider-origin correlation. This PR
introduces an **immutable metadata-only anchor** after independent validation
of a provider-issued, tenant-bound proof. It does not create any real proof.

## V10 schema

`pos_sale_provider_reference_bindings` holds one immutable row per
`(merchant_id, sale_key_id, provider_kind)`. `provider_kind` is
`ACQUIRER` or `TMS`, and these are deliberately separate records.

- Composite FK to the original `pos_sale_idempotency_keys` reservation
  enforces merchant, store and terminal scope.
- `(merchant_id, provider_kind, provider_issuer, reference_hmac_sha256)`
  UNIQUE prevents using a provider reference twice in one merchant.
- `reference_hmac_sha256` is keyed HMAC-SHA256 of *length-framed*
  merchant UUID, verified issuer and provider reference. Never use plain
  SHA-256 for potentially sequential transaction identifiers.
- `evidence_sha256` is the digest of independently validated evidence
  supplied by a **trusted verifier**; the raw evidence and raw reference
  are not stored. The record contains issuer, verified/created timestamps,
  operator ID and the non-sensitive opaque binding ID.
- No explicit DELETE / TTL / replacement policy. A future independently
  reviewed retention policy is needed.

**Important:** HMAC-only storage cannot query a provider by itself. A
future provider status adapter requires secure reference re-resolution
(e.g. provider-protected tokenization/vault or independently verified lookup
correlation). Do not reconstruct an identifier from the digest. This PR
intentionally adds no plaintext provider-reference column or decryption API.

## Trust boundary

`ProviderReferenceAttestation.verify(expected, kind, opaqueEvidence)`
is a port for bounded, **local, independently trusted cryptographic
verification**, not a network lookup. Provider signature/trust anchors,
authenticated source, issuer, tenant, terminal, client transaction,
sale reservation and evidence digest MUST be checked by the future
implementation. A mobile app, unsigned receipt, shared secret copied into
client code or operator's statement is never authority.

`DisabledProviderReferenceAttestationConfiguration` supplies a default
implementation that always returns `Optional.empty()`. There is no real
manufacturer/provider-signed reference fixture or verifier.

`SaleProviderReferenceBindingService.register`:
- Disabled by default via `FAC_POS_PROVIDER_REFERENCE_BINDING_ENABLED=false`.
- Requires a separate server-side base64-encoded, at least 32-byte HMAC
  key in `FAC_POS_PROVIDER_REFERENCE_HMAC_KEY`.
- Checks active merchant/store/terminal, operator, verified key and original
  sale UUID via `requireActiveTerminalForSale`, then calls the independent
  verifier (no external I/O under this DB transaction).
- Requires exact `VerifiedReference.scope` match, exact ACQUIRER vs TMS
  kind, strict issuer format, an evidence hash, no future-dated proof and
  bounded reference length.
- Inserts with PostgreSQL `ON CONFLICT DO NOTHING`, re-reads the original
  immutable record, rejects changed evidence or reference via generic
  conflict. The successful first insert writes
  `PROVIDER_REFERENCE_ATTESTED` audit in the SAME transaction.
- Never converts proof of a provider identifier to a payment status.
  Never confirms, cancels, repeats, refunds or settles a payment. Never
  closes an OPEN reconciliation case.

The HMAC key MUST be stored in the server's secrets manager and rotated via
an approved versioning/rebinding strategy. Automatic rotation with existing
bindings would invalidate future fingerprints. Operational key management
is outside this PR.

## Tests

- `SaleProviderReferenceBindingServiceTest`: first binding, HMAC non-reversibility
  relative to plain hash, matching duplicate, different reference conflict,
  disabled/absent HMAC key, missing sale, unsigned/failing verification,
  different terminal, wrong provider, malformed/future-dated proof and
  inactive terminal.
- `SaleProviderReferenceBindingIntegrationTest`: real PostgreSQL16 and
  Flyway V1-V10, JPA mapping, separate kinds, same-sale duplicate,
  cross-merchant FK, same provider reference reused for another sale
  rejected and atomic audit rollback.
- Code commit `d9edebd0ff890d3e3897f966716c1073ac1b4ef9`
  verified on [Actions #43834857118](https://github.com/kemallaydn/fac-pos-backend/actions/runs/43834857118):
  **152 tests, 0 failures, 0 errors, 0 skipped; Java25 BUILD SUCCESS;
  PostgreSQL16 Flyway V1–V10 PASS.** The evidence/documentation commit
  generated after this run needs its own successful CI before final merge.

## Future prerequisites

1. Approved vendor API and authenticated provider signer/trust roots.
2. Secure mapping of verified provider result to merchant, store, terminal,
   client transaction UUID, server reservation and vendor transaction ID.
3. Key rotation, reference recovery / tokenized vault, verification evidence
   retention, role-based operator approvals and emergency restoration.
4. Real READ-ONLY status probes using independently resolved references.
   `CAPTURED` alone is not `TMS RECORDED`; `DECLINED` alone does not
   guarantee nothing else was captured.
5. Safety review of fiscal/e-archive requirements before any financial
   case-resolution or outbox worker transitions.

**Do not merge this as a complete production reconciliation feature.**
No live provider I/O, outbox worker, charge, retry, refund, settlement or
user-facing HTTP endpoint is added. The shared `identity-login` library
and historical `mobile-sales-new` repo remain untouched.
