# POS-INT-009 | Backend agent-session checkpoint

| Field | Value |
| --- | --- |
| Session | `2026-11-28-pos-int-009-backend` |
| Repo | `kemallaydn/fac-pos-backend` |
| Agent | ChatGPT GitHub connector |
| Started UTC | `2026-11-28T18:57:28Z` |
| Last checkpoint UTC | `2026-11-28T18:59:30Z` |
| State | **PAUSED_CI** |
| Branch | `docs/pos-int-009-agent-session-resume` |
| Last committed work at this checkpoint | `1104914cf31e7ecd2fa4cc945d6f272a836a72bd` |
| Main baseline | `5555ef34f693332387904c2285a25181c5c72e5c` |
| Partner main baseline | `e7972f173302b6f7205dd7dfd955d7058faac97a` |
| Issue/PR | POS-INT-009 docs task, PR not yet created at start |
| Resumed from | Docs main milestones mobile #183, backend #167 |

## Goal / isolation

Make agent startup **discoverable** from root and tool-specific project instruction files, and persist open/in-progress/pause/complete handoffs so another AI can reliably take over after interruption. Documentation-only; no Java/TypeScript runtime, pricing, payment, schema, vendor or terminal flags.

## START snapshot

- At session start, both previous documentation PRs merged after exact-head CI SUCCESS.
- Open PRs: 0 each; open issues: Mobile 96, Backend 64 (as-of; not live).
- Current branch: `docs/pos-int-009-agent-session-resume` created from verified main.
- Newly committed files: `docs/agent/SESSION_PROTOCOL.md` and `docs/agent/SESSION_TEMPLATE.md`; both provide tool-independent rules and a standard checkpoint.
- Local uncommitted work: NOT CHECKED (GitHub connector session, not a local clone).
- Must still write: root instructions, tool-specific pointers, root `SESSION_STATE.md`, this checkpoint, PR description/check state and final PAUSED_CI/COMPLETED outcome.

## NEXT

1. Finish discoverability pointers for this repo.
2. Create docs PR and wait for **exact-head CI**, merge only on success.
3. Update this file / PR comment with final branch, test, blocker and continuation actions.

## PAUSE CHECKPOINT — 2026-11-28T18:59:30Z

- **State:** PAUSED_CI (pending required exact-head PR workflows; no merge yet at this checkpoint).
- **PR:** https://github.com/kemallaydn/fac-pos-backend/pull/168; companion: https://github.com/kemallaydn/fac-pos-mobile/pull/184.
- **Source delivered:** root AGENTS/README/AI_HANDOFF/PROJECT_STATUS discovery, per-tool Claude/Gemini/Copilot/Cursor pointers, root SESSION_STATE snapshot, mandatory SESSION_PROTOCOL, SESSION_TEMPLATE, this session checkpoint and GitHub PR template. **Docs only**.
- **Verification:** GitHub file writes and PR creation succeeded. Full PR checks **NOT YET VERIFIED** at this checkpoint. Staging, devices and providers **NOT RUN**, no financial/SDK flags touched.
- **Next 1:** Fetch PR #168 latest HEAD and required GitHub Actions run IDs; verify all completed SUCCESS on same SHA.
- **Next 2:** Review changed paths and file diff for docs-only scope, then squash with expected head SHA if all gates pass.
- **Next 3:** Post exact merged SHA/CI or still-pending blocker in PR conversation, and include link in next-agent user handoff. Never infer source/device certification from docs CI.
- **Persistence:** This checkpoint is committed to the working branch. Final PR conversation comment is the durable channel if this branch is merged/deleted.
