# LEG-145 | Legacy tender type / amount goldens (source-only fixture milestone)

**Issue:** [LEG-145 #147](https://github.com/kemallaydn/fac-pos-backend/issues/147). **State P: test-source and characterization partial.** These are **not provider-certified golden transactions**, no bank/PSP/TMS/fiscal fixture has been approved. Issue stays OPEN.

## Read-only legacy characterization (OBSERVED)

Pinned `kemallaydn/mobile-sales-new@6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/screens/Payment/utils.js`:
- `paymentTypes` near lines 179–230 maps UI codes: **0 card**, **1 cash**, **2 other**, **3 points**, **5 Tompay**, **7 Promni**, **8 Veresiye**, **9 Kredi**, **10 Hopi**, **13 HopiPay**. Only cash and other set `createMoneyBack=true`; this is a **legacy UI** intent, NOT evidence any provider was enabled, or a permission to issue change.
- `getSpentPayments` near lines 244–280 accumulates `parseFloat(item.amount)` across legacy reducers, *skipping type 4*, which represents a change record rather than a new payment. No approved integer canonical price/quantity/currency contract can be inferred from these floats.
- `checkStatus` near line 444 compares `round(totalSpentAmount,2) >= round(total,2)`, may calculate change and `handleCard(4)`, then tries points and receipt/TMS actions. Numeric rounding and a locally completed screen are not verified PSP/fiscal evidence.
- `checkInput` near line 590 computes `parseFloat(key,10) * 100`, blocks certain non-cash overamounts, can implicitly substitute a missing/NaN or 0 input with the remainder, and chooses handlers with a separate configured mapping. `type !== 8 || type !== 9` in a product restriction branch is always true for an integer type, and `HopiPay` appears as code 13 in the map but case 11 in dispatch: these are **observed ambiguities**, not behaviors to replicate blindly.
- Full provider method availability, currency scale, partial approvals, change rules, credit, vouchers, installed NativeModules, authorized supplier codes and post-commit idempotency remain **UNKNOWN** without sanitized provider fixtures and approved business policy. Do not parse real card/customer payloads or copy legacy secrets.

## New POS safe fixture interpretation (PROPOSED, dormant)

- `src/test/resources/legacy/leg-145-payment-types.csv` records **10 observed UI codes** with their legacy `spent*` bucket, `createMoneyBack` flag and an explicit `proposed_source_fixture_only` column. This last column is **test characterization only**; it is not routed into any production API, payment dispatch or provider SDK.
- Only `0: CARD` and `1: CASH` have equivalents in the existing **dormant, pure** `SplitTender.Method`. The legacy OTHER, points, vouchers, credit, loyalty and other providers are explicitly `UNSUPPORTED`, not automatically treated as `CASH` or `CARD`. Legacy type 4 change is deliberately **absent** because it is not collected tender.
- `src/test/java/com/fac/pos/sales/model/LegacyTenderGoldenFixtureTest.java` checks sanitized source code inventory, only two allowed pure model methods, and exact **integer minor-unit** amounts: 0.01, 0.10+0.20=0.30, 30.00+70.00=100.00, Long.MAX_VALUE boundary; underpayment remains pending; attempts above balance, zero/negative, wrong currency and wrong minorDigits are rejected; ambiguous/UNKNOWN outcome blocks all new tenders, including cash. Verified zero decline never auto-issues another charge.
- Existing `SplitTender` is not an approved money policy and **does not** convert legacy strings, calculate cash change, accept arbitrary method codes, call a provider, or declare a receipt. No migration, runtime code, HTTP route or feature flag changes are necessary. No tests claim real native-device or provider financial correctness.

## Verification and remaining gates

The existing `SplitTenderTest` model regressions remain unchanged. Required merge evidence: exact current PR HEAD `FAC POS Backend Verify` Java25 Maven and PostgreSQL16 Testcontainers completed SUCCESS, and PR mergeable. Local Maven/Android/terminal tests NOT RUN through connected GitHub source API.

Still OPEN: sanitized and *approved* bank/PSP/TMS/fiscal transaction fixtures, service mapping for each 0/1/2/3/5/7/8/9/10/13 and conflicting 11, change and rounding policies, terminal cash drawer, actual currency/country scale, tax/discount/item restrictions, authorized original actor/merchant/store/terminal, payment idempotency/UNKNOWN status reconciliation, hardware acceptance and staging end-to-end. A test-only source fixture cannot authorize production or close LEG-145.
