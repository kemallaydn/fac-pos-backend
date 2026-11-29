# POS-INT-009 | Mirror verified Mobile LEG-075 11/13 source evidence to Backend matrix | START

| Field | GitHub verified |
| --- | --- |
| Agent/tool | ChatGPT via connected GitHub source API |
| Status / UTC | STARTED / 2026-11-29T14:03:49.469Z |
| Repo/branch | kemallaydn/fac-pos-backend / docs/leg-075-mobile-proof-matrix-sync |
| Backend main | 868a8783e2ad0567cc2c4219f05eead45bd09efd, backend LEG-145 PR #172 merged 511/511 JUnit SUCCESS |
| Mobile main | ad0a2178b25f05a9a67a8cd1fcc1b02dbde04c12 after Mobile LEG-075 #223 merged |
| Mobile tested exact HEAD | 42261cfba2c8e72e16cd5f6cdf564b4474a2d4ed |
| Mobile exact-head CI | POS Mobile JavaScript baseline #46270366127 SUCCESS (55 suites 377 tests, TypeScript PASS, ESLint 0 errors, HTTPS source PASS); POS Mobile source contracts #46270366200 SUCCESS |
| Open PRs at start | Backend 0; Mobile #224 docs-only LEG-145 evidence sync opened, CI pending |
| Source issue | https://github.com/kemallaydn/fac-pos-mobile/issues/115 (LEG-075, keep OPEN) |
| Mobile source PR | https://github.com/kemallaydn/fac-pos-mobile/pull/223 (MERGED) |
| Frozen legacy read-only | mobile-sales-new@6e58d67e28e2383cfb5152a43b7ae5d874d92718/src/screens/Payment/utils.js |
| Entrypoint | AGENTS.md -> AI_HANDOFF.md -> SESSION_STATE.md -> docs/agent/SESSION_PROTOCOL.md -> live both repo PR/CI/legacy source |

## Verified discrepancy

Mobile canonical 145-row `docs/legacy-parity/FEATURE_MATRIX.md` LEG-075 is now **P** following Mobile PR #223 source model and 377 test CI. Backend's mirrored matrix still has LEG-075 **N**. The frozen source gives `spentHopiPay.type=13` line 226, `checkInput case 11 -> show(35)` line 798, `addPayment(type===13)` line 873 and `handleHopiPayment type=13` line 1498; Hopi points code10 is distinct. Mobile dormant `legacyHopiPayCodeEvidence.ts` returns `CONFLICT_BLOCKED` for both 11/13, `providerApproved:false` and `paymentAllowed:false`, no financial operations.

## Docs-only safe work

- Backend duplicate matrix LEG-075 N->P **source-only Mobile evidence** with exact PR, SHA and CI. Append-only backend PROJECT_STATUS/IMPLEMENTATION_PLAN and session proof. Preserve Backend LEG-145 P.
- Do not change backend or mobile runtime, payment adapters, issuer, PSP, TMS, fiscal, currency, real device, security role, SQL/HTTP/SDK/feature flag. This P is not live provider authorization or reconciliation.
- Mobile issue #115 remains OPEN for approved bank/provider integration, signed evidence, merchant/store/terminal role, physical/staging/security. No claim 11/13 alias; no provider call.
- Backend CI gate: exact current PR HEAD FAC POS Backend Verify Java25/Maven/PostgreSQL16 Testcontainers SUCCESS and mergeable, irrespective of docs-only scope. Local tests NOT RUN through connected source API.
- Partner Mobile LEG-145 docs-only PR #224 must have its **own exact-head** Mobile JavaScript + Source Contracts checks and merge separately.

## NEXT
1. Commit START checkpoint.
2. Update Backend matrix/status/plan docs, create PR.
3. Check exact-backend-head CI and squash only SUCCESS. Keep acceptance issue open, leave durable comment if CI queued.

## DURING checkpoint | 2026-11-29T14:04:18.798Z | Backend docs-only mirror committed

- Backend duplicate `docs/legacy-parity/FEATURE_MATRIX.md` LEG-075 N→P **mobile source characterization only**, preserving Backend LEG-145 P. Linked Mobile exact tested HEAD `42261cfba2c8e72e16cd5f6cdf564b4474a2d4ed`, Mobile PR #223 merged `ad0a2178b25f05a9a67a8cd1fcc1b02dbde04c12`, Jest 377/377 and two successful mobile exact-head workflows.
- Append-only backend `PROJECT_STATUS.md` and `IMPLEMENTATION_PLAN.md` cite observed 11/13, blocked provider authorization, external security/device/PSP/TMS/fiscal E2E gates and Mobile issue #115 OPEN.
- Exactly four docs including this session note; **no backend runtime Java, HTTP, DTO, SQL, financial adapter or config changes**. Pre-PR latest commit `7bb3659719dad51b910e3b7f46869775bb124cb3`. Local Java25/Postgres tests NOT RUN through source-only connector.
- Partner Mobile docs-only LEG-145 source mirror PR #224 exact HEAD `2f5d4e75aff79a70cbdf8002ec44571e66e77277`; Mobile CI #46270682829 and #46270682808 starting. No cross-repo CI substitution.
- NEXT: create backend docs PR, then require completed SUCCESS exact-backend-HEAD full Maven+PostgreSQL16 CI, ensure no merge conflict, squash only green. If queued, leave PR comment with details; issue #115 stays OPEN.
