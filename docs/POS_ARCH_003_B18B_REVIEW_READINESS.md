# POS-ARCH-003 B1.8b | Read-only BLOCKED price review diagnostic

Partial backend [#195](https://github.com/kemallaydn/fac-pos-backend/issues/195), under backend [epic #178](https://github.com/kemallaydn/fac-pos-backend/issues/178). Mobile epic #327 stays OPEN. Requires B1.8a immutable `PROPOSED` reviews [PR #194](https://github.com/kemallaydn/fac-pos-backend/pull/194), and B1.7 DRAFT source. No new Flyway: uses V37 and V38.

## Contract: exact current proposal readiness, never approval

- `GET /api/v1/internal-price-reviews/{proposalId}/readiness?merchantId=...&storeId=...` requires **verified bearer JWT**; source service checks active tenant/store and OWNER/MANAGER `MANAGE_CATALOG` **before** finding a proposal, active draft or product. Cross-scope/missing/disabled 403/404 as appropriate. `Cache-Control: no-store` on success.
- Separately **default OFF**: `fac.pos.pricing.internal-review-readiness-enabled=false` / `FAC_POS_INTERNAL_PRICE_REVIEW_READINESS_ENABLED=false`. Explicitly false in production. No new controller method other than GET and no request body, actor/role/provider override, approval token, custom `asOf` or policy override.
- Response has exactly `{proposalId, status:'BLOCKED', snapshotMatchesCurrentDraft, blockers}`. It intentionally excludes prices, minor amounts, VAT, unit conversion, currency, discounts, effective dates, tax calculations or sellable quote. Stable blocker names:
  - `DRAFT_SNAPSHOT_STALE` if current draft row version, exact integer amount, currency or scale differs from the immutable review snapshot.
  - `PROPOSED_WINDOW_NOT_CURRENT` if server UTC time is outside the *proposed* interval. A proposed interval is never an approved effective interval, even while inside it.
  - **Always present** until separately admitted policies: `CURRENCY_POLICY_UNVERIFIED`, `UNIT_DEFINITION_UNVERIFIED`, `TAX_POLICY_UNVERIFIED`, `ROUNDING_POLICY_UNVERIFIED`, `VALIDITY_POLICY_UNVERIFIED`.
- No `READY`, `APPROVED`, `ACTIVE` or publication transition exists. An `HTTP 200` means only that a privileged current user could read a BLOCKED diagnostic. A syntactically valid currency code, sample VAT basis points, rounding enum or unit text is **not** evidence of independent approval.
- There are no source-policy signatures, fiscal-legal approval registries, merchant currency approvals or verified unit conversions to consult. The server **cannot manufacture readiness** from candidate fields, credentials, client input, time, or the absence of an error.

## Verification and remaining external gates

- Unit tests enforce authorization BEFORE reads, stable immutable blocker codes, exact 64-bit snapshot comparisons, stale revision and inactive/missing draft, no writes. Direct controller tests enforce sanitized errors and no-store.
- JWT/MockMvc with PostgreSQL16 Testcontainers covers active OWNER/MANAGER, foreign tenant, cashier/auditor, forged identity header, missing JWT, inactive product, stale version, read-only method rejection and absence of financial properties. OpenAPI 3.1 exact path/schema/reflection, Spring default-OFF absent mapping and production forced-OFF checked.
- Exact PR HEAD Java25 + PostgreSQL full CI SUCCESS and expected-head merge required; local JVM tests NOT RUN via connector editing. No real Android/scanner/scale/provider/staging, tax/legal signoff or PSP/TMS/fiscal acceptance.
- Next independent work is evidence-backed policy ownership, legal VAT/tax configuration, approved currency and exact units, real price version publication, authenticated quote signing and stock reservation, plus rollout gates. None of these is implemented here. Backend #178/mobile #327 remain OPEN.
