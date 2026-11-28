# FAC POS | PR scope, evidence and next-agent checkpoint

> Repo agents: first read [AGENTS.md](../AGENTS.md), [AI_HANDOFF.md](../AI_HANDOFF.md), [SESSION_STATE.md](../SESSION_STATE.md) and [agent session protocol](../docs/agent/SESSION_PROTOCOL.md). The finished PR must allow a different AI to resume without chat history.

## Issue and scope

- Task / LEG ID:
- Linked Issue: `Refs #...` for partial work. Use `Closes #...` only after full issue acceptance, including external/device gates if required.
- Legacy pinned source path and observed behavior (if applicable):
- Companion backend/mobile issue or PR:
- What is delivered (specific paths):
- Exclusions / disabled capabilities:

## Verification at this exact HEAD

- PR HEAD SHA:
- Tests actually executed and results (or `NOT RUN`):
- GitHub Actions run IDs + required status (must be completed SUCCESS before merge):
- Security: actor/merchant/store/terminal, negative scope, error/timeout/UNKNOWN:
- ABI/Android build, staged HTTPS E2E, physical scanner/scale/printer/terminal, provider/fiscal approval: `VERIFIED` or `PENDING / BLOCKED` with evidence. **CI alone is not physical or fiscal sign-off.**

## Agent session / next handoff

- Latest committed checkpoint path under `docs/agent/sessions/` (or equivalent Issue/PR comment if unable to write):
- START baseline captured: main SHA, open PRs, existing changes:
- When stopping: `COMPLETED` / `PAUSED_CI` / `BLOCKED_EXTERNAL` / `INTERRUPTED_WIP`:
- Files/branches/commits currently in flight:
- Next action 1:
- Next action 2:
- Next action 3:

**Merge gate:** re-fetch HEAD, all required checks SUCCESS and diff review; do not merge missing/queued/failed CI or guess external approval. Update a timestamped Issue/PR comment if the session ends after the file was already merged.
