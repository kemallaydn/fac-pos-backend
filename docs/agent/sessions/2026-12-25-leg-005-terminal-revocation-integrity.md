# 2026-12-25 | LEG-005 #95 / POS-OPS-004 | Local terminal revocation and outbox integrity

- Existing terminal registration, suspension and revocation remain internal. Verify exact authorized scoped actor and terminal lock, exact new PENDING terminal receipt, exact unrevoked scoped trusted key and PENDING cleanup receipt. Atomic local terminal/key mutation + outbox/audit; no remote ACK or provider activation, no endpoint/schema/permission changes.
- Synthetic actual PostgreSQL simultaneous revoke: one winner, one already-revoked denial, exactly one durable PENDING cleanup and local revoke audit. Existing tests cover local key revoke and trust gating. No device/provider or real credentials. External release remains open.
