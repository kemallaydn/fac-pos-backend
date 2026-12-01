# FAC POS Backend | AI handoff and source-of-truth guide

> **New durable product decision:** [POS-ARCH-003: INTERNAL + EXTERNAL + HYBRID source authority](docs/POS_ARCH_003_MULTI_SOURCE_CATALOG_PRICING_INVENTORY.md). Accepted direction, not implemented. Backend is the source resolver; mobile never needs a compulsory ERP/PMS. Read this before designing catalog, price, stock, units or quote APIs.


> **START / RESUME BEFORE ANY WORK:** Read [SESSION_STATE.md](SESSION_STATE.md) (last verified snapshot), [docs/agent/SESSION_PROTOCOL.md](docs/agent/SESSION_PROTOCOL.md) (mandatory start/checkpoint/end protocol), newest committed `docs/agent/sessions/` note and GitHub PR/Issue comments. Verify exact live main/PR/CI before believing any snapshot. **At START commit a unique session record; during material work update it; at END or PAUSE push the exact outcome, tests and 1–3 next steps.** If no Git write access, leave the same evidence in the PR/Issue discussion and report persistence limits.
> **Discovery:** Root [AGENTS.md](AGENTS.md) is the general entrypoint; `CLAUDE.md`, `GEMINI.md`, `.github/copilot-instructions.md` and `.cursor/rules/fac-pos.mdc` are short tool-specific pointers, not guarantees of automatic reading. For any other AI, explicitly instruct it to start with root `AGENTS.md`.


Updated 2026-11-28. **This is a stable procedure, NOT a substitute for live code, PR and CI inspection.**

## Mission and source boundaries

Deliver the server-side capabilities required to migrate **all 145 observed legacy business behaviors** from pinned read-only `kemallaydn/mobile-sales-new@6e58d67e28e2383cfb5152a43b7ae5d874d92718` into modern FAC POS, with safe market/supermarket-first cashier and other retail layouts on `kemallaydn/fac-pos-mobile`. The 145-row [feature register](docs/legacy-parity/FEATURE_MATRIX.md) records acceptance, not completion. The mobile repo owns [the cross-repo execution workflow](https://github.com/kemallaydn/fac-pos-mobile/blob/main/docs/AI_DELIVERY_WORKFLOW.md), [retail UX/Design System](https://github.com/kemallaydn/fac-pos-mobile/blob/main/docs/design/RETAIL_POS_DESIGN_SYSTEM_PLAN.md) and [legacy feature playbook](https://github.com/kemallaydn/fac-pos-mobile/blob/main/docs/legacy-parity/LEGACY_FEATURE_EXECUTION_PLAYBOOK.md).

## Required onboarding, in order

1. Read [AGENTS.md](AGENTS.md), [PROJECT_CONTEXT.md](PROJECT_CONTEXT.md), [ARCHITECTURE.md](ARCHITECTURE.md), [BUSINESS_RULES.md](BUSINESS_RULES.md), [API_CONTRACTS.md](API_CONTRACTS.md), [IMPLEMENTATION_PLAN.md](IMPLEMENTATION_PLAN.md), [PROJECT_STATUS.md](PROJECT_STATUS.md).
2. Read [backend delivery playbook](docs/POS_BACKEND_DELIVERY_PLAYBOOK.md), [source behavior catalog](docs/legacy-parity/BEHAVIOR_AND_CONTRACTS.md), [145-row matrix](docs/legacy-parity/FEATURE_MATRIX.md) and actual OpenAPI schemas under `src/main/resources/contracts/openapi/`.
3. Read mobile [AI_HANDOFF.md](https://github.com/kemallaydn/fac-pos-mobile/blob/main/AI_HANDOFF.md) and its design/workflow/architecture plans before any cross-repo interface change.
4. Verify actual GitHub `main` SHAs, open issues/PRs, latest relevant changes and **exact-head workflow results**. Old status/checklist headings may be historical. Never rely on an unverified memory of what merged.

## Architecture and invariant decisions

- Java **25**, Spring Boot **4.1.2**, Maven, PostgreSQL **16**, Flyway + Hibernate `ddl-auto=validate`, one feature-first modular monolith under **`com.fac.pos`**, not microservices.
- Controller: transport and request validation; service/domain: actor/tenant/store/terminal authorization, idempotency, transaction boundaries; repository: persisted data; ports/adapters only for complex provider/terminal integrations. No controller -> repository bypass.
- Consume independent `kemallaydn/identity-login` starter; **do not change the shared library**. A verified identity is **not** automatically an authorized POS user or terminal.
- Real price, stock, VAT/rounding, weighted-unit conversion and quote signing need approved authoritative contracts. Existing exact-money, rational-quantity and legacy price-list helpers are partial **mathematical/source characterization**, not authorization.
- Payment approved != sale posted != fiscal receipt issued != print successful. An unknown provider response blocks duplicate charging; status/reconciliation must be durable, scoped and audited. Never auto-repeat financial POST.
- No real money, PSP/provider/fiscal endpoints, production feature flags, irreversible migrations or deployment without required verification and explicit release/operator approval. Never copy legacy secrets, raw provider URLs, licensed SDK binaries or PII.

## Four delivery tracks to follow with Mobile

1. **Design System**: support typed, stable, fail-closed DTOs and backend scope; mobile owns visual components.
2. **Market-first reference cashier**: provide only verified identity and scope now; later approved price/stock/tax/quote. No fake checkout authorization.
3. **145 LEG migration**: work issue-first; connect each behavior to backend/mobile code, source fixtures, contract and error paths. Partial PRs use `Refs #N`; a merged pure model does not close its LEG issue.
4. **Staging/provider/device/business acceptance**: contract fixtures, Java/Postgres tests, authenticated staging and real operator evidence. Mobile's physical device tests remain a separate gate.

## Repeatable issue -> PR -> CI -> main algorithm

1. Pick unblocked backend LEG or POS issue, trace pinned legacy caller/response, identify cross-repo need and current endpoint. Explicitly classify OBSERVED/MOCK/PROPOSED/OPEN vs verified provider authority.
2. Write bounded tests for success, rejection, cross-tenant/role, timeout/pending, duplicate/idempotency, schema migration and recovery. Implement the narrowest domain/service/API adapter incrementally.
3. Keep published DTO compatibility or coordinate mobile issue/PR and contract tests; guard unknown provider status and keep money as exact minor units. Update issue, docs/contract and `PROJECT_STATUS.md` accurately.
4. Push PR with exact issue ID/source evidence/tests/blockers; up to **3–5 independent** PRs may move in parallel, but do not stack/conflict blindly.
5. Check **same exact PR head SHA** and every required workflow SUCCESS; review security/compatibility diff, then squash merge. Queued/missing/failing CI means **NO MERGE**.
6. Record main commit and remaining external gates; close issue only when all its real functional + security/staging/provider/device conditions are evidenced.

## Focus order, as prerequisites permit

- Tenant/actor/store/terminal safety and typed catalog identity/authorized lookup.
- Provider-approved catalog pricing, stock, weighed quantity/scale semantics, tax and canonical quoted sale rows (not guessed from legacy source).
- Idempotent durable payment/sale/receipt/TMS/fiscal boundaries and HOLD/reconciliation after external contracts.
- Refund/report/day-close/customer/loyalty/device acceptance as individually specified in the 145-row matrix.
- Cross-repo design/accessibility/performance/device acceptance, finally separate production release authorization.

When blocked by PMS/PSP/TMS/fiscal/vendor credentials or real device, **do not invent them**. State the precise gate, keep the issue open, choose another safe independent issue.

