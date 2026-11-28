# POS-PRICE-003 | Canonical integer minor-units to decimal text

Issue: [#157](https://github.com/kemallaydn/fac-pos-backend/issues/157). Direct follow-up of [POS-PRICE-002 / PR #156](https://github.com/kemallaydn/fac-pos-backend/pull/156). Dependency PR #156 passed Java 25/PostgreSQL CI and merged into `main` as `18771ae7`. This PR has been retargeted to `main`; its own exact-head CI must pass before merge.

## Evidence vs new proposed representation

Frozen `mobile-sales-new@6e58d67e` `src/screens/Payment/utils.js` uses JavaScript floating-number conversion and decimal scaling. Its use is **observed**, not a trusted authorization for currency scale, verified PMS prices, KDV, campaigns or fiscal rounding. New FAC POS intentionally requires integer minor-unit arithmetic and an **explicit** `QuoteAmountCalculator.CurrencyUnit`.

`CanonicalMinorUnitText.format(long, CurrencyUnit)` takes only **already verified by future trusted caller** nonnegative minor-unit integer values and converts them with an explicit `minorDigits` scale (0 through 3). `BigDecimal.valueOf(minorUnits, minorDigits).toPlainString()` ensures exact ASCII, fixed fractional length and no floating-point or implicit rounding. It preserves zero amounts syntactically; this does not validate a free product or sale.

Examples, for caller-supplied currency scales:

| Scale | Input minor | Exact text |
| --- | ---: | --- |
| TRY / 2 | 1234 | `12.34` |
| JPY / 0 | 12 | `12` |
| KWD / 3 | 1 | `0.001` |

JUnit verifies exact major/minor roundtrip with the independently proposed `ExactMinorUnitAmount.parse` (same currency scale), long maximum, zeros, no exponents or grouping and fail-closed negative/null arguments. It does **not** connect to providers or Mobile screens and never reports a trustworthy price.

## Still blocked

Authoritative merchant/store/currency selection, certified PMS `stockPrice` scale and timestamps, inventory hold/availability, VAT/discount/rounding policy, authorized pricing evidence, signature, payment terminal, fiscal approval, Android device acceptance. LEG-033/034/035/036 remain OPEN. No Spring bean, endpoint, persistence, native SDK or financial activation.
