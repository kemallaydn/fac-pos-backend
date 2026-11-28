# POS-PRICE-002 | Explicit-scale canonical decimal to minor units

Issue [#155](https://github.com/kemallaydn/fac-pos-backend/issues/155). Partial engineering foundation for LEG-033 and LEG-035 only.

## Evidence and non-assumptions

The frozen old [`mobile-sales-new@6e58d67e NetworkProxy.js`](https://github.com/kemallaydn/mobile-sales-new/blob/6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/network/NetworkProxy.js) contains local fake `stockPrice[].unitPrice` numeric fields; the old `Payment/utils.js` also multiplies a parsed typed amount by 100. Neither proves the units, scale, eligibility, quote authority, tax regime, price-list selection or freshness of a real PMS response. **Never interpret these sample JS numbers as certified provider prices.**

## Proposed pure conversion contract

`ExactMinorUnitAmount.parse(String majorText, CurrencyUnit currency)` accepts **only externally confirmed canonical major-unit decimal TEXT**, never `double`, implicit float-to-string or a raw `getItem` response. The currency `code` and `minorDigits` must be supplied by a separate approved authoritative contract.

- `TRY` with 2 fractional digits: `12.34` → `1234` integer minor units.
- `JPY` with 0 digits: `12` → `12`.
- `KWD` with 3 digits: `12.345` → `12345`.
- Exact fixed fractional scale; canonical ASCII digits; no signs, exponent, separators, whitespace, grouping, leading zeroes or rounding. Zero is syntactically valid, **not** evidence of a free product.
- Nonnegative `long` output or fail-closed exception. Oversized numeric strings are rejected before parsing, and overflows throw `ArithmeticException`.
- The method is isolated in `pricing/model`, without a Spring bean, HTTP mapping, database operation, quote issuer, provider adapter or external side effects.

JUnit tests characterize exact boundaries, no rounding, overflow, currency digit widths and malformed values. Exact-head Java 25 + PostgreSQL/Testcontainers CI required.

## Out of scope / release gates

No authentic PMS price fixtures, merchant/store price authority, VAT policy, multi-currency settlement, stock hold/units, campaign discounts, trusted quote signatures, hardware/PSP/fiscal certification or payment authorization. LEG-033, LEG-034, LEG-035 and LEG-036 remain OPEN.
