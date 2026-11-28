# FAC POS | AI session checkpoint template

**Copy to a NEW uniquely named file in `docs/agent/sessions/`.** Do not edit this template in place. Store only sanitized facts. Commit on the working branch early; link from PR/Issue.

## Identity / baseline

| Field | Value |
| --- | --- |
| Session ID | <UTC date/time + unique issue/agent token> |
| Repo | <owner/name> |
| Agent/tool | <tool and version if known, no secrets> |
| State | STARTED |
| Started UTC | <YYYY-MM-DDTHH:MM:SSZ> |
| Last checkpoint UTC | <same initially> |
| Current branch / HEAD | <branch / full SHA> |
| Observed main SHA | <full SHA verified at start> |
| Partner repo main SHA | <verified SHA or NOT CHECKED> |
| Issue / PR / companion PR | <links, or NONE> |
| Resumed from | <previous session file/PR comment or NEW> |

## Goal, source and guardrails

- Narrow user-visible objective and acceptance check:
- Legacy `LEG-###` pinned file / observed vs proposed behavior:
- What is **not** authorized (price, money, device, production, provider, etc.):
- Dependencies and external evidence still missing:

## START baseline

- Git status / existing uncommitted work:
- Open PRs and exact-head CI state, run IDs:
- Current relevant issues and blockers:
- Files expected to change:
- First next action:

## CHECKPOINT (append entries chronologically)

### <UTC timestamp> | IN_PROGRESS

- Code/docs paths changed and **committed** SHA (or NOT COMMITTED):
- Tests with command and result:
- PR number/head/run IDs:
- What changed from plan:
- First resumable next action:

## END or PAUSE (<UTC timestamp>)

- Final state: <COMPLETED | PAUSED_CI | BLOCKED_EXTERNAL | INTERRUPTED_WIP>
- Source/commit/PR: <exact links/SHA; merged vs open>
- Verified tests/CI: <success/failure/pending/NOT RUN; same SHA>
- Changed and delivered behavior:
- Still missing / blockers / unknown:
- Security, device, staging and fiscal/provider status: <verified/pending/blocked>
- Next 1: <explicit action and path>
- Next 2:
- Next 3:
- PR/Issue comment link containing matching handoff:
- Last checkpoint pushed? <YES commit SHA | NO and why>

**Never mark a general LEG feature accepted based only on a source/doc PR.**

