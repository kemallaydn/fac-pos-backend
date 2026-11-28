# FAC POS Backend | Server architecture, contracts, implementation and acceptance

This **backend-specific execution manual** complements root [AI_HANDOFF.md](../AI_HANDOFF.md) and [AGENTS.md](../AGENTS.md). The canonical end-to-end engineering workflow is in the mobile repository: [AI_DELIVERY_WORKFLOW.md](https://github.com/kemallaydn/fac-pos-mobile/blob/main/docs/AI_DELIVERY_WORKFLOW.md). No material here is a claim of provider certification.

## Phase map (shared four tracks)

| Track | Backend responsibility | Evidence before handoff |
| --- | --- | --- |
| T1 shared design system | stable DTO schemas, errors, explicit auth/scope and unavailable status; **not** UI colors | versioned OpenAPI/contract tests, 401/403/404/409/timeout cases |
| T2 market-first cashier | verified product identity and eligible terminal, later server-authoritative quote, stock and VAT | sanctioned PMS fixtures and signed quote authority before money display |
| T3 all LEG issues | server-owned business capability for each B row; support M-owned screen when API needed | source trace, service tests, authorization + exact-head CI, companion mobile PR |
| T4 real acceptance | staging CA/auth, PMS/PSP/TMS/fiscal contracts, idempotency, device and operator evidence | signed sanitized fixture/result, cross-repo E2E, operator signoff |

## Package and dependency rules

~~~text
com.fac.pos/
  config/ security/ identity/ authorization/
  merchant/ store/ terminal/ user/
  catalog/ inventory/ pricing/
  sales/ payment/ refund/
  campaign/ customer/ reporting/
  synchronization/ audit/ integration/
~~~

**Feature-first modular monolith**; create only actual code. Controller -> service/domain -> repository, or domain/service -> narrow port -> vendor adapter. No financial provider SDK calls from a controller or mobile UI. Constructor injection, immutable request/response where appropriate, explicit request constraints and deny-by-default auth.

**Database:** PostgreSQL 16, Flyway migrations, `ddl-auto=validate`. Schema/invariant change gets migration, backwards compatibility plan, transaction/restart tests and safe rollback strategy; do not silently edit applied Flyway migrations or deploy destructive changes without approval.

**Identity:** published identity-login starter used as a dependency without source edits. Auth principal -> POS actor -> active membership -> store authorization -> active, trusted terminal (when operation requires it). Client-provided merchant/store/terminal IDs do not grant privileges.

## Source-to-server work units

1. Read pinned legacy source file and exact callsite, including commented/disabled paths; write a source contract/evidence note and sanitized fixture. The old app may contain bugs; do not preserve vulnerable behavior.
2. Compare existing backend OpenAPI and DTO/service implementation. Define behavior as OBSERVED, PROPOSED or VERIFIED. Verify currency units, VAT rounding, stock source, weighted quantities, unknown payment statuses and response envelopes; never guess.
3. Implement typed inbound/outbound validation, tenant/role scoping and bounded external HTTP behavior, explicit status semantics and independent audit. Use narrow port for PMS/PSP/TMS/fiscal device/provider.
4. Test positive and negative authorization, duplicate/replay/retries, unknown/timeout, process restart or DB recovery if relevant, cross-store/tenant isolation and migration safety.
5. Link to mobile issue/PR; run Java/Postgres/Testcontainers CI and cross-repo contract tests. UI is not allowed to infer a successful monetary result from a local button click.
6. Update status docs and issue, merge only after exact-head required CI SUCCESS and diff review. Functional acceptance remains OPEN until certified end-to-end proof.

## Exact state and money safety

- **Identity-only lookup** returns barcode/stockCode/description or explicit NOT_FOUND/UNKNOWN; absence of priced data does **not** imply zero.
- Unpriced local draft is not a sale. Duplicate barcode listing behavior and multi-priced sale-line identity are separate; monetary quote rows may need ordinal/evidence/tax distinctions.
- Real quote must derive from authoritative approved merchant/store price, stock, tax, fiscal and discount policies; explicit decimal scale/ISO currency and exact arithmetic, not JS or Java float guesses.
- Preserve payment, TMS record, receipt, print, bank settlement and synchronization as **separate persisted states**. Handle provider timeout as UNKNOWN / reconciliation-only, no fresh charge.
- Real payment, terminal activation, refund decision, financial release, fiscal Z and secret rotation remain disabled/restricted until provider, RBAC, audit and operational authorization is verified.
- Provider-specific branch error codes and legacy response headers must be characterized, not flattened by truthy checks.

## PR checklist / minimum test matrix

| Check | Required proof |
| --- | --- |
| Legal scope | real Issue ID + frozen file/line + source status + explicit exclusions |
| API | compatible OpenAPI/DTO snapshot; mobile companion impact; malformed/unknown responses |
| Auth | 401/403, cross-tenant/store, terminal disabled/revoked, identity replay |
| Money safety | exact units, no rounding guesses, idempotency, timeout HOLD, no duplicate charge |
| Persistence | Flyway validate, Postgres/Testcontainers, restart/concurrent replay if touched |
| CI | exact PR HEAD SHA and completed required Java25/Postgres workflows SUCCESS |
| Deployment | documented feature flags default-off, staging/provider and device status |
| Issue | `Refs` partial / `Closes` after complete acceptance, status and blocker updated |

Commands are discovered from repository Maven/Actions configuration rather than invented; a build success must cite the actual executed command and run ID. Do not use production money or real PAN/CVV in tests.

## Cross-repository and device handoff

Backend publishes authoritative contract and error/state semantics; mobile implements read-only/provisional UI then enables only approved gated behaviors. For native terminal/scanner/scale/printer/PSP, operator supplies hardware model, firmware, SDK license, sanitized real fixtures and execution evidence. Test screenshots or green workflows are not permission to charge. Related mobile references: [Design System plan](https://github.com/kemallaydn/fac-pos-mobile/blob/main/docs/design/RETAIL_POS_DESIGN_SYSTEM_PLAN.md) and [mobile architecture evolution](https://github.com/kemallaydn/fac-pos-mobile/blob/main/docs/architecture/MOBILE_ARCHITECTURE_EVOLUTION.md).

## Blocker recording

For an unavailable approved contract, keep issue and release gate OPEN; record **provider name, required sanitized request/response/status cases, actor/terminal authority, financial/fiscal units, owner of evidence, test environment and next safe independent action**. Source-only models are allowed for exploration but never labeled complete.

