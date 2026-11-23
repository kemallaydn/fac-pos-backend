# POS-BE-021: Read-only operator roster for an active merchant OWNER

## Endpoint and workflow

`GET /api/v1/merchants/{merchantId}/operators?limit=20&afterUserId=UUID`

- Requires identity-login server-verified bearer principal. Controller accepts merchant selector only, never actor/user/role via input. The service rechecks the active shared identity, POS user, merchant and active **OWNER** membership for that exact merchant before any roster enumeration.
- Only one non-financial GET route is admitted in Spring Security. POST/PUT/PATCH/DELETE on the operator route remain denied; there is no operator invitation, identity creation, user password change, role assignment or terminal enrollment.
- Read-only response: `merchantId`, `operators` and nullable `nextAfterUserId`. Each entry contains `userId` (POS internal UUID), `displayName`, `role`, `posUserActive`, `allActiveStores`, and `assignedStoreIds` for explicitly assigned roles only.
- OWNER/MANAGER have `allActiveStores=true` and no explicit assignment list. CASHIER/AUDITOR have `allActiveStores=false` and only active assignments linked to still-active stores of this merchant. Empty assignments never mean implicit access.
- No email, identity-login ID, password hashes, secret, terminal key, payment authorization, full identity profile or pricing/stock data.
- `Cache-Control: no-store` prevents intermediate caching of staff metadata. Transport must use existing bearer + TLS controls. Never log response contents in analytics.

## Pagination and scope

- Default page size 20, maximum 50. Exact `limit` validation rejects 0, decimals, negative and >50 with HTTP 400. `afterUserId` is an exclusive UUID cursor for stable user UUID ordering, or omit it for the first page.
- The page fetches assignments for selected POS users only, then queries **only referenced ACTIVE store IDs** scoped to the same merchant; it never enumerates every store of a large merchant merely to show a roster page.
- Repository queries limit their same-merchant, active membership rows to `limit+1`. `nextAfterUserId` is the final returned UUID only when more rows exist; no future pages are guessed. Fetch only selected POS users and their own merchant's active assignments.
- A manager, cashier, auditor, nonexistent, suspended or other-merchant caller is forbidden (403) before returning membership data. A client-supplied `X-Identity-Id` does not influence authorization. A missing/invalid JWT receives 401.
- 404 is not used to reveal merchant existence; membership/role mismatch gives the same access-denied result. No network call to PMS/TMS/PSP or device SDK.

## Verification and release gates

- Pure Java25 Mockito tests cover a verified owner, nonowner, unverified identity, bounded list/cursor, store assignment tenant filter and secret-free controller response headers.
- Real Spring Security + PostgreSQL16 Testcontainers integration tests cover signed JWT, active shared identity, same merchant owner listing, 403 cashier/other-merchant access, 400 oversized limit, denied POST, exclusive cursor and route inventory/OpenAPI schema agreement.
- Exact-head CI is mandatory. Legacy mobile-sales-new remains read-only. Real terminal vendor evidence/production auth, pricing, stock, payment, fiscal hardware and production security review remain NOT VERIFIED. No finance flag change.

This endpoint is intentionally safe read-only administrative inventory, not authorization to perform cashier operations or create users.
