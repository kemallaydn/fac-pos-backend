# LEG-140 | Read-only PMS source admission, cancellation and timeout boundary

**Issue:** [Backend LEG-140 #144](https://github.com/kemallaydn/fac-pos-backend/issues/144). **Status: P (partial source-only)**. This is not a complete multi-provider financial rate-limit or retry/abort policy.

## Frozen legacy source (OBSERVED)

`kemallaydn/mobile-sales-new@6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/ServiceBusApi.js`:

- An Axios singleton sends POST to a dynamic `apikey` path, assembling `requestHeader` from current register's store/POS, and checks `response.data.responseHeader.isSuccessful`.
- The source displays network modal and updates a global online boolean on some failures/success. The file does not configure an explicit request deadline, per-source admission cap, cancellation or retry classification. It includes raw request/response logging with an embedded Basic authorization value and an unencrypted HTTP fallback. **NEVER reuse the old endpoint, token, raw logging or implied financial success.**
- Axios method naming here is OBSERVED legacy behavior, **not** a verified/approved PSP/TMS/ServiceBus API or a safe policy that can be applied to money movement. Other provider call sites require their own reviewed contracts.

## Current backend slice (PROPOSED, internal only)

Existing FAC POS `LegacyHttpPmsCatalogPort.lookup` is a **read-only product-identity** lookup via the previously gated, HTTPS-only, fixed `getItem` PMS endpoint. It is enabled only with explicit `fac.pos.pms.enabled=true` and real vetted configuration, remains disabled by default, and has no price, VAT, payment, inventory or receipt authority.

`PmsReadOnlyRequestGate` is **one in-memory instance per configured PMS adapter**, with immutable guardrails and a monotonic 1-second window:

| Bound | Source policy |
| --- | --- |
| Max simultaneous calls | 4 in flight |
| Starts per monotonic second | 32 |
| Saturation, pre-interrupted caller | Do not make an outbound call; return `CatalogLookupResult.UNKNOWN` |
| Wait/sleep/retry | None. Immediate refusal; no queue, no automatic replay |
| Completed/IOException/InterruptedException | Always release concurrent permit using try-with-resources |
| Rate tokens | Charged on admitted starts, not on concurrency denial; completing a call does not refund its rate token |
| Clock | `System.nanoTime`; deterministic injected monotonic ticker only for tests |

Other existing safety controls remain intact:
- `JdkPmsJsonTransport` fixed 2s connect timeout, 5s HTTP request timeout, no redirects, 256KiB max parsed JSON; downstream non-200/malformed/timeouts are UNKNOWN, never product NOT_FOUND or proof of payment.
- `LegacyHttpPmsCatalogPort` continues to catch InterruptedException and re-interrupt the caller; no second transport call on errors.
- `PmsCatalogLookupService` still checks server-owned identity, active merchant/store/terminal and requested barcode before any provider call, and verifies result barcode identity.
- No new endpoint, shared library, database migration, Spring auth rule, DTO, secret, payment/refund/cancellation event, terminal activation, OAuth token, provider SDK or pricing gate.

This in-JVM cap is NOT cluster-wide, tenant-fair, or a DDoS ingress/WAF policy. The admission gate itself does not forcibly cancel an in-flight HTTP call. The complete-body deadline follow-up below adds a bounded transport cancellation request; real provider staging remains unverified. A source-side `UNKNOWN` is not a 404 or a payment decline, and there is no financial POST retry. Global ServiceBus money operations remain **unimplemented/disabled**.

## Deterministic test evidence and incomplete acceptance

- `PmsReadOnlyRequestGateTest`: exact 1s boundary, positive config, concurrent limit, rate starts, no credit on completion, no token for rejected concurrency, idempotent release, existing interrupt preservation and clock behavior.
- `LegacyHttpPmsCatalogPortTest` additions: rate budget returns UNKNOWN without sending another POST, a failed/timeout transport releases its concurrent permit without auto-replay, blocked in-flight source denies another lookup and recovers after release, interrupted thread makes **zero outbound calls**.
- Existing PMS parser, configuration, scope/security, complete backend Java25 Maven and PostgreSQL16 Testcontainers suites must still pass on exact PR-head GitHub Actions.
- **NOT RUN from connected source API before CI:** local Java test command, real provider staging call, concurrency load benchmark on multiple JVMs, TLS/captive-portal/network outage, streaming body abort test, approved WAF/ingress rate controls, physical device, independent security review, PSP/TMS/fiscal or production deployment. Gate is not approval to enable the disabled PMS connector.
- Keep [LEG-140 #144](https://github.com/kemallaydn/fac-pos-backend/issues/144) OPEN until distinct source contracts, distributed/ingress budgets, cancellation/slow-body coverage, staging and security approval are recorded; matrix P only.

## LEG-140 | Complete-body deadline (2026-12-10)

The read-only `getItem` transport now uses Java 25's bounded body subscriber with a 256 KiB limit, and waits on the complete async HTTP response with the existing five-second budget. Timeout or caller interruption requests best-effort cancellation of the exchange; downstream stream/socket release timing is not guaranteed by the JDK. No partial response is parsed; non-200 remains UNKNOWN (its body is also bounded). The two-second connect timeout, HTTPS origin validation, no redirects, no application retry, rate gate and default-OFF policy are unchanged. Synthetic loopback tests cover complete JSON and non-200, oversized chunked body and stalled partial body; no real provider credentials or calls. Local Java tests NOT RUN, exact-head CI pending. Staging, cluster-wide limits and independent security acceptance remain OPEN (#144).
