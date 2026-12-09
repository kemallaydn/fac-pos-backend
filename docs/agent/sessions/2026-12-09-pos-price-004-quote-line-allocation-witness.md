# POS-PRICE-004 | Proposed digest-bound quote line allocation witness

State: STARTED
Started UTC: 2026-12-09
Agent: ChatGPT / connected GitHub tools (no local checkout)
Repository: `kemallaydn/fac-pos-backend`
Branch: `feat/pos-price-004-quote-line-allocation-witness-20261209`
Observed backend main: `4f025cbad053b70dd3f4f837a9eeea402f996369`
Observed mobile main: `0eb60d228c6375871cee1cb87df41c00bd1eca17`
Open PRs at start: 0 backend / 0 mobile.
Recent exact-main CI: backend run #48304832163 SUCCESS; mobile JavaScript #48312455113 SUCCESS and source contracts #48312455114 SUCCESS.
Issue: https://github.com/kemallaydn/fac-pos-backend/issues/159
Parent: https://github.com/kemallaydn/fac-pos-backend/issues/178

## Background and scope
- Current unpriced identity draft combines one barcode+stock code into one integer quantity.
- Dormant `CanonicalSaleQuote` permits distinct quote rows for one barcode with different unitMinor, tax, evidence and zero-based line references.
- Dormant `SaleQuoteArchive.store` intentionally enforces strict positional identity equality and is NOT being relaxed without an independently approved pricing/stock/split policy.
- Existing pure `DraftQuoteQuantityConservation.requireConserved` checks aggregate count but does not bind an explicit source-draft-row -> quote-row-ordinal witness to a particular quote digest/draft version.
- New work: pure proposed candidate witness with exact quote digest and draft version, one-to-one quote ordinal references, exact source identity, and strict integer quantity allocation. Test cross-identity forgery, duplicate/missing ordinals, overflow/bounds, replay across quote/scope and original row-order preservation.

## Explicit prohibitions
- This is NOT a signed price/stock quote, approved split algorithm, provider/PMS evidence, payment, receipt, or stock reservation. No HTTP/API/DB migrations, feature flags, Spring beans, active `SaleQuoteArchive` call, external system or actual checkout activation.
- Official issuer/key, tax, unit, effective-date, inventory and fiscal approvals remain blocked by #207, LEG-033/034/035/036, #159 and #161.
- Real Android/device, provider sandbox/staging, PSP/TMS/fiscal and production runs NOT RUN.

## Verification gate
- Local checkout/Maven/Java25/PostgreSQL not available through this GitHub connector: NOT RUN.
- Require exact PR HEAD full FAC POS Backend Verify SUCCESS including PostgreSQL Testcontainers and pure JUnit tests before SHA-locked squash.
- At END/PAUSE append source commits, head/run results and next 1-3 actions; keep #159 open for business/vendor acceptance.

## CHECKPOINT | 2026-12-09 | PAUSED_CI

- Production-inert proposed `src/main/java/com/fac/pos/pricing/model/DraftQuoteLineAllocationWitness.java` committed `d126aba65536e21cfe27b4e1304c0457c282bcb0`.
- Synthetic JUnit `src/test/java/com/fac/pos/pricing/model/DraftQuoteLineAllocationWitnessTest.java` committed `865dd2f22393d05aeee91b6c4df3b914deecb6fa`, with isolated omitted-draft-row regression repair `d081e47c903644b399d451891adc0d416bae5c25`.
- Document `docs/POS_PRICE_008_DRAFT_QUOTE_LINE_WITNESS.md` committed `ee7b12de3dff0614a1559f023066abaef030bae9`; `PROJECT_STATUS.md` `e7a9b2ab5aab2bd6933b234f3907c16a157c6bdd`; `IMPLEMENTATION_PLAN.md` `f58250a17c9c8b714cdaced2f80c836bcedaaabc`.
- No local Java/Node/Maven, PostgreSQL or physical hardware tests run. Open scoped PR and require exact-head complete Backend Verify Java25/PostgreSQL16 SUCCESS before merge. No provider, issuer, stock, priced checkout or fiscal approval.
- Any future active archive/checkout integration requires independently approved one-to-many split and signed evidence; this PR leaves the strict positional archive unchanged. Keep parent #159 open.
- Next 1: open PR and inspect source diff. Next 2: verify exact PR-head CI and fix only proved failures. Next 3: squash if full gate SUCCESS; record merge on issue/PR.
