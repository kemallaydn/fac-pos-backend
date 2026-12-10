# LEG-143 | Server-owned safe HTTP request correlation (partial)

Issue: [Backend #146](https://github.com/kemallaydn/fac-pos-backend/issues/146). Frozen read-only legacy source: `mobile-sales-new@6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/Logging.js`. The legacy `sendTransactionLog` maps receipt barcode, POS/store number, mutable Redux transaction header and optional TMS token and invokes external/native output. Source observations do **not** establish trusted, externally verifiable payment/receipt correlation or audited log retention. We do not copy its raw Redux/customer/receipt data or provider credentials.

## Narrow delivered behavior
- Every inbound servlet request receives a new **server-generated random UUIDv4**, response header `X-Request-Id`, a request-local attribute `com.fac.pos.requestId` and SLF4J MDC key `pos_request_id`.
- The filter is ordered before Spring Security so public 200 and denied 401/403 can be investigated without changing HTTP status. **Caller supplied `X-Request-Id` is ignored**, not trusted, forwarded, cached, persisted or reflected.
- MDC is set only around the synchronous filter chain, and restored/cleared in `finally`, including exceptions; a reused worker thread cannot inherit another request's correlation ID. Application log-level pattern includes only this generated opaque identifier. Request URI, query, headers, body, identities, receipt barcodes, provider payloads, PAN, email and tokens are not logged by this filter.
- No new API route, financial state, DB migration, payment dispatch, TMS transport, external evidence or device configuration. Same existing token/role checks remain in place.

## Verification
- Unit tests cover opaque IDs, spoofed inbound token, distinct subsequent requests, denied responses, MDC cleanup and exception restoration.
- Existing identity-login Spring MVC + PostgreSQL16 integration context gains 200/401 response-header verification with distinct, generated UUIDv4 identifiers.
- Must pass Java25 / full PostgreSQL16 CI on exact current PR head before merge. Local Maven NOT RUN; receipt/device and provider tests NOT RUN.

## Still blocked
This is **HTTP request diagnostics**, not merchant/store/terminal/transaction-linked provider correlation. To close LEG-143, independently approved provider/TMS/fiscal correlation IDs, signed receipt and transaction provenance, sanitized mappings, retention/access review, error and retry/UNKNOWN reconciliation and real staging/device evidence are needed. Never reuse server request IDs as idempotency keys, receipts or merchant-authorized transaction references. Issue #146 stays OPEN and source authority #207 remains OPEN.

## Synchronous response ownership hardening (2026-12-11)

The filter wraps the downstream response: ordinary servlet reset restores the same server-generated ID, and string/integer/date header setters/adders cannot replace, remove or duplicate this header (case-insensitive). Other response behavior is delegated unchanged. Two focused mock servlet regressions cover reset/body/status/other headers and spoofed/duplicate/removed header attempts with MDC cleanup. This does not establish guarantees for container error pages, async redispatch or reverse proxies outside the synchronous filter chain. Local tests NOT RUN; require exact-head full CI before merge.
