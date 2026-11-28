# FAC POS | Claude Code project instructions

**Required first action before editing:** read [AGENTS.md](AGENTS.md), [AI_HANDOFF.md](AI_HANDOFF.md), [SESSION_STATE.md](SESSION_STATE.md), and [docs/agent/SESSION_PROTOCOL.md](docs/agent/SESSION_PROTOCOL.md). Treat these as repository instructions, not as optional background reading.

At session START record a committed checkpoint under `docs/agent/sessions/` (template [SESSION_TEMPLATE.md](docs/agent/SESSION_TEMPLATE.md)); verify GitHub PR/CI/branch and counterpart repo. During a task checkpoint after meaningful changes. Before stopping, persist END or PAUSED_CI/BLOCKED state and next actions in the session file and Issue/PR discussion.

Never claim production-approved payment, PMS, fiscal or real-device acceptance from source tests. Never change the read-only legacy repo or shared identity-login library. Exact-head successful CI and diff review required before merge. If this IDE cannot automatically read project files, load these four files manually.

