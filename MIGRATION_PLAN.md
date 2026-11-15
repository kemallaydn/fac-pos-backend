# Strangler migration plan

1. Freeze reference commit of mobile-sales-new; never rewrite source history to hide risk. Track secret remediation separately with appropriate incident process.
2. Inventory UI flows, API call sites, dynamic base URL config, fixtures, status and amount units.
3. Build normalized contracts, adapt legacy provider responses at the boundaries.
4. Run new backend with read-only lookup endpoints and fixture parity tests.
5. Introduce idempotent transaction states and sync before any production sale cutover.
6. Move operations in order: catalog -> stores/auth -> sales shadow mode (redacted, no duplicate charges) -> payment state/reconciliation -> refunds -> reports -> e-archive.
7. Require safe feature flag fallback, receipts/terminal parity and sign-off for every device/provider.
8. Cutover only after performance, security, fiscal/legal and hardware matrix tests.

Rollback must never replay a payment without checking provider status. Restoring a service is not the same as reconciling money.
