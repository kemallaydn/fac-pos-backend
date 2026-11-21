# POS-BE-015: JWT-scoped read-only PMS barcode lookup

## Shipped interface
`GET /api/v1/catalog/items/lookup?merchantId=UUID&storeId=UUID&terminalId=UUID&barcode=...`

- Only a server-verified identity-login bearer is accepted. Client UUID selectors do not grant permission.
- The existing `PmsCatalogLookupService` enforces merchant/store membership, SELL permission, ACTIVE terminal, active trusted activation/device key and credential expiry **before** the PMS adapter is invoked. It resolves `storeNo` and `posNo` from database rows, never from client-supplied codes.
- The existing PMS provider adapter remains **OFF by default**. When disabled or the provider result is ambiguous, `status=UNKNOWN` and `item=null`; **NOT_FOUND** is distinct.
- FOUND contains only `barcode`, `stockCode`, `description`. Price, taxes, inventory, cart authority, payment and receipt are NOT provided.
- A caller must not add this product to a monetary checkout until an independent, trusted money-typed quote contract exists.
- This is a data-read operation, not terminal activation or an acquiring/payment call. No mobile device code or bank SDK changed.

## Tests
- Controller unit tests: trustworthy principal derivation, deny before provider, UNKNOWN is not a zero-priced product.
- Existing PMS service tests: authorization before external transport, store/terminal numbers from scoped database rows, bad barcode rejection.
- OpenAPI test: method/route/DTO match.
- Real MVC integration: exact route inventory and anonymous/forged identity 401; unexpected financial routes still denied.
- Exact commit CI must be verified separately; no Android/hardware/real PMS connectivity demonstrated.

## Next dependency
Mobile POS-MOB-005 can implement a read-only barcode lookup UI. It must not claim this endpoint works in an environment lacking certified terminal eligibility/PMS credentials and must never infer a price.
