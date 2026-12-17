# FAC POS | Current handoff snapshot

As-of 2026-12-17 inspection, before documentation-only commits. NOT live state.

- Backend main inspected: a10609502065076086a275a6142ed499cc2ae2cd; 0 open PRs, 62 open issues.
- Mobile main inspected: c8bc74e41b79f8100c1467c2a4b2c2bf16cac7cc; 0 open PRs, 96 open issues.
- Latest CI on these heads: NOT CHECKED in this documentation session. No manual CI dispatch; docs commits use skip ci. Do not treat this as test success.
- Current next actions: read [execution queue](docs/agent/EXECUTION_QUEUE.md), verify live PR/issue/CI state, inspect backend #178 and mobile #327 current code and linked evidence, prepare issue-specific implementation brief before coding. Choose independent unblocked work; no financial activation or external ERP/PMS/HYBRID sourcing.
- Real device, staging, certified provider and business acceptance remain separate gates. No production changes.
- Historical snapshot below retained for audit only; its old next actions and counts are superseded.

---

# FAC POS Backend | LAST VERIFIED project snapshot

**As-of: 2026-11-28T18:57:28Z (UTC). This is a committed snapshot, NOT live GitHub state.** The successor must first use [AGENTS.md](AGENTS.md) -> [AI_HANDOFF.md](AI_HANDOFF.md) -> [agent session protocol](docs/agent/SESSION_PROTOCOL.md) and then verify actual GitHub main, PR heads, CI and issue statuses. Never infer that the numbers below still hold.

## GitHub facts at snapshot time

| Field | Last verified |
| --- | --- |
| This repo | [kemallaydn/fac-pos-backend](https://github.com/kemallaydn/fac-pos-backend) |
| Main after documentation PR merge | `5555ef34f693332387904c2285a25181c5c72e5c` |
| Other FAC POS main | `e7972f173302b6f7205dd7dfd955d7058faac97a` |
| Open PRs in this repo | **0** (checked after prior docs merge, before POS-INT-009 PR) |
| Open issues in this repo | **64**, including incomplete LEG acceptance |
| Both-repo open issue snapshot | Mobile **96** + Backend **64** = **160**; counts will change |
| Prior AI docs milestone | [Mobile PR #183](https://github.com/kemallaydn/fac-pos-mobile/pull/183) and [Backend PR #167](https://github.com/kemallaydn/fac-pos-backend/pull/167) squash-merged after exact-head CI success |
| Current handoff improvement | **POS-INT-009 in progress** on `docs/pos-int-009-agent-session-resume`; latest actual branch/PR state must be fetched |

## Product delivered versus not delivered

- **Source infrastructure exists:** RN CLI TypeScript mobile shell, read-only identity catalog/basket/scoped session, terminal selection and recovery scaffolding; Java 25 Spring Boot backend authorization, tenant/store/terminal boundaries, catalog identity, pure price/quantity models, persisted review/recovery boundaries. Inspect actual files before treating any workflow as complete.
- **Incomplete external gates:** authoritative PMS price/stock/tax and weighed-product rules; signed live quote; certified PSP/TMS/fiscal transactions; scanner/scale/payment terminal/printer validation; authenticated real staging E2E and operator/business release. **Do not enable finance or treat a successful mock as proof.**
- **Existing UI target:** supermarket/market-first Kasa responsive phone/tablet, common accessible design tokens and components, same domain for apparel and handheld; current `PosAppShell.tsx` and `PosApiClient.ts` are refactor candidates, not green-lit rewrites.
- **Legacy parity:** 145 atomic `LEG-###` issues are a scoped acceptance register; source-only PRs leave full behavior/device/provider acceptance open.

## Current priority / next safe work

1. Complete and verify **POS-INT-009 agent discovery and durable session checkpoint** in both repos; use [session checkpoint](docs/agent/sessions/2026-11-28-pos-int-009-backend.md) and GitHub PR for exact status.
2. P0 Mobile shared Design System components and market-first Kasa source-safe layouts with screenshot/QA evidence, plus small behavior-preserving AppShell/API client refactors.
3. Continue other safe LEG issues against pinned source and exact real backend contract, coordinate companion mobile/backend PRs, and leave provider/device acceptance explicitly blocked when missing.

## Where successor reads live continuation

- **Start:** [AGENTS.md](AGENTS.md), [AI_HANDOFF.md](AI_HANDOFF.md), [session protocol](docs/agent/SESSION_PROTOCOL.md).
- **Last handoff:** latest committed record under `docs/agent/sessions/`, particularly [POS-INT-009 Backend session](docs/agent/sessions/2026-11-28-pos-int-009-backend.md) while that task is active.
- **Historical detail:** [PROJECT_STATUS.md](PROJECT_STATUS.md) and [IMPLEMENTATION_PLAN.md](IMPLEMENTATION_PLAN.md).
- **Live state:** GitHub PRs, issues, review comments, exact-head CI and real code, in **both** repos.

**Ownership rule:** only update this file for a verified, committed milestone; write work-in-progress changes to the unique session file and PR/Issue comments. This prevents parallel PRs overwriting one global status.

