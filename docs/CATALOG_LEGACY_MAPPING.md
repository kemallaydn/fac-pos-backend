# POS-BE-005: Legacy PMS product lookup mapping

## Exact source
Read-only legacy repository `kemallaydn/mobile-sales-new`, commit `6e58d67e28e2383cfb5152a43b7ae5d874d92718`.

- `src/network/NetworkProxy.js:54-78` calls `POST getItem` with barcode and requestHeader.
- `src/network/NetworkProxy.js:102-145` bridges native DBModule results into `{data: ...}`; if no barcode is returned, it generates a synthetic fallback.
- `src/network/NetworkProxy.js:450-520`: `getPLUNotFoundResponse()` sets `responseHeader.errorCode='SUCCESSFUL'`, `result=true`, yet both `item.stock.stockBarcode.barcode` and `item.stock.stockCard.code` are explicitly null.

## Correct semantics
- `SUCCESSFUL` is at most an observed legacy application-envelope status, **not proof of item existence**.
- The mapper returns `NOT_FOUND` **only for the explicit synthetic two-null signature**.
- It returns `FOUND` only for valid nonblank `stockBarcode.barcode` and `stockCard.code`, preserving the description when present.
- Absent fields, malformed types, unknown provider codes and ambiguous responses yield `UNKNOWN`, not NOT_FOUND or a zero-price item.
- This is a **local pure mapper**, not a live PMS client, real catalog database or customer-facing API. No endpoint is published in this task.

## Explicitly not inferred
- Legacy `stockPrice[].unitPrice` appears in client and fake responses, but currency, amount scale, VAT, contract ownership and pricing authority are **not verified**. No price field is surfaced in the normalized snapshot.
- No stock quantity is inferred as an inventory ledger.
- Product description and code are source fields, not proof that the item can be sold.
- No barcode parser, vendor credentials, payment, or product sale is enabled.

## Verification
Five isolated unit tests cover product found, synthetic not-found despite SUCCESSFUL, missing/invalid structures, unknown provider codes and result invariants. Run Java 25 `mvn -B -ntp clean verify` in the self-hosted CI. Update PROJECT_STATUS.md after results.
