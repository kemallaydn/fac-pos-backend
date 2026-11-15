# POS-OPS-002: terminal device proof-of-possession protocol v1

**Scope: cryptographic preparation only. It is NOT manufacturer attestation, POS activation, or fiscal approval.**

## Persistent foundation
- Flyway V4 adds a composite tenant/store/terminal UNIQUE key and
  `pos_terminal_enrollment_challenges`.
- A challenge stores the SHA-256 digest of a 32-byte, CSPRNG-generated
  base64url nonce; raw nonce and device private keys are never stored.
- Each challenge is bound to merchant, store, terminal, operator user and
  an expiry of 120 seconds. Database foreign keys enforce tenant scope.
- `PESSIMISTIC_WRITE` row lock + `consumed_at` make redemption one-time
  across concurrent workers on PostgreSQL.

## Internal protocol
1. A previously authenticated POS actor with `MANAGE_TERMINALS`
   permission may request `TerminalProofService.issue(...)`
   for a **PENDING** terminal in their store.
2. The operator conveys `IssuedChallenge(id, nonceBase64Url, expiresAt)`
   to the device using a **future secure, approved channel**. There is
   currently **no HTTP endpoint or transfer mechanism**.
3. The device is expected to sign the following UTF-8 bytes using an Ed25519
   private key registered with an **independently trusted issuer**:

   ```text
   FAC_POS_DEVICE_PROOF_V1\n
   {merchant UUID}\n
   {store UUID}\n
   {terminal UUID}\n
   {challenge UUID}\n
   {base64url nonce}\n
   {expiresAt.toEpochMilli()}
   ```

   Each line is separated by a single ASCII LF. There is **no trailing LF**
   after the epoch-millisecond expiration.
4. `TerminalProofService.verify(...)` checks a fresh, unconsumed
   challenge under row lock, nonce digest, terminal still **PENDING**,
   signature and a public key resolved from `TrustedTerminalKeyResolver`.
5. Successful verification consumes the challenge and writes a
   `DEVICE_PROOF_VERIFIED` audit event in the same transaction.
   **Terminal stays PENDING. No ACTIVE transition is exposed.**

## Trust model
- `DisabledTrustedTerminalKeyResolver` is the only runtime
  implementation and returns an empty result for **every** terminal.
  Thus no production device can pass step 4 even if it creates its
  own Ed25519 key pair.
- Device-submitted public keys are NEVER accepted as trust roots.
- Hardware attestation needs a manufacturer/platform-backed certificate
  or separately approved operator enrollment, key custody/rotation,
  and server-side certificate chain/revocation verification.
- Signed proof alone demonstrates key possession, not manufacturer
  provenance, tamper-resistance or Turkish fiscal certification.
- The future trust implementation requires separate review, staging
  keys, secure delivery and explicit tests before activation.
- Audit entries are evidence only; external device/provider credential
  revocation and lifecycle policy remain OPEN.

## Security invariants
- No anonymous issue/verify or other route added; OpenAPI remains unchanged.
- Wrong merchant/store, wrong nonce, invalid signature, absent trusted key,
  expired/replayed challenge and REVOKED terminals are denied.
- A challenge is limited to two minutes; a signature cannot be reused
  for a different terminal, tenant, nonce, expiry or challenge ID.
- No payment, receipt, TMS, stock or cashier transaction is started.
- All unknown/untrusted outcomes fail closed; no fallback activation.
- PostgreSQL + Flyway integration tests and Ed25519 unit tests are
  mandatory before merge.

## Future tasks (not implemented)
- Trusted, externally anchored device public key provisioning and
  attestation verification.
- Authenticated device enrollment channel, identity binding and
  rate limiting. Identity Login alone does not prove a device.
- Challenge issuance quotas, expired challenge cleanup, key
  rotation and global revocation with provider acknowledgment.
- Audited activation (PENDING -> ACTIVE) after policy approval,
  terminal transaction authorization and fiscal compliance.

## POS-OPS-003 key trust registry
- Flyway V5 adds a tenant-bound, independently verified Ed25519 public-key
  registry, evidence digests, expiry and revocation.
- Production `DeviceAttestationAuthority` is default-deny; the registry
  resolver is gated and no terminal activation is exposed.
- See `docs/DEVICE_KEY_TRUST_V1.md` for operational safeguards.
