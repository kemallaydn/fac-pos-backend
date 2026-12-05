# FAC POS | Rollback of wrongly routed ERP evidence work

State: STARTED | Date: 2026-12-05 UTC | Agent: ChatGPT GitHub connector
Backend main before rollback: e575a22fd58ca632a8b9790077303477d7829378
Mobile main: d39ecaa2237d8aa92550a54e3e55f35bd533886f (untouched)
Baseline before incorrectly routed session: 5725427859b3ae7551777a171587b616043051b2

## User correction and scope
User explicitly stated that the ERP-related conversation was pasted into the wrong project and requested removal. Undo ONLY assistant-authored ERP evidence PRs #230, #231, #232, #233, #234 from this conversation. Preserve all existing POS functionality and previously committed work through backend PR #229 (SHA 5725427859b3ae7551777a171587b616043051b2) and all existing mobile files.

Restore code modified by #234 from baseline, remove files newly added by #230-234, restore PROJECT_STATUS.md to baseline and append accurate rollback note. No hard reset or force-push; undo via a traceable tested PR. Existing external issues #178/#327 are not closed and earlier work is NOT claimed reverted.

## Verification
- Current main and PR diffs checked against baseline. No open PRs at START.
- Exact-head Java25/PostgreSQL16 CI required before squash merge.
- Local Maven/PostgreSQL NOT RUN in connected GitHub environment.

## CHECKPOINT
STARTED, no code changes yet.
