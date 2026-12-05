# FAC POS Backend agent session — internal-only architecture correction

| Field | Value |
| --- | --- |
| Session | 2026-12-05-pos-arch-003-internal-scope-backend |
| Agent | ChatGPT, connected GitHub tools |
| State | STARTED |
| Start date UTC | 2026-12-05 |
| Branch | `docs/pos-arch-003-internal-only-20261205` |
| Base main SHA | `882acd0f7c7993dda72382b0d0c5ae89ceb7c4e8` |
| Mobile main SHA | `a69741f1f87b2cf16ad0758a8cf7adb2dda52420` |
| Issue | https://github.com/kemallaydn/fac-pos-backend/issues/178 |
| Mobile counterpart | https://github.com/kemallaydn/fac-pos-mobile/issues/327 |
| Resumed from | merged backend #235/#236; mobile #345 |

## Scope and initial verification

Both repositories had zero open PRs when checked. Backend main `FAC POS Backend Verify` run `47540154721` completed SUCCESS on the exact main SHA. No local checkout or local worktree is available; repository GitHub branch is the source of truth. Existing session notes are historical. The previously adopted EXTERNAL ERP/HYBRID scope was withdrawn, and both epic bodies were corrected on 2026-12-05.

This narrow documentation PR creates an **active internal-only delivery map** and clarifies that the old multi-source ADR body is historical. It does **not** enable production flags, alter code, authorize quote pricing, inventory, fiscal, PSP, provider, device hardware, or migrations. Exact PR-head checks must succeed before merge. No tests are claimed as run at start.

## CHECKPOINT / exit

State: PAUSED_CI until exact PR-head CI succeeds; if merged, successor verifies the main merge SHA and records any later acceptance separately.
Files intended: this new session file, `docs/POS_INTERNAL_CATALOG_DELIVERY.md`, and the withdrawn ADR warning heading.
Commands / tests: GitHub Actions only; no local tests.
Next 1: inspect PR exact-head CI and any failed checks.
Next 2: if green and compatible, squash merge; otherwise repair.
Next 3: implement one safe backend identity-only search/filter slice with tests and mobile companion issue, without priced checkout.
