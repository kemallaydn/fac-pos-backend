# POS-BE-019 | Own saved draft history

New read-only `GET /api/v1/identity-drafts?merchantId=UUID&storeId=UUID&terminalId=UUID&limit=10` (limit 1–20). It returns `{"drafts":[{"draftId":"UUID","version":1,"itemCount":2,"status":"UNPRICED","updatedAt":"..."}]}` in descending updatedAt and ID order; no records returns `{"drafts":[]}`. This is a bounded list of metadata only, never full JSONB lines, payment, prices, tax or customer data.

The server derives the caller from a verified JWT and **first** calls `requireActiveTerminalForSale` for current active SELL store membership, trusted device activation and nonexpired credentials. The SQL scopes by **merchant + store + terminal + POS author** and LIMIT 20, preventing other users' data enumeration. For a selected draft, the already shipped `GET /api/v1/identity-drafts/{id}?merchantId&storeId&terminalId` independently rechecks the same authorization, owner and scope before returning any unpriced lines.

Limits outside 1–20 fail with HTTP 400 before DB access. Unauthorized identity 401, unauthorized store/terminal 403. No provider request, financial state transition, payment route or inventory reservation is introduced.

Verification: Spring route inventory/anonymous header guard, controller JWT test, service deny-before-repository test, real PostgreSQL16 history order/limit/isolation test, and strict OpenAPI. Native device tests and any PMS-authoritative priced quote remain open.
