# FAC POS | Gemini CLI project context

Mandatory reading order on every session: [AGENTS.md](AGENTS.md) -> [AI_HANDOFF.md](AI_HANDOFF.md) -> [SESSION_STATE.md](SESSION_STATE.md) -> [docs/agent/SESSION_PROTOCOL.md](docs/agent/SESSION_PROTOCOL.md). The session-state snapshot may be stale: independently check both repos' live main SHA, issues, PRs, exact-head workflow runs and latest saved session record.

**START:** create and commit a unique `docs/agent/sessions/` checkpoint using [SESSION_TEMPLATE.md](docs/agent/SESSION_TEMPLATE.md). **DURING:** checkpoint after material changes and PR/CI transitions. **END:** commit/push status, verified tests, blockers, exact SHA and next 1–3 actions; publish a PR/Issue comment.

Preserve fail-closed POS payment/financial states, pinned legacy read-only source and external device/provider signoff. If this tool does not load project instructions automatically, open these files as first context.

