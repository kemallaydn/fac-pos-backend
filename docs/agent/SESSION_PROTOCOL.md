# FAC POS | Agent session start, checkpoint and recovery protocol

Version: POS-INT-009, 2026-11-28. **Applies to any agent, human or IDE working on either FAC POS repo.**

## Entry point and source-of-truth hierarchy

Repo-root `AGENTS.md` is the durable general entry point. Root `README.md` links it; `CLAUDE.md`, `GEMINI.md`, `.github/copilot-instructions.md` and `.cursor/rules/fac-pos.mdc` are short tool-specific pointers, **not a substitute for opening the real documents**. Some tools do not automatically load repository instructions; an operator must attach the repo and provide them as project context when unsupported.

**Mandatory reading order:** `AGENTS.md` -> `AI_HANDOFF.md` -> `SESSION_STATE.md` -> newest records under `docs/agent/sessions/` -> `PROJECT_STATUS.md` (historical notes) -> architecture, contracts and issue-specific source. Also read the corresponding documents in the partner repo before changing an API or a shared user journey.

Truth priority: **current GitHub / code / checked-out SHA / exact-head CI / authorized provider and device evidence** > most recent linked PR/issue comments > committed session files > dated `SESSION_STATE.md` > historical `PROJECT_STATUS.md` > chat memory. An old PASS, issue count or unchecked milestone is never a live claim.

## START: before changing code or creating a PR

1. Identify correct repo(s) and read the mandatory documents. Inspect `git status --short`, `git branch --show-current`, `git log -1 --format='%H %s'`; do not overwrite uncommitted work from another operator.
2. With GitHub CLI when available: `gh pr list --state open`, `gh issue list --state open` and `gh run list --limit 10`. Otherwise use the connected GitHub API. Recheck CI on the **exact PR head SHA**; a workflow on an earlier commit is stale.
3. Check all linked ongoing PRs/branches/issue comments in BOTH repos, including CI queues and external blockers. Reconcile disagreements with `SESSION_STATE.md`; label the latter **STALE** if needed rather than blindly trusting it.
4. Choose an existing `LEG-###` / `POS-*` issue (or describe an authorized docs/handoff task). For LEG work inspect the frozen read-only `mobile-sales-new@6e58d67e28e2383cfb5152a43b7ae5d874d92718` source before implementation.
5. **Create a unique session record immediately** from [SESSION_TEMPLATE.md](SESSION_TEMPLATE.md), e.g. `docs/agent/sessions/2026-11-28T190000Z-pos-int-009-mobile.md`, on the working branch. Record `STARTED`, current UTC time, agent/tool identity, exact branch/main/head, linked issue/PR, objective, existing changes, active CI and what will NOT be touched. Commit/push **this record before substantial code changes** when possible, so abrupt termination has a durable recovery point.
6. If no Git writes are possible (read-only agent or permissions), add a timestamped GitHub Issue/PR comment containing the same start checkpoint or clearly report the persistence blocker. Never pretend a local uncommitted note is durable.

## DURING: progress without losing context

- Update and commit the **same session file** after the first meaningful code change, before large refactors, whenever scope/dependency changes, when a PR is opened, after CI results, and at the point a provider/device gate blocks progress.
- Include exact file paths, commits/branch names, test command + result, requested PR head SHA, which checks are queued/failed, related backend/mobile issue or PR, and next concrete command/action. Use `IN_PROGRESS` or `PAUSED_CI`; **never** mark queued CI green.
- Publish a short equivalent checkpoint in the current PR/Issue discussion when awaiting asynchronous CI, especially if the agent may stop. PR/Issue comments remain visible even when the original agent session disappears.
- For 3–5 independent parallel PRs: separate session files per workstream and PR comments. **Do not overwrite a shared root `SESSION_STATE.md` from every feature branch**: that creates stale or conflicting snapshots. Update the root overview on stable milestone/handoff PRs or a dedicated status-sync PR, reconciling against live `main`.
- A work session ends when the agent stops, **not** when a future CI result arrives. An automation must be explicitly scheduled if a later check is required; otherwise leave a precise pending handoff.
- Keep secrets, raw provider credentials, customer/card data, production URLs and signing keys out of these records and screenshots.

## END / PAUSE: mandatory exit before returning to user

1. Recheck source and diff; note tested vs not tested. Fetch current GitHub PR metadata and exact head SHA, relevant CI run IDs, and merge results (if any). Distinguish **merged** from **open**, **queued**, **failed** and **missing CI**. For a merged PR record main merge SHA.
2. Update the session file with one explicit terminal state: `COMPLETED` (all scoped work done and evidence linked), `PAUSED_CI`, `BLOCKED_EXTERNAL` or `INTERRUPTED_WIP`. Include **what changed**, **what still does not work**, **last verified test result**, **branch/commit/PR**, **scope/release gates** and **first 1–3 next actions**.
3. Commit/push the checkpoint on the same branch and include it in the PR; update PR description or post a concise PR/Issue comment. If the PR already merged, record the final status in a new narrow follow-up docs/status commit or the Issue/PR discussion; **do not rewrite the merged SHA**.
4. Where the change is a stable milestone, update root `SESSION_STATE.md` with an **as-of timestamp**, both repo main SHAs, open PRs/issue counts as actually checked, validated checks and current blockers. State `NOT CHECKED` where fresh information is missing; do not guess.
5. The last user response states exactly what is completed, what is open/blocked, and where a successor resumes. Do not claim background execution or a promise to update later without a scheduled automation.

## Recovery after another agent, context loss, crash or partial CI

1. Read `AGENTS.md`, `AI_HANDOFF.md`, `SESSION_STATE.md`, latest committed session file, then PR/Issue discussion. **Never start from a chat summary alone.**
2. Verify `main` SHAs and inspect active branch diff/uncommitted files. Find last persisted `STARTED / IN_PROGRESS / PAUSED_*` checkpoint, including exact `commit` and `PR head`. If a branch was deleted on merge, rely on merged PR and its main commit, not a missing WIP file.
3. Compare current CI with checkpoint SHA. Green checks from a previous head do not count. If tests queued, continue another independent safe issue or leave `PAUSED_CI`. If failure, inspect logs and repair.
4. If checkpoint says a task was merged, confirm via GitHub before starting duplicate implementation. If a LEG issue remains open for provider/hardware acceptance, **do not close it** because a partial source PR merged.
5. Re-run changed tests and start a new session record with `RESUMED_FROM` link; never silently overwrite the prior agent's file.

## State labels

| Label | Meaning |
| --- | --- |
| STARTED | scope and GitHub baseline captured, no implementation claim |
| IN_PROGRESS | partial branch work, tests and claims bounded |
| PAUSED_CI | pushed PR exists; required exact-head checks not all successful |
| BLOCKED_EXTERNAL | needs provider, staging, physical device or approval |
| INTERRUPTED_WIP | stopped with specific unfinished changes |
| COMPLETED | stated narrow scope done; remaining broader LEG/device gates explicit |

**No invented PASS**: `SOURCE_VERIFIED` is not `E2E_VERIFIED`, and neither is `ACCEPTED` for provider/fiscal/device-dependent functionality.

## Minimal handoff block for PR / Issue comment

~~~text
FAC POS SESSION HANDOFF — <UTC timestamp>
Repo / branch / head / main:
Issue / PR (and counterpart repo):
State: STARTED | IN_PROGRESS | PAUSED_CI | BLOCKED_EXTERNAL | INTERRUPTED_WIP | COMPLETED
Changed and committed:
Tests: <command, run link, SHA, PASS/FAIL/QUEUED/NOT RUN>
Blockers and default-off financial/device gates:
NEXT 1) ... 2) ... 3) ...
Session file:
~~~

Detailed per-session template: [SESSION_TEMPLATE.md](SESSION_TEMPLATE.md).

