# POS-BE-004: First OWNER, memberships and terminal lifecycle

## Security and operational gates
- Owner bootstrap is **off by default** (`fac.pos.provisioning.owner-bootstrap-enabled=false` or unset).
- No HTTP, CLI or scheduled entrypoint was exposed for bootstrap. `OwnerBootstrapService` is only instantiated when the explicitly enabled property is true. A trusted external operator workflow and approval attestation are still needed before production use.
- Service requires an existing `identity-login` identity with ACTIVE status. Supplied `approvalReference` is a tracking reference, **not cryptographic authorization**. No registration/email/OTP bypass is enabled.
- New merchant, first store, POS user, initial OWNER membership and audit event are committed in one database transaction. Merchant code has a DB UNIQUE constraint; concurrent duplicate bootstrap rolls back.
- Multiple owners are supported by the membership model; `OwnerMembershipService` uses a merchant row `PESSIMISTIC_WRITE` lock to serialize membership changes, and rejects demotion/deactivation of the **last active OWNER**.
- Only active OWNER roles may grant/change/deactivate memberships. A new grant requires the target POS user and underlying shared identity to both be active.
- None of these methods may be exposed as API routes without an authenticated principal adapter and a separately reviewed permission/CSRF/rate-limit design.

## Terminal transitions
```text
registerPending() -> PENDING
PENDING -> REVOKED
ACTIVE -> SUSPENDED -> REVOKED
SUSPENDED -> REVOKED
```
- Initial status is always PENDING, never ACTIVE. A registered terminal cannot run sales.
- No terminal activation endpoint OR activation method exists. The ACTIVE transition must be designed only alongside a signed hardware-enrollment flow with provider credential issuance.
- Revoke is irreversible and tenant-scoped; terminal row locks stop concurrent status changes.
- Suspend/revoke/register require a trusted authenticated identity and `MANAGE_TERMINALS` authorization (currently only OWNER/MANAGER per provisional role policy).
- Revoke currently updates POS database status only. Remote credential, certificates and keys must also be revoked before this is considered production device revocation.

## Audit
- Flyway V3 creates `pos_audit_events`. The audit write shares the transaction and rolls back with mutation failure.
- Recorded actions: OWNER_BOOTSTRAPPED, MEMBERSHIP_GRANTED, MEMBERSHIP_ROLE_CHANGED, MEMBERSHIP_DEACTIVATED, TERMINAL_REGISTERED, TERMINAL_SUSPENDED, TERMINAL_REVOKED.
- Do not log PAN, CVV, payment tokens, credentials or personally identifying approval secrets.
- Audit rows are application-immutable; DB permission hardening against UPDATE/DELETE is still required.

## Validation
- Unit tests: active/pending owner identity, duplicate merchant, approval ref, last owner, non-owner denial, bad target identity, terminal status/revocation and cross-store access.
- Integration test: PostgreSQL 16 + Flyway V1/V2/V3, first owner+store, last owner guard, pending terminal cannot sell, terminal revocation, event recording.
- All new tests/flows require a successful Java25 Maven CI run before merge.
- No `identity-login` code changes, legacy repo untouched, `com.fac.pos` preserved.

## POS-OPS-002: signed proof-of-possession foundation (staged)
- Flyway V4 creates scoped, one-time two-minute device challenges.
- Internal `TerminalProofService` issues challenges after merchant/store and
  `MANAGE_TERMINALS` authorization, verifies Ed25519 signatures from
  independently trusted public keys and logs the outcome.
- Default trust resolver denies every key. No device activation, no HTTP
  endpoint, no approved vendor/hardware chain has been integrated.
- This is NOT evidence of hardware attestation or fiscal certification.
- See `docs/TERMINAL_PROOF_PROTOCOL_V1.md` and new tests.

## POS-OPS-004: remote credential cleanup durability (staged)
- Revocation atomically revokes the local trusted device key and writes a
  tenant-scoped V6 `PENDING` external credential cleanup intent.
- Provider credentials **are not yet remotely revoked** and no ACK is
  generated; no provider integration exists at this stage.
- See `docs/TERMINAL_REMOTE_REVOCATION.md`.

## POS-BE-014 internal CASHIER/AUDITOR provisioning (staged)

An approved future internal operator workflow can use `OperatorProvisioningService.provision` only with the operator service bean explicitly enabled (default/production OFF). It reuses `OwnerMembershipService.grant` to lock the merchant and verify active OWNER authority. The target must have existing ACTIVE shared identity, verified EMAIL local method and password hash, and an active POS user (or a new global POS user is created). Only CASHIER/AUDITOR, 1–16 active same-merchant stores and immutable existing-user display names are allowed. All writes and audit rows are atomic; no HTTP/CLI/registration endpoint or terminal permission is exposed. The offline `approvalReference` is a tracking field, not proof of approval. See `docs/POS_OPERATOR_PROVISIONING_V1.md`.
