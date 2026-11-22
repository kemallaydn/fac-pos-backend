# POS-BE-018 | Non-monetary, persisted product identity drafts

## Recovery across application restart
GET `/api/v1/identity-drafts/recent?merchantId=UUID&storeId=UUID&terminalId=UUID` returns ONLY the current verified caller's last saved draft on that same trusted terminal, ordered by most recent update; 404 if none exists. No client-stored identifier or insecure random generator is required.

## Actual endpoints
- POST `/api/v1/identity-drafts`: idempotently create a **non-financial** draft with `draftId`, `merchantId`, `storeId`, `terminalId`, `items[]`, and no `expectedVersion`. Omitting \`draftId\` securely generates one server-side (no insecure JS random UUID); a lost response is ambiguous and cannot safely be auto-retried without an ID. Supplying a stable UUID enables identical ID+author+scope+lines replay at v1; other replay returns 409.
- GET `/api/v1/identity-drafts/{id}?merchantId=...&storeId=...&terminalId=...`: retrieve only own same-store/same-terminal draft.
- PUT `/api/v1/identity-drafts/{id}`: optimistic CAS update with `expectedVersion >= 1` and path/body ID equality. Stale, changed actor/store/terminal, or unknown draft is conflict, not overwrite.
- Response: `{draftId,merchantId,storeId,terminalId,version,status:"UNPRICED",items:[{barcode,stockCode,description,quantity}],updatedAt}`.

## Trust boundaries
1. All calls require identity-login verified bearer and currently trusted activated terminal via `requireActiveTerminalForSale`. Explicit endpoint security; stateless bearer with only admitted CSRF exemptions. Unauthorized users cannot enumerate other operators' drafts.
2. The DTO is strictly parsed and unknown properties (including nested `price`, `tax`, `total` or card details) are **rejected**. Validate 1-80 distinct barcodes, integer 1-999 quantity, bounded name/code lengths, exact barcode format.
3. PostgreSQL V16 stores only JSONB identity lines, author and merchant/store/terminal composite FK. No payment, tax, invoice, inventory reservation or financial state field exists.
4. The client supplies display identity fields; persisted drafts **are not re-verified catalogue quotes**. Never treat draft entries as product availability, approved stock, price, tax or authorized sale.
5. PostgreSQL `ON CONFLICT DO NOTHING` makes creation race-safe. Updates are atomic `WHERE version = expectedVersion AND owner = ...`; request replay cannot silently mutate.
6. The existing `SaleIdempotencyService` is separate, disabled by default, and is not invoked here.

## Verification
- Controller: unknown monetary fields rejected, verified principal mandatory, path ID cannot be changed.
- Service: trust-before-persistence, own draft only, tampering, duplicate barcode/invalid quantity, create replay, optimistic version conflict.
- Real PostgreSQL16 migration+JSONB repository integration: insert conflict, tenant isolation, owner lock, version CAS.
- Spring Security/MockMVC exact route inventory and OpenAPI schema tests. CI must be checked on exact HEAD.
- Physical device, certified payment provider, fiscal receipt and trusted PMS pricing contract remain OPEN.

## Mobile dependency
POS-MOB-008 can offer authenticated "Taslağı kaydet/geri yükle" in operations. Mobile must hold a stable per-draft UUID and version; only write identity lines. Clear/avoid applying results after account/store/terminal switch; never infer a price.
