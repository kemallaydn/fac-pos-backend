# POS-BE-020 | Delete a saved UNPRICED identity draft

## Contract and authority

- DELETE `/api/v1/identity-drafts/{id}?merchantId=UUID&storeId=UUID&terminalId=UUID&expectedVersion=N` where N >= 1 and every selector is mandatory.
- Server resolves actor solely from the verified identity-login principal, checks current active SELL store authority and still-trusted terminal using `requireActiveTerminalForSale` before any persistence mutation.
- One atomic SQL DELETE matches draft UUID, merchant, store, terminal, original POS author and exact version. A stale revision, already removed row or foreign-author draft receives uniform 409 to prevent user enumeration. Invalid input is 400; unauthenticated 401; unauthorized/revoked terminal 403.
- Success returns 204 and no body. Data is nonmonetary display metadata only: barcode, code, description and quantity. Hard-deletion cannot be undone and must never touch sale, quote, stock ledger, payment, receipt, invoice, reconciliation or TMS state.
- The mobile client must use two explicit confirmations tied to the exact selected draft ID and version. On 204 it refreshes history; on timeout or ambiguous response it must NOT claim deletion or automatically retry. Refresh history to re-establish current state. Deleting a saved draft must not clear or rewrite the current in-memory basket.

## Tests / gating

- Controller/service: server-verified actor only, wrong version, revoked trusted terminal and malformed scope fail closed before database work.
- PostgreSQL16: current version and original author/store/merchant/terminal required; deleting one record once updates latest/history inventory; stale repeat returns conflict.
- Spring Security/MockMVC: added DELETE only to the authenticated draft path; anonymous forgery returns 401, other financial routes remain denied.
- OpenAPI source contract: explicit DELETE method/path, mandatory query scope/version and 204/400/401/403/409.
- Exact-head Java25/PostgreSQL16 CI is REQUIRED before merge. Android device, provider and production financial authorization still NOT VERIFIED.

## Compatibility

- No migration or new data fields: uses existing V16 `pos_identity_drafts`. Existing GET/POST/PUT and nonmonetary semantics unchanged. The legacy source repo stays read-only.
