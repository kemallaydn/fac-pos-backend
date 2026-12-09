# POS-INT-010 | macOS backend runner idle-sleep guard and CI diagnostics

State: PAUSED_CI
Started UTC: 2026-12-09T11:36:00.538Z
Last checkpoint UTC: 2026-12-09T11:37:11.629Z
Repo: kemallaydn/fac-pos-backend
Agent: ChatGPT / connected GitHub tools
Branch: ci/pos-int-010-macos-runner-awake-20261209
Observed backend main: `9b1e64193c11c0f0a5f4c5dbeac349489612c953`
Observed mobile main: `d97e52cba2559321b13eda346850793bf8128570`
Issue: https://github.com/kemallaydn/fac-pos-backend/issues/259
Existing dependent PR: https://github.com/kemallaydn/fac-pos-backend/pull/258, HEAD `75b19de969fc237de715f058f87c7c5041d3d4ed`

## Scope

- Investigate repeated abrupt macOS self-hosted runner failures while `mvn -B -ntp clean verify` is executing PostgreSQL Testcontainers.
- Propose a minimal macOS idle-sleep assertion around the **same** full Maven/PostgreSQL command, plus bounded, non-sensitive start/end diagnostics. This cannot prevent lid-close sleep, service termination or host loss; cause remains unconfirmed.
- Preserve backend workflow exact-head, all tests, 40m job timeout, security permissions, concurrency groups, and production inventory/payment feature flags.
- Do not alter or force-push currently running #258, and do not merge this experimental CI patch without successful exact-head workflow.

## START baseline

- GitHub API observed `main=9b1e64193c11c0f0a5f4c5dbeac349489612c953`; no local checkout, working-tree state NOT CHECKED (connector-only).
- #258: open, mergeable, direct main, run https://github.com/kemallaydn/fac-pos-backend/actions/runs/48150939978 attempt 2 **IN_PROGRESS** during full PostgreSQL verification; not PASS.
- Main push CI https://github.com/kemallaydn/fac-pos-backend/actions/runs/48150832382 concluded FAILURE mid Testcontainers, no captured job log (404); exact cause NOT VERIFIED.
- Prior #257 exact-head run 48064221716 attempt 4 SUCCESS and squash-merged `9b1e64193c11c0f0a5f4c5dbeac349489612c953`.
- Plan: change only `.github/workflows/backend-verify.yml`, this session file and `PROJECT_STATUS.md`; inspect CI and record status.
- Live stock, sales, price, unit authorization, payment, provider, staging and device release remain **OFF / NOT VERIFIED**.

## CHECKPOINT

- Await implementation and new PR exact-head Java25/PostgreSQL16 workflow. No local macOS execution possible in connected GitHub-only environment.

## CHECKPOINT 2026-12-09T11:37:11.629Z | PAUSED_CI

- Committed CI workflow modification: `.github/workflows/backend-verify.yml` commit `f871be2e8dfd44d5a93660a234894f2d15552007`. The exact same full `mvn -B -ntp clean verify` is executed under macOS `caffeinate -ims`; no tests skipped and no result masked. Sanitized host boot/power/disk diagnostics and Bash EXIT status are logged if runner remains alive.
- `PROJECT_STATUS.md` note committed as `04dd5f0a62fd3855c1c2b099072a64e4f8040f71`. No product, stock, finance or shared libraries changed.
- Bash syntax check of the new workflow shell section: PASS (`bash -n` on non-macOS container). macOS `caffeinate`, full Maven/Java25/PostgreSQL16 and exact-head CI: **NOT RUN** for this new branch at checkpoint; GitHub PR to be opened against main with final HEAD.
- Existing #258 exact head `75b19de969fc237de715f058f87c7c5041d3d4ed`, attempt 2 #48150939978 last observed IN_PROGRESS. This branch does not modify or cancel it.
- Root cause of previous runner termination is unknown; Mac lid closure, user session restart, forced kill, network, runner lifecycle remain unverified. Host operator must use `_diag` and power logs if still failing.
- No provider, staging, hardware, certified unit, stock, fiscal or payment authorization is implied by a CI fix.

## END / PAUSE 2026-12-09T11:37:11.629Z

- State: **PAUSED_CI**, not merged.
- Next 1: open a small PR against `main` for this CI-only branch, verify exact-head CI and review shell behavior.
- Next 2: merge only after a completed full Java25/PostgreSQL16 workflow SUCCESS; leave #259 open until runner stability confirmed.
- Next 3: separately check #258 exact-head full CI; squash merge only if completely SUCCESS. Keep its head untouched during its active attempt.
- Source-only Bash syntax PASS; Mac runner and device tests NOT RUN.

## CHECKPOINT 2026-12-09T11:38:53.505Z | REBASED, PAUSED_CI

- #258 exact-head full CI #48150939978 attempt 2 completed SUCCESS and its PR was squash merged to backend main `7fedc19ef7fd0a5d64781935a7a6cd04d5c87b22`. Main now includes V55 and B1.33 concurrent candidate revision test.
- #260 CI-only branch was based on prior main. Rebuilt tree on current `7fedc19ef7fd0a5d64781935a7a6cd04d5c87b22` while preserving the new B1.33 `PROJECT_STATUS.md` entry and adding POS-INT-010 entry. Only .github workflow, status and this session file are changed.
- Old CI run #48293302765 on prior #260 head must be treated STALE once the branch is rewritten. New exact HEAD full CI required; status PAUSED_CI, NOT GREEN.
- No production feature, financial authority, stock write, device/provider/fiscal release or general Mac host control added.
