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
