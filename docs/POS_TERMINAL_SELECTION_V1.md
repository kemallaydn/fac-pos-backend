# POS-BE-016 | Scoped terminal selection for a cashier

- GET /api/v1/terminals/eligible?merchantId=<UUID>&storeId=<UUID>
- Verified identity-login JWT is required. Server derives principal; passed UUIDs are selectors, never authority.
- A real, active POS user with SELL permission and active authorized store must pass `requireStorePermission` **before** any terminal list query. AUDITOR role never sees the list.
- Repository queries at most 100 ACTIVE terminals from this tenant/store, ordered by code; each candidate must *also* pass `requireActiveTerminalForSale` with still-matching trusted device key, trusted activation and unexpired credentials.
- Ineligible/expired/revoked candidates are excluded; an unauthorized store produces 403, not an empty list.
- Response shape exactly `{ "terminals": [{ "id": "<UUID>", "code": "POS-1" }] }`. No private device keys, attestation evidence, passwords, provider receipt, payment authority or activation endpoint.
- No auto-selection, device binding or proof of physical possession. Terminal authorization is **rechecked independently at catalog lookup**. Real device issuer/receipt and production certification still open.
- Source, controller, OpenAPI contract and real Spring MVC route inventory tests included. CI/actual device tests require separate verification.

Next: mobile use read-only list to replace manual terminal UUID field. A verified price quote remains required before monetary checkout.