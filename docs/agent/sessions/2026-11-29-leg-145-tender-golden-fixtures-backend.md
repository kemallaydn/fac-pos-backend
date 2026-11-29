# LEG-145 | Test-only legacy tender/amount edge-case fixture set | START

| Field | Verified at START |
| --- | --- |
| Agent / tool | ChatGPT via connected GitHub source API |
| Status | STARTED |
| UTC | 2026-11-29T13:32:01.638Z |
| Repo / branch | kemallaydn/fac-pos-backend / test/leg-145-tender-golden-fixtures |
| Backend main branch point | 7fae1c536e3608c17cad010be017b632b5120d41 |
| Mobile main | 30117c5dba8a84a007316ab3702854ef537961be (PR #219 merged, 336/336) |
| Open PRs | Backend #171 (head 7cae2331f9b54a1617f1022c24f24b85c28e83c4), mobile 0 |
| Backend #171 CI | FAC POS Backend Verify #46266193201 IN_PROGRESS at Maven/PostgreSQL Testcontainers, not eligible for merge |
| Source | Frozen read-only mobile-sales-new@6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/screens/Payment/utils.js |
| Issue | https://github.com/kemallaydn/fac-pos-backend/issues/147 (LEG-145; remains OPEN) |
| Read contract | AGENTS.md -> AI_HANDOFF.md -> SESSION_STATE.md -> docs/agent/SESSION_PROTOCOL.md -> main SplitTender code/tests -> pinned source |

## Observed legacy payment fact pattern

- `paymentTypes` at approx lines 179–230: card 0/no change; cash 1/change; other 2/change; points 3, Tompay 5, Promni 7, Veresiye 8, Kredi 9, Hopi 10, HopiPay 13 (no change). These legacy UI codes are NOT approved PSP/TMS/acquirer payment method identifiers.
- `getSpentPayments` sums `parseFloat(item.amount)` and deliberately ignores `item.type===4` change record, without establishing exact minor-unit arithmetic.
- `checkStatus` rounds numeric totals, permits >=, computes excess change as another type 4; `checkInput` converts entered string with `parseFloat(key)*100`, non-cash excessive amount blocked, while cash/other can have change behavior. Zero/NaN entered amount falls back to remaining total. Source also uses configurable numeric method mapping and contains `type!==8 || type!==9` branch plus type 11 vs 13 mismatch; these are uncertain/unsafe to reproduce.
- Current new internal `SplitTender` model is dormant, exact integer minor units; CASH/CARD ONLY, no cash change, no external provider/retry/HTTP; incomplete/UNKNOWN blocks further attempts. Its existing tests cover simple cash+card, unknown, zero-decline, 20-attempt bound.

## Safe bounded scope

- Add inspectable sanitized test-only legacy payment-type fixtures with explicit source codes, change flag, and *proposed-only* CASH/CARD vs UNSUPPORTED status. Explicitly record type-4 change is not a new collected payment and type 11/13 naming mismatch unresolved.
- Add deterministic JUnit fixture cases for 1-minor precision, fractional float-risk (0.10+0.20), exact split, overpayment rejection even for legacy cash/other, negative/zero or >remaining, scale/currency mismatch, UNKNOWN/HOLD, reuse, Long.MAX_VALUE and explicit no silent fallback on missing amount.
- No runtime money parsing, payment method mapping, financial POST, provider SDK, checkout feature flag, store policy, migration, endpoint, authentication or repository change. Never label the known legacy *codes* as cleared real payment methods or treat successful test fixture as payment evidence.
- Update backend LEG-145 matrix N->P **only test/characterization partial**, PROJECT_STATUS, IMPLEMENTATION_PLAN, docs reference; issue OPEN for verified provider contracts and physical/sandbox approval.
- Require exact current PR HEAD `FAC POS Backend Verify` Java25/Maven/PostgreSQL16 Testcontainers completed SUCCESS and mergeable before squash; backend #171 has independent CI and must not be bypassed. Local Maven/Java/DB tests NOT RUN through connected source API.

## NEXT
1. Commit this START record before fixtures/tests.
2. Add code-only test/resources, docs and matrix; open PR refs #147.
3. Verify actual exact-head CI success/conflicts and merge if green; otherwise repair on same branch. Keep external provider/security/fiscal issues OPEN.

## DURING checkpoint | 2026-11-29T13:33:16.443Z | Source committed, pending PR CI

- Test-only CSV: `src/test/resources/legacy/leg-145-payment-types.csv` with ten sanitized pinned-source UI types, legacy change markers and a *test-only* proposed method marker (0 CARD, 1 CASH, all other 8 UNSUPPORTED; change type4 is NOT a tender). Never an actual provider contract or routing table.
- JUnit `src/test/java/com/fac/pos/sales/model/LegacyTenderGoldenFixtureTest.java` reads the CSV from classpath and verifies source code set, no OTHER/credit/loyalty method promotion, correct integer minor-unit 1, 0.10+0.20, 30+70, Long.MAX_VALUE boundary, underpay, overpay, zero, negative, wrong scale/currency, UNKNOWN after card and explicit no-repeat. Existing SplitTender Java production code untouched.
- `docs/LEG_145_TENDER_GOLDEN_FIXTURES.md` separates observed frozen legacy `paymentTypes`, float/remainder/paraustu/source bugs from the proposed dormant model. Append-only backend PROJECT_STATUS and IMPLEMENTATION_PLAN, matrix LEG-145 N→P solely source/test partial. Latest pre-PR commit `364146b051ac68d84d8c6cf94ca18912867727ad`.
- Local Maven/Postgres/Java tests NOT RUN. Runner CI needs exact current HEAD FAC POS Backend Verify completed SUCCESS. Backend #171 remains separate, with run #46266193201 not yet completed at last checkpoint.
- No production code, provider SDK, financial data, tokens, mobile API or native code changed. Physical PSP/TMS/fiscal, real card/terminal, sanitized signed provider fixture and staging/security NOT RUN; #147 remains OPEN.
- NEXT open Refs #147 PR; verify HEAD, CI and mergeability; repair if failed and rerun on new SHA. Only squash if last-head CI SUCCESS.


## Merge resolution checkpoint | 2026-11-29T13:37:28.791Z | IN_PROGRESS

- Concurrent LEG-141 PR #171 merged into backend main `2fdae10f77fd6eab67859255a729ce3dda98cdb6` after exact-head Java25/PostgreSQL16 CI 506/506 PASS. PR #172 had been cut from older main and developed conflicting appended docs; **do not overwrite #171's notes or scope protection**.
- Resolution based on latest main Git tree: appended LEG-145 sections to new main IMPLEMENTATION_PLAN and PROJECT_STATUS, changed only LEG-145 canonical matrix N→P while keeping LEG-141 P, carried over exact test CSV/JUnit+LEG-145 source note and this session file. No src/main code altered.
- A regular two-parent fast-forward branch merge commit (old PR #172 HEAD + merged current main) will follow; **new exact-head CI is required**, earlier #46268097261 does not authorize subsequent merge. Keep issue #147 OPEN and financial providers default-off.
