# LEG-141 | Same-UUID reservation: original-actor replay fence

**Tracking:** [LEG-141 backend issue #145](https://github.com/kemallaydn/fac-pos-backend/issues/145). Status **P = partial source-only internal safety**, not financial transaction admission. The issue must stay OPEN.

## Frozen legacy evidence (OBSERVED, do not copy)

Pinned read-only `kemallaydn/mobile-sales-new@6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/TransactionService.js`, `beginTransaction`:
- Creates a `paymentStatus: 1` request with current date, `requestHeader` and `transaction.header/transactionDiscount/transactionSale/transactionPayment`, then POSTs to the dynamic `beginTransaction` endpoint.
- The function itself does not generate, validate, reserve or compare a stable client-transaction UUID and has no visible duplicate/conflict, timeout reconciliation or idempotent replay classification. A successfully resolved HTTP promise is not independently verified acquiring/TMS/fiscal success.
- The historical file also allows changing server base URL and logs daily-closure request/response/token setup. **Never copy** old insecure HTTP endpoint, credentials, dynamic URL, paymentStatus assumption, raw financial logs or provider success shortcuts.

## Existing new POS foundations (VERIFIED SOURCE)

- Flyway V8 `pos_sale_idempotency_keys` has a unique `(merchant_id, client_transaction_id)`, immutable first merchant/store/terminal/digest/`created_by_user_id` and composite terminal FK. A UUID is tenant-wide (not a separate new transaction per terminal).
- `SaleIdempotencyKeyRepository.insertIfAbsent` does one `INSERT ... ON CONFLICT DO NOTHING` under PostgreSQL, so a concurrent duplicate cannot overwrite the winner.
- `SaleIdempotencyService.reserve` is internal only, **default OFF** through `fac.pos.sales.reservation-enabled=false`, and requires current `requireActiveTerminalForSale` before database access. It accepts a server-canonical lowercase SHA-256 digest but **does not compute the canonical financial document or authorize payment**.
- Original behavior already rejects duplicate UUID across different store/terminal/digest and returns stable original reservation ID with `duplicate=true` for exact matching store/terminal/digest. No public financial POST, TMS, PSP or fiscal path is exposed by this service.

## LEG-141 delta (PROPOSED original-actor binding)

The first valid `created_by_user_id` is also an **ownership boundary**. On every `reserve` response, compare the stored original actor to the current **server-authorized POS actor UUID**, plus the full stored merchant, client transaction UUID, store, terminal, SHA-256 digest, nonnull reservation ID and `RESERVED` state.

- **Same authorized actor + exact same tenant/store/terminal/UUID/canonical digest:** return same reservation ID and `duplicate=true` on replay; no new external action.
- **Same tenant/store/terminal/UUID/digest but different authorized cashier:** a generic `SaleIdempotencyConflictException`. Do not disclose owner UUID or document contents. A valid store permission is not authority to adopt another actor's idempotency identity.
- **Cross-merchant UUID:** remains a distinct tenant-scoped key when independently authorized, unchanged. **Cross-store/terminal/digest:** still conflict. **Unauthenticated/revoked/expired terminal, disabled reservation:** still deny before persistence.
- **Null/mismatched stored actor, wrong merchant/transaction UUID, non-RESERVED state or missing row ID:** fail closed as generic conflict even if repository lookup predicate was scoped. This is defense-in-depth against inconsistent persistence/mapper state, not a substitute for DB constraints.
- The first authorized actor must be available for audit/handover through **future separately approved read-only reconciliation**. This PR intentionally does not transfer ownership, loosen tenant boundaries, reopen expired keys, clear the original key, or automatically repeat an uncertain card/tax/receipt operation.

## Tests and acceptance

| Source test | Expected evidence |
| --- | --- |
| `SaleIdempotencyServiceTest` original actor replay | Original server reservation ID, `duplicate=true`, still RESERVED |
| Same UUID/digest/terminal used by a different authorized actor | Generic conflict without original actor/digest in error; never `save` over winner |
| Mismatched persisted merchant/transaction/actor/state/ID | Every response fails closed |
| Already-unauthorized or feature-disabled caller | Provider-free, no repository writes |
| `SaleIdempotencyRepositoryIntegrationTest` against real Postgres | `ON CONFLICT` from a different cashier returns 0; original actor and digest unchanged |
| Existing `SaleIdempotencySchemaTest` and full Java CI | Merchant-wide uniqueness, two-connection race, composite FK and Flyway regression |

**Merge gate:** exact PR HEAD `FAC POS Backend Verify` Java 25/Maven/PostgreSQL16 Testcontainers completed SUCCESS plus mergeable. Local Java/Postgres not executed through source-only GitHub connector.

**Still OPEN/NOT RUN:** future verified request DTO and stable client ID persistence on real device, canonical money/tax/stock quote, real provider idempotency and signed result, crash/restart workflow, cross-cashier reviewed handover, complete PSP/TMS/fiscal duplicate charge protection, physical Android/staging and independent security acceptance. No real money, provider call or production feature flag enabled. LEG-141 **P is not completion**.
