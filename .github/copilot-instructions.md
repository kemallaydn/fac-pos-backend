# FAC POS | Repository-wide Copilot instructions

Before any code or docs modification, **read the complete root `AGENTS.md`, `AI_HANDOFF.md`, `SESSION_STATE.md` and `docs/agent/SESSION_PROTOCOL.md`**. Inspect current GitHub issues, PR heads/CI and counterpart repo, do not rely on stale project-status logs.

Create a uniquely named committed session checkpoint from `docs/agent/SESSION_TEMPLATE.md` at task START. Persist meaningful interim work. At END/PAUSE, commit and post in PR/Issue: exact branch/commit/CI states, tested vs pending, blocked providers/devices, next 1–3 steps.

Legacy `mobile-sales-new` is pinned **read-only**; no financial activation, guessed price/tax/stock, repeated charge on UNKNOWN or device certification claim from CI. Use linked issue-first small PRs; merge only on exact-head green checks. If instructions are not automatically applied in your context, manually open these files first.

