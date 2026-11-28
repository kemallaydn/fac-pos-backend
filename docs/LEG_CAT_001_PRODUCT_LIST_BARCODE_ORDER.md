# POS-CAT-001 | Legacy product list ordering and limit boundary

Subtask [#149](https://github.com/kemallaydn/fac-pos-backend/issues/149) of LEG-018 [#101](https://github.com/kemallaydn/fac-pos-backend/issues/101).

## Source evidence

`mobile-sales-new@6e58d67e`, `src/screens/Home/Small/index.js:145-173`: category entries provide `productDetail`; the old Home code flattens those arrays, adds identity/count/category presentation fields, **then** does `.splice(0, 1500)` and finally `_.uniqBy(...,'barcode')`. Exact first-occurrence order and first **1500 raw entries** matter. `getProductList` is an observed request name, not an approved provider response schema.

## Safe implementation

`LegacyProductListBarcodeOrder.firstObservedBarcodes(List<String>)` is a pure, immutable presentation-side projection. It receives *already extracted* source barcode strings, never price/amount, does no network/SQL writes and is not wired as an endpoint or Spring bean. It caps before deduplication, preserves leading zero/case and rejects malformed barcode strings under a **new proposed validation policy**. It never means that a SKU exists, is stocked, is priced or is payable.

Tests cover ordering, 1500/1501 boundary (including duplicates before cap), invalid input and immutability. This does **not** claim provider list integration or 100% legacy parity. Complete LEG-018 requires a verified PMS product-list contract, category/source scope mapping, response samples, authorization, pagination policy and hardware/UX acceptance.

**Safety:** No real sale, payment, fiscal, native SDK, terminal authorization or production release change.
