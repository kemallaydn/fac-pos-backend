# Legacy endpoints and response checks (POS-INT-001, part 1)

**Primary evidence:** `kemallaydn/mobile-sales-new`, main @ `6e58d67e28e2383cfb5152a43b7ae5d874d92718`. Each line number refers to that commit's JavaScript source. These are **observed client calls**, not complete official provider contracts. Remove all live hosts, tokens and PINs from fixtures.

| Module | Source file/line | Observed request and response | Classification |
|---|---|---|---|
| Login | `src/network/Login.js:128-137` | `loginAPI.post('', details)` where base URL includes `getUser`; checks `responseHeader.status.successful` | OBSERVED |
| PMS product lookup | `src/network/NetworkProxy.js:54-78` | `POST getItem` with `requestHeader(storeNo,posNo,providerId)` and `barcode`; alternate native DB library path | OBSERVED |
| PMS search | `src/network/ProductsApi.js:24-30` | `POST getItemsByProductDescription`; `productDescription`, `parameters` | OBSERVED |
| Stores | `src/network/ConfigService.js:63-70` | `POST getStoresMobile`; success `responseHeader.errorCode='SUCCESSFUL'` | OBSERVED |
| Campaign basket offers | `src/network/OffersApi.js:210-225` | `POST GetTransactionOffers` with `transactionInfo.rowInfo`; changes fields and has native SDK fallback | OBSERVED |
| Payment offers | `src/network/OffersApi.js:403-414` | `POST GetPaymentOffers` | OBSERVED, FULL SCHEMA OPEN |
| TMS transaction | `src/network/TransactionService.js:20-42` | `POST beginTransaction` with `paymentStatus`, `requestHeader`, `transaction(header,discount,payment,...)`; some header fields are placeholder strings | OBSERVED / PLACEHOLDER |
| TMS log | `src/network/Logging.js:2100-2114` | Legacy code normalizes `TMS-0000` to `TMS_0000`; also synthesizes `TMS_0001` in fallback | OBSERVED |
| End of day | `src/network/TransactionService.js:118-133` | `POST getDailyClosureReport`; **example inside comment**, not a verified live response | OBSERVED CALL / MOCK RESPONSE |
| Payment start | `src/network/PosPayApi.js:37-67` | `POST startPayment` with `posHeader`; checks `responseHeader.responseStatus.successful` | OBSERVED |
| Payment status | `src/network/PosPayApi.js:91-130` | `POST getPaymentStatus`; `processStatus='SUCCESSFUL'` succeeds, `FAILED` or retries exhausted returns; recursive polling (100 retries, 3s sleep) | OBSERVED |
| Payment cancellation | `src/network/PosPayApi.js:134-180` | `POST cancelPayment`; `transactionId`, `storeCode`, `refundMethod`, `posHeader`; `amount: items.amount / 100` | OBSERVED; MONEY UNIT REQUIRES VERIFICATION |
| Payment end | `src/network/PosPayApi.js:269-297` | `POST endPayment` with `posHeader`; returns response body without application success check | OBSERVED / RESPONSE STATUS OPEN |

## Status interpretation
`com.fac.pos.integration.legacy.LegacyStatusInterpreter` can extract *observed* envelope outcomes:
- `LOGIN`: boolean `responseHeader.status.successful`
- `PMS`: `responseHeader.errorCode='SUCCESSFUL'` -> SUCCESS; any other code -> UNKNOWN until exact provider codes are verified. The legacy client's generic non-success branch does not prove a transaction was rejected.
- `TMS`: `responseHeader.status.code='TMS_0000'` or `TMS-0000` is observed successful. `TMS_0001` can be synthesized in `Logging.js:2100-2114` when a provider returns a literal `null` code; classify it as UNKNOWN, not definitive rejection.
- `PAYMENT_START`: boolean `responseHeader.responseStatus.successful`
- `PAYMENT_STATUS`: `processStatus` SUCCESSFUL/FAILED, or explicit PENDING

**Financial safety:** `REJECTED` means an observed provider *response indicates rejection*, not proof that no money moved. `UNKNOWN` does not mean declined or safe to charge again. Both need provider-specific reconciliation before any new charge after uncertain response. Never persist raw card credentials or automatically retry a charge.

## Important open points
1. Require real, sanitized positive/negative response samples under contract with providers; none checked in this task.
2. Define authoritative minor/major money units per operation. The legacy cancellation path divides `items.amount` by 100, but that is not sufficient evidence to impose one unit on every API.
3. Confirm timezone, date encoding, quantity and tax precision.
4. Confirm provider entitlement, refund/void state machine, ambiguous outcomes, idempotency keys and request IDs.
5. All endpoint paths above are suffixes under configured provider base URLs. A suffix is not a complete stable REST path.
