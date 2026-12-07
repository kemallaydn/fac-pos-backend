# FAC POS backend session | POS-ARCH-003 B1.24: unverified stock observation delta

State: STARTED. Date: 2026-12-07 UTC.
Agent: ChatGPT GitHub connected editor, no local checkout.
Backend repository: kemallaydn/fac-pos-backend. Branch: feat/pos-arch-003-b124-stock-observation-delta-20261207. Main SHA at start: 1ce04384c525fa4f6425ffaf6a1b408b4d72f764.
Mobile main verified: a65ebeb078000b38587ad0ad112a8221820c5c66.
Issues backend #178, mobile #327 (both open), external legal/issuer #207 still OPEN. Backend/mobile open PRs at START: 0. Backend main push Verify #47893848427 SUCCESS; mobile main JS #47898031045 and Source Contracts #47898030948 SUCCESS.
Resumed from previous B1.23 backend PR #247 and mobile M1.24 #357 merged and main post-merge CI successful.

## Scope and guardrails
Build a strictly privileged, independently default-OFF, read-only comparison of TWO existing append-only PROPOSED_UNVERIFIED stock count observations for the SAME authenticated merchant/store/product/unitProposal identity. Show an explicitly unverified signed delta in count ATOMS, no unit conversion or approval. Require OWNER/MANAGER MANAGE_CATALOG before scoped repository reads, reject malformed/same IDs and missing/foreign/incompatible/retired statuses without disclosure. No changes to V47 count rows, stock balance, availability, reservations, price, quote, sale, payment, fiscal or legacy PMS/ERP. Response Cache-Control no-store and deny-by-default 401/403/404. No schema or production flag change.
Planned: inventory service + existing read-only controller; OpenAPI and security allowlist; JUnit/controller/real PostgreSQL16 tests; PROJECT_STATUS and delivery doc. No mobile UI planned until backend contract proven.
Local Java25/Maven/PostgreSQL16 NOT RUN. Full exact PR HEAD GitHub FAC POS Backend Verify SUCCESS mandatory before SHA-locked squash; physical Android/staging/scanner/operator NOT RUN.
NEXT: implement first narrow source/test commit and PR, check exact HEAD CI, fix if needed.

## CHECKPOINT | IN_PROGRESS | 2026-12-07

- Source commit `ac564e05de20773f58844f28ab9784a2914247c8`: store-privileged read-only compare service and controller, JUnit/controller + real PostgreSQL16 integration tests. This commit adds OpenAPI, exact role/security allowlist, contract reflection, PROJECT_STATUS and narrow contract document.
- Existing inventory proposal flag remains OFF, no SQL writes in compare, no database migration, no price/tax/stock/quote/payment/inventory authority. Backend issue #178, mobile #327 stay OPEN.
- Local Java/PostgreSQL NOT RUN (GitHub connector only). NEXT open PR; full exact HEAD FAC POS Backend Verify Java25/PostgreSQL16 CI SUCCESS and diff/security review required before SHA-locked squash.
