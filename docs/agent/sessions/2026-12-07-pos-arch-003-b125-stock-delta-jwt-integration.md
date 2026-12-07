# FAC POS B1.25 | HTTP/JWT/PostgreSQL proof for unverified count comparison

State: STARTED 2026-12-07 UTC. ChatGPT connected GitHub editor (no local worktree).
Repo kemallaydn/fac-pos-backend. Branch test/pos-arch-003-b125-jwt-http-count-delta-20261207. Backend main 5604cd921a77aa824fe1932b3c08c604509a42ce. Mobile main a65ebeb078000b38587ad0ad112a8221820c5c66. Open backend PR 0; mobile PR #358 HEAD 95a70016c1b51b521bd9f5a417459ede778c57db OPEN, CI unavailable on current head, earlier head JS QUEUED. Backend B1.24 PR #248 exact Java25/PostgreSQL16 CI SUCCESS merged. Issues backend #178/mobile #327 OPEN; external authority #207 OPEN.

Goal: test the already merged default-OFF GET /api/v1/internal-stock-count-proposals/compare with real Spring Security JWT, MockMvc, and PostgreSQL16. Prove 200/no-store/10 exact nonfinancial fields, negative signed diff, foreign tenant/sibling store/cashier/auditor/missing JWT/forged identity fail-closed, duplicate/malformed IDs denied, no DB stock/audit mutation. Pure test/docs only, no new route/sale/payments/unit approval/migration/production flag. Reuse existing V47 real SQL fixtures. Tests from companion mobile #358 must remain dependent on read-only endpoint proof; no actual Android/staging/merchant signoff.

CI gating: local Maven/PostgreSQL NOT RUN; require exact PR HEAD full backend FAC POS Backend Verify Java25/PostgreSQL16 Testcontainers SUCCESS prior SHA-locked merge. Keep background project launch blocked on official approvals.
Next: commit tests and status, PR, inspect CI; fix on branch if needed, merge green.

## CHECKPOINT | IN_PROGRESS | 2026-12-07
- Existing V47 PostgreSQL16 integration class extended with `@AutoConfigureMockMvc`, test-only identity-login JWT sessions and authenticated OWNER/MANAGER positive and CASHIER/AUDITOR/foreign tenant/sibling store/forged-header/invalid-ID negative HTTP routes. No new Spring production code, Flyway version, financial unit or inventory status. Production stock-count proposal flag untouched and default OFF.
- Status updated. Local Maven/Java25/PostgreSQL NOT RUN, exact HEAD Verify CI required; real device/staging/merchant approval NOT RUN.
- Next: open PR for B1.25, inspect full CI and repair if needed; only merge same-head green.

## GitHub Actions startup failure + additional negative gate | 2026-12-07

- Old PR HEAD `b907ee9beeb0f4bf887c0682af89f27677665464`, Verify [#47900290165](https://github.com/kemallaydn/fac-pos-backend/actions/runs/47900290165) completed `startup_failure` **with 0 jobs/check runs**. This is NOT a test failure or PASS; no Java/PostgreSQL tests executed.
- GitHub Actions rerun-failed-jobs API returned 403 "This workflow run cannot be retried" because no jobs were created. Repository Actions runner endpoint is not exposed through this connected GitHub API, so runner state not verified; official GitHub Status reports Actions operational on Dec 7. Account billing/quota, org policies and self-hosted runner need operator inspection if failure recurs.
- New source-only test improvement: add same-product **different proposed unit** HTTP/JWT negative case (generic 404) and assert no comparison-induced stock count/audit writes, alongside existing different-product test. No runtime production files changed.
- NEW PR HEAD after this commit needs full exact-head Java25/PostgreSQL16 CI completed SUCCESS before squash. Mobile #358 remains unmerged, current-head CI missing. No device/staging or business inventory approvals.

## Static regression fix | 2026-12-07

- Re-examined the real PostgreSQL16 V44 Flyway DDL: `pos_internal_unit_definition_proposals` enforces `UNIQUE (merchant_id, unit_code)`. The new B1.25 HTTP test `malformedDuplicateOrIncompatibleCountsCannotBeTurnedIntoInventory` initially called `unit(owner)` twice, and that helper always assigns code `EA`; this would fail with a V44 unique constraint violation before exercising the intended incompatible-unit HTTP 404 test.
- Fixed **test fixture only**: first proposed unit `EA`, second independent same-merchant proposed unit `BOX` (both COUNT and PROPOSED_UNVERIFIED). The incompatible unit UUID now reaches the actual comparison-denial assertion without violating V44. No production code/schema/flag/financial authority altered.
- Old/new CI state: earlier #249 first run [#47900290165](https://github.com/kemallaydn/fac-pos-backend/actions/runs/47900290165) was `startup_failure` with ZERO jobs; the previous PR commit `f7de94ace0bdf3b3f1e598d753b78f657ba0e92d` had NO job/check-run on inspection. The paired mobile PR #358 also had no HEAD CI. These are infrastructure/control-plane blockers, not a completed successful test. Require new HEAD full Java25/PostgreSQL16 exact-SHA SUCCESS before merge.
