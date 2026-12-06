# FAC POS Backend session — internal stock count UNVERIFIED read API

- UTC date: 2026-12-06
- State: STARTED
- Agent: ChatGPT via connected GitHub, no local checkout/uncommitted working tree available
- Repo: `kemallaydn/fac-pos-backend`, branch `feat/pos-arch-003-stock-count-proposal-read-20261206`, exact backend main `8dbc0fe5881cf4c3bb09774ea30dcc6ff1bfbcd1`
- Mobile main: `65cf608b5edd3f05fe9b30c4e48c863a069ab9ab`
- Active independent mobile PR: #349 on head `d2abc428dfd60a93c4a9c8d5315a9c303d5f9e8c`, CI underway
- Linked issue: backend #178 (INTERNAL catalog/stock); mobile #327
- Existing code: `InternalStockCountProposalService` has transactional read/list methods, store+merchant MANAGE_CATALOG before repository, status only PROPOSED_UNVERIFIED. Historical V47 storage and proposal logic default OFF. There is **no actual stock balance/availability/reservation**, nor an HTTP controller yet.
- Scope: two bounded authenticated GET endpoints for historical store-scoped unapproved count observations; no-store, strict role/store permission, page validation, no mutations.
- Excludes live stock, inventory ledger, stock reservation, units approval, price, tax, sale, payment, fiscal/device, ERP and activation.
- Tests local Java/PostgreSQL NOT RUN; GitHub PR HEAD exact Verify SUCCESS required for squash. Real Android/provider/staging acceptance NOT RUN.
- Next: add read-only controller, security/OpenAPI contract, regression unit tests, create PR and inspect CI.
