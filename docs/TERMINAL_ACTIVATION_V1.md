# POS-OPS-005: controlled terminal activation gate

**Staged development only. Default runtime always denies activation.**

## Existing prerequisites
- Verified internal Ed25519 device proof with a one-time challenge (Flyway V4).
- Independently verified, nonrevoked manufacturer/operator public key (V5).
- Atomic terminal revoke, local key invalidation and pending remote cleanup (V6).
- An independently authenticated provider credential issuance receipt is not available yet.

## V7 evidence and anti-replay
- `pos_terminal_activation_records`: tenant/store/terminal, consumed challenge,
  exact trusted public key, approving OWNER, provider issuer, SHA-256 receipt
  digest, and credential expiration. Composite foreign keys prevent a
  challenge/key belonging to a different merchant or terminal.
- Unique indexes disallow multiple terminal activation records or reusing the
  same challenge for another activation.
- `pos_terminal_enrollment_challenges.verified_key_fingerprint_sha256` binds
  the consumed proof to the **exact key that verified the Ed25519 signature**.
  Older proof records without this fingerprint are not eligible for activation.
- Proof/activation both acquire the terminal row lock before the challenge
  row lock to avoid inverted-lock deadlocks.

## Internal-only TerminalActivationService.activate
1. Fail immediately unless `FAC_POS_TERMINAL_ACTIVATION_ENABLED=true`
   (default `false`).
2. Require authenticated store-scoped OWNER with MANAGE_TERMINALS.
3. Lock same-tenant PENDING terminal; reject existing activation record.
4. Require a consumed challenge from this terminal, verified within five
   minutes and bound to a nonrevoked, unexpired Ed25519 key.
5. Verify the active trusted key fingerprint against the consumed challenge
   fingerprint and the trusted resolver's actual encoded public key.
6. `ProviderCredentialAuthority.verifyProvisioning()` MUST independently
   authenticate the issuer and signed receipt, and bind it to merchant,
   store, terminal, device key and credential lifetime.
7. Record only the provider receipt SHA-256 digest, atomically transition
   terminal PENDING -> ACTIVE and write a terminal activation audit event.

**Important:** `DisabledProviderCredentialAuthority` is the only runtime
implementation and unconditionally rejects all receipts. Setting the
activation flag alone cannot make a terminal ACTIVE in the current build.
A test mock that returns a signed receipt claim is not a real provider
verification implementation.

## Sales and catalogue authorization
`PosAuthorizationService.requireActiveTerminalForSale()` now requires:
- ACTIVE terminal inside the merchant and store, plus authenticated SELL role.
- Tenant-bound activation record for the terminal.
- Exact nonrevoked trusted key UUID referenced by activation.
- Unexpired activation credential and key attestation.
An operator/database status change to ACTIVE by itself is not sufficient.

## Deliberately still blocked
- No public REST endpoint for activation or new OpenAPI path.
- No manufacturer certificate-chain verification or production key issuer.
- No provider credential provisioning client, authenticated signed receipt
  verifier, remote revocation receipt/worker, or hardware/fiscal certification.
- No financial, refund, receipt or sale HTTP endpoint.
- No acceptance of self-signed device public keys or operator checkboxes as
  proof of external credential issuance.

## Verification
- Unit tests use test-only mock trust/provider implementations for positive
  activation and negative role, expiry, wrong key, missing proof, replay,
  and default provider denial.
- PostgreSQL16 Testcontainers V7 checks tenant FKs, uniqueness and proof
  fingerprint constraints; Spring Boot integration tests confirm that
  default configuration cannot activate a terminal.
- Full CI must pass before merging. A passing mock is not evidence that a
  real provider has been integrated or vetted.
