# LEG-143 / Backend #146 | Server-generated HTTP request correlation

Session ID: 2026-12-03-leg-143-http-request-id
State: STARTED
Agent: connected GitHub source editor
Repo: kemallaydn/fac-pos-backend
Branch: feat/leg-143-server-request-correlation
Exact baseline: 2f23423450786726b7f7e58ce4cc6581eda50df6 (main)
Partner mobile main: 2db95f60b0c16c23dc8d93ef01e3fc0e9e5d7cf6
Open backend/mobile PRs at START: 0 / 0
Backend exact-main push CI at START: run 46972750620 IN_PROGRESS; last PR #219 exact-head CI SUCCESS (693 tests).
Linked issue: [#146](https://github.com/kemallaydn/fac-pos-backend/issues/146) (LEG-143).
Frozen source: mobile-sales-new@6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/Logging.js observed receiptBarcode, local POS/store numbers, TMS token and mixed consumer data. No independent official provider correlation or log retention policy exists.

Scope: server-owned opaque UUIDv4 per inbound servlet request; response X-Request-Id; bounded request attribute + MDC with mandatory cleanup; optional safe log marker. Incoming client correlation IDs are NOT trusted or reflected. No secret/card/PII/body or raw receipt barcode in logs. Unit and authenticated/denied endpoint contract tests.
No provider/TMS/fiscal transport correlation, idempotency, external routing, Kasa, sensitive state, payment activation or release approval.
Test status: NOT RUN at START. Exact-head full Java25/PostgreSQL16 GitHub CI required for squash merge. Remaining issue #146 OPEN for provider and end-to-end acceptance. Official issuer/legal #207 OPEN.

## IN_PROGRESS | source checkpoint
Added HttpRequestCorrelationFilter (new safe UUIDv4 header + per-request MDC), boot log pattern, standalone filter unit tests, existing full-context MockMvc 200/401 contract test, documentation and matrix LEG-143 state N->P. No provider request, payment/receipt IDs, external SDK or database migration touched. Local Maven NOT RUN; exact-head CI pending.
