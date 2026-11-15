# POS-OPS-004: durable remote-terminal-credential revocation obligation

## Problem
Revoking a terminal in the POS database blocks local sale authorization but
**does not prove that a vendor/PSP certificate or token has been revoked**.
Doing an HTTP revoke inside a database transaction would risk inconsistent
partial outcomes and lost follow-up after a timeout or crash.

## Implemented
Flyway V6 creates `pos_terminal_credential_revocations`:
- Tenant-scoped foreign key to `pos_terminals` across merchant/store/terminal.
- A unique merchant/store/terminal key so the same terminal cannot produce
  multiple independent remote-cleanup obligations.
- Initial `status=PENDING` with no `acknowledged_at`. The schema reserves
  `ACKNOWLEDGED` for a future **verified provider acknowledgment**.
- A partial index on pending requests for future worker discovery.
- No vendor credential, PAN, private key or attestation secret is stored.

`TerminalLifecycleService.revoke`, already tenant-authorized and transactionally
locking the terminal, now commits **together**:
1. POS terminal status -> REVOKED.
2. Any matching unrevoked `TrustedTerminalDeviceKey` -> revoked_at (with audit).
3. A persistent PENDING remote revocation intent, with terminal/actor scope.
4. The existing `TERMINAL_REVOKED` audit event.

The existing `PosAuthorizationService.requireActiveTerminalForSale` denies
a revoked terminal. The trusted key resolver also rejects non-PENDING devices.
A failure creating the intent rolls back the terminal/key state mutation.

## Deliberately not implemented
- No external credential revocation API client, queue dispatcher, retry worker,
  lease, certificate status query or ACK endpoint. Provider service contracts
  and credential ownership are not yet verified.
- No authorization of sales while a remote credential is still valid.
- `ACKNOWLEDGED` may never be set from an operator checkbox or an arbitrary
  mobile response; require authenticated provider receipt and reconciliation.
- No terminal activation endpoint or automated PENDING -> ACTIVE transition.
- No endpoint is added to the public OpenAPI document.

## Next work
Acquire a legitimate staging integration contract and sanitized credential
identifiers; design a lease/fencing and idempotent remote revoke worker with
provider verification and retry/bounded backoff. Audited acknowledgment must
be committed separately after authoritative external confirmation. A provider
timeout is UNKNOWN, **not** proof of revocation.
