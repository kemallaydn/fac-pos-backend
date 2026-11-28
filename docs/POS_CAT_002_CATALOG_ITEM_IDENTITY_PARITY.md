# POS-CAT-002 | PMS FOUND identity consistency with Mobile

Issue [#151](https://github.com/kemallaydn/fac-pos-backend/issues/151). Partially advances LEG-011, which stays OPEN.

## Verified boundary

Source reference is frozen `mobile-sales-new@6e58d67e` `src/network/NetworkProxy.js`. Existing FAC POS Mobile `PosApiClient.decodeCatalogIdentity` strictly accepts `FOUND` only if barcode matches `[A-Za-z0-9._-]{1,64}`, stockCode is nonblank and max 100 characters and description is nonblank and max 300 characters. Empty/malformed product identity is **not** a valid checkout item. The old PMS can use a synthetic `SUCCESSFUL` header with both barcode and stockCode null to indicate NOT_FOUND.

## Safe implementation

`LegacyPmsCatalogMapper` explicitly validates all three identity fields for `FOUND`, returning `UNKNOWN` on malformed/empty/out-of-range values; the precise old null/null sentinel remains `NOT_FOUND`. The mapper retains original text and Unicode (e.g. Turkish product names) and never returns price, inventory, tax, tender or provider authorization. No additional network call, retry or Spring bean.

Java 25 unit regressions cover original valid product, synthetic missing item, false success, all missing/empty/whitespace/wrong-type identity values, 64/65 barcode and 100/101 stockCode and 300/301 description boundaries. **This is only source/decoder consistency, not provider acceptance.**

PR is intentionally stacked onto POS-CAT-001 until #150's full source CI and merge; then retarget to `main` and require a fresh exact-head green suite before merging.

## Still blocked

Authoritative PMS catalog identity response fixtures and staging, price and stock authority, provider-specific status codes, physical scanner tests and approved financial sale path.
