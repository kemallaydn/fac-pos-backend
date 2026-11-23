# FAC POS | Current engineering checkpoint and remaining work

**Observed at 2026-11-22; nonproduction evidence only.** Verify GitHub HEAD, PRs and exact-head CI before acting on this snapshot. Older `PROJECT_STATUS.md`, `IMPLEMENTATION_PLAN.md` and README sections are historical, even when they still say a merged PR is pending.

## Verified backend checkpoint

- `fac-pos-backend/main`: `6c1ab9452ba8c11f1df6174ca912f533e5ef7f5d`; [post-merge Java 25 / PostgreSQL 16 CI #45016454838](https://github.com/kemallaydn/fac-pos-backend/actions/runs/45016454838) **SUCCESS**.
- [PR #40](https://github.com/kemallaydn/fac-pos-backend/pull/40) merged internal OWNER-verified operator/store provisioning, but it has **no approved public operator workflow** and is OFF by default and in production.
- [PR #41](https://github.com/kemallaydn/fac-pos-backend/pull/41), [#42](https://github.com/kemallaydn/fac-pos-backend/pull/42), [#43](https://github.com/kemallaydn/fac-pos-backend/pull/43) merged scoped **identity-only** barcode lookup, eligible terminal list and barcode-affinity validation. The PMS connector remains default OFF; FOUND is not a certified stock/price offer.
- [PR #44](https://github.com/kemallaydn/fac-pos-backend/pull/44) merged own UNPRICED persisted drafts (POST, GET/recent, GET/id, versioned PUT), tenant/author/terminal-scoped and strictly no money fields.
- [PR #45](https://github.com/kemallaydn/fac-pos-backend/pull/45) merged bounded metadata-only history GET /api/v1/identity-drafts; no exposure of draft lines in history, no payments or stock reservation.
- Separate mobile companion `fac-pos-mobile` contains the UI, Node/Jest/TypeScript coverage and device-specific requirements. **Do not claim mobile PRs have merged from the backend checkpoint alone.**

## Remaining work, ordered by dependencies

1. **Authoritative commercial contract (OPEN):** establish signed-off PMS/provider evidence for product identity, authoritative unit price, currency/minor units, KDV/tax, stock, quantity/weight and quote expiration. Keep ambiguous or disabled integrations UNKNOWN. Do not synthesize prices from the unpriced draft.
2. **Verified device and staging access (OPEN):** independent manufacturer issuer/attestation evidence, secure operator provisioning entrypoint, terminal activation/credential lifecycle, authenticated device-to-backend E2E. Production password login and unreviewed operator provisioning remain OFF.
3. **Immutable sale/quote design (OPEN):** agree and test server-issued canonical quote, stock authority, multi-tender amount math, sale lifecycle and immutable idempotency. Preexisting sale idempotency and reconciliation tables/ports are a **foundation**, not an enabled checkout API.
4. **Durable offline recovery (OPEN):** Android SQLite sale/payment journal, process-death/restart/migration/keystore-loss evidence, server idempotent TMS receipt/status and audit-backed reconciliation. UNKNOWN acquiring must never be silently marked failed or automatically charged again.
5. **Provider/fiscal operations (OPEN):** vendor-specific payment/refund/cancel status and certified OEM SDKs, TMS acceptance vs paid state, fiscal receipt/e-archive, end-of-day/settlement/reporting and real-device verification.
6. **Production release gates (OPEN):** independent auth/payment security review, TLS/secret/certificate handling, trusted ingress and source-rate limits, restricted database runtime role/migrations, rollback and real terminal acceptance evidence.

## Invariants for the next contributor

- The source of truth is **current live GitHub main plus exact-head tests**, not historical PENDING lines. Preserve existing financial feature defaults OFF and backend `com.fac.pos` package.
- Never mutate `kemallaydn/mobile-sales-new`: it is a read-only reference. Never copy old APK signing material, embedded credentials, raw financial logging or proprietary libraries.
- No client price/total, draft state, selected terminal or bearer alone authorizes funds movement. Network timeout remains UNKNOWN and reconciliation-required until verified externally.
- Each feature PR updates `PROJECT_STATUS.md`, includes authorization and negative-path tests and verifies exact-head CI. Physical device, vendor SDK and live PSP/TMS steps are **NOT VERIFIED** by Java/Node source CI.
