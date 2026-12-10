# POS-BE-005: Optional read-only PMS catalog connection

## Observed legacy source (not authorization to use real provider)
`kemallaydn/mobile-sales-new/src/network/NetworkProxy.js`:
- `getItem(barcode)` builds `requestHeader` from selected store/POS and configured providerId, includes an empty cashierCode and `securityInfo.userId/password` set to the literal sentinel string `"null"`.
- The legacy client posts to the relative path `getItem` on a dynamically configurable PMS base URL.
- Legacy source also contains a Basic credential and unencrypted HTTP URL. **Neither is copied, enabled, or reused** in FAC POS.
- `getPLUNotFoundResponse()` synthesizes `SUCCESSFUL` with null barcode/code. The existing mapper enforces the special `NOT_FOUND` signature.

## FAC POS implementation
```text
PmsCatalogLookupService
   | tenant + active POS user/store/terminal check
   v
PmsCatalogPort
   | disabled -> UNKNOWN, no network
   | enabled -> LegacyHttpPmsCatalogPort -> JdkPmsJsonTransport
   v
HTTPS POST /getItem -> LegacyPmsCatalogMapper
   -> FOUND / NOT_FOUND / UNKNOWN
```

No HTTP endpoint for catalog lookup is exposed. This service is for future
**internal** workflows only. The disabled default always returns UNKNOWN,
never a fake product or zero-price item.

## Configuration (secure deployment only)
```text
FAC_POS_PMS_ENABLED=false
FAC_POS_PMS_BASE_URL=
FAC_POS_PMS_AUTHORIZATION=
FAC_POS_PMS_PROVIDER_ID=1
```
No real values belong in source control. Set the URL to the vetted provider
**HTTPS** origin plus PMS API path ending in `/`; the adapter appends
`getItem`. `FAC_POS_PMS_AUTHORIZATION` is a secret header value
(`Bearer ...` or `Basic ...`) supplied by the secret manager. The
legacy hardcoded secret must be treated as compromised, not a valid solution.

Enabling PMS with missing auth or a non-HTTPS URL fails application startup.
The fixed provider URL is never derived from barcode or caller-controlled
metadata. HTTP client disallows redirects, connects within 2 seconds, limits
the request to 5 seconds, and accepts at most 256 KiB successful JSON.

## Tenant and financial boundaries
- The call requires server-authenticated identity and a checked ACTIVE
  terminal scoped to the same active merchant/store. Store and terminal
  numbers are read from tenant-scoped repository queries.
- Terminal activation remains disabled until hardware attestation and
  credential issuance have been implemented; this deliberately blocks
  new production lookups through this service.
- There is no automatic retry, pricing authority, VAT/currency conversion,
  order creation, payment trigger, persisted stock update or synchronous
  sale on the returned data.
- HTTP non-200, malformed/oversized JSON, timeout, or UNKNOWN provider code
  cannot be treated as a missing product or success.

## Required provider admission before enabling
Verify host ownership/SSL, secret provisioning and rotation, PMS authorization,
service-specific `getItem` request contract with real sanitized fixtures,
network access policy, status/retry semantics, barcode mapping and terminal
credentials. Run an approved staging connectivity test; never use live
credentials or production endpoints in CI.

## Tests
- Pure client tests: HTTPS only, bad config rejected, correct source-derived
  header, leading-zero barcode, synthetic not-found, UNKNOWN and one-request
  timeout safety.
- Service tests: deny unapproved terminal before transport, derive provider
  identifiers from trusted store/terminal, reject cross-merchant scope and
  malformed barcode.
- JSON tests: bounded size, malformed JSON, root object requirement.
- All Java25/DB tests must pass on self-hosted CI before merge.


## LEG-140 | Per-source admission of read-only getItem (2026-11-29, source slice)

`PmsReadOnlyRequestGate` now bounds each enabled **local PMS adapter instance** to **4 simultaneous** read-only identity requests and **32 starts in a monotonic 1-second window**. No wait queue, new network or automatic retry. A saturated source or already-interrupted caller is reported only as `UNKNOWN`, with zero extra PMS calls; an IOException/InterruptedException releases the concurrent slot, while rate tokens remain spent. The existing 2s connect, 5s HTTP request, HTTPS-only, no redirect and 256KiB parsed JSON rules remain. This is not cluster-wide/tenant-fair rate enforcement and the admission gate itself does not forcibly cancel stalled response streaming. See [LEG-140 risk, code tests and provider/security gates](LEG_140_PMS_SOURCE_ADMISSION.md); issue [#144](https://github.com/kemallaydn/fac-pos-backend/issues/144) remains open. PMS is still default OFF and no actual financial/ServiceBus/PSP API has been activated.

## LEG-140 | Complete-body deadline (2026-12-10)

The read-only `getItem` transport now uses Java 25's bounded body subscriber with a 256 KiB limit, and waits on the complete async HTTP response with the existing five-second budget. Timeout or caller interruption requests best-effort cancellation of the exchange; downstream stream/socket release timing is not guaranteed by the JDK. No partial response is parsed; non-200 remains UNKNOWN (its body is also bounded). The two-second connect timeout, HTTPS origin validation, no redirects, no application retry, rate gate and default-OFF policy are unchanged. Synthetic loopback tests cover complete JSON and non-200, oversized chunked body and stalled partial body; no real provider credentials or calls. Local Java tests NOT RUN, exact-head CI pending. Staging, cluster-wide limits and independent security acceptance remain OPEN (#144).
