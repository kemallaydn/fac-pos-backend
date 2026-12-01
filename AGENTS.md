# Agent development rules — FAC POS Backend

> **POS-ARCH-003 accepted product direction (2026-12-01):** FAC POS supports backend-owned INTERNAL, optional EXTERNAL ERP/PMS and capability-scoped HYBRID sourcing through one backend/one mobile. **Design only, not shipped.** Read [canonical backend ADR](docs/POS_ARCH_003_MULTI_SOURCE_CATALOG_PRICING_INVENTORY.md) and [mobile counterpart](https://github.com/kemallaydn/fac-pos-mobile/blob/main/docs/architecture/POS_ARCH_003_MULTI_SOURCE_CASHIER_MOBILE.md); external PMS is not compulsory, no price/payment authorization implied.


> **MANDATORY FIRST ACTION (POS-INT-009):** Read [AI_HANDOFF.md](AI_HANDOFF.md), then [SESSION_STATE.md](SESSION_STATE.md), then [docs/agent/SESSION_PROTOCOL.md](docs/agent/SESSION_PROTOCOL.md) and the newest committed session/PR checkpoint **before** implementation. At work START, DURING milestones and END/PAUSE, commit a unique session record following [SESSION_TEMPLATE.md](docs/agent/SESSION_TEMPLATE.md). Verify both repos' live GitHub truth; old snapshots do not authorize merges or financial operations. For Claude/Gemini/Copilot/Cursor there are short project-specific pointer files; tools without auto-loading must be given this file explicitly.


Before implementation, read README.md, PROJECT_CONTEXT.md, ARCHITECTURE.md, BUSINESS_RULES.md, API_CONTRACTS.md, IMPLEMENTATION_PLAN.md and PROJECT_STATUS.md. Verify live GitHub branch, PR and CI state.

## Approved architecture and compatibility rules (2026-11-15)
1. **Keep the current Java package and Maven groupId exactly `com.fac.pos`.** Do not rename to `com.aes.facpos` or change the initial Spring Boot entrypoint package.
2. Follow the other Java applications' **feature-first modular monolith** pattern. Each feature may have `controller/`, `dto/request/`, `dto/response/`, `entity/`, `repository/`, `service/`, `mapper/` as needed. Use `port/` and `adapter/` for complex payment/third-party integration boundaries. Do not scaffold empty folders.
3. **`kemallaydn/identity-login` is a shared, independent library. Do not modify, fork, retag, or publish new versions of that repository as part of FAC POS development.** Integrate its published `identity-login-spring-boot-starter` dependency in the FAC POS backend only after verifying API, security integration, credentials and Java 25 / Spring Boot 4.1.2 compatibility. The FAC POS pom.xml now declares version 1.0.0, with its integration checked on the self-hosted runner. Do not modify the shared repository.
4. Implement POS-specific identity mapping, actor/store/terminal authorization and configuration in FAC POS `identity/` and `security/` adapters, **without changing the shared library**. If unsupported, document a separate proposal; do not silently change the library.
5. Keep `kemallaydn/mobile-sales-new` read-only. Do not copy legacy secrets, signing keys, production binaries or sensitive sample records.

## Financial and engineering rules
6. Each implementation PR has a stable POS-BE-### or POS-INT-### task ID, relevant tests and an updated PROJECT_STATUS.md.
7. Label external contract assumptions OBSERVED, MOCK, PROPOSED or OPEN. A mock is not a real production contract.
8. Never recharge after uncertain payment status; reconcile provider state. Persist idempotency keys, state transitions and audits for all financial operations.
9. Enforce merchant/store/terminal authorization in service/data boundaries; no controller to repository direct access. Never persist PAN/CVV or log credentials/PII.
10. Service layer owns business rules and transaction boundaries. Controllers handle HTTP/validation only. Prefer immutable DTOs and constructor injection.
11. No microservices, Kafka, Redis or shared-library changes by default. Use established `com.aes` common libraries as dependencies only when compatibility is verified and needed.
12. Database migrations currently follow the FAC POS bootstrap decision: Flyway and Hibernate `ddl-auto=validate`. Changing DB migration strategy requires an explicit decision; other projects differ.
13. Coordinate contract changes with fac-pos-mobile. Maintain compatibility adapters until new endpoints are verified.
14. Run tests/CI before claiming success; record NOT RUN truthfully. No real payment in CI; production deployment and destructive migrations require approval.
15. After each meaningful PR update PROJECT_STATUS.md, including commit, test evidence, blockers and next task.

## POS-INT-008 | Mandatory new-agent cross-repo process

**Read [AI_HANDOFF.md](AI_HANDOFF.md) and [backend execution playbook](docs/POS_BACKEND_DELIVERY_PLAYBOOK.md) before changing features**, in addition to all required files above. Mobile owns the authoritative [AI issue/design/CI workflow](https://github.com/kemallaydn/fac-pos-mobile/blob/main/docs/AI_DELIVERY_WORKFLOW.md), [retail Design System plan](https://github.com/kemallaydn/fac-pos-mobile/blob/main/docs/design/RETAIL_POS_DESIGN_SYSTEM_PLAN.md), [feature-to-LEG playbook](https://github.com/kemallaydn/fac-pos-mobile/blob/main/docs/legacy-parity/LEGACY_FEATURE_EXECUTION_PLAYBOOK.md), and [mobile architecture plan](https://github.com/kemallaydn/fac-pos-mobile/blob/main/docs/architecture/MOBILE_ARCHITECTURE_EVOLUTION.md).

16. **Entire mission:** 145 atomic legacy behaviors map to correct backend/mobile features and separate test/device/provider acceptance. The 145-row matrix is the feature ledger. Issue -> small implementation PR(s) -> exact-head CI -> reviewed merge -> validated acceptance -> issue close. Do NOT open empty PRs or bulk close Issues. Use `Refs #N` for partial delivery.
17. **Market-first visual plan:** shared mobile components/tokens, reference phone/tablet Kasa and every empty/loading/denied/error/UNKNOWN/HOLD state first; backend supplies authoritative scoped contract and later approved price/stock/tax quote, NOT client guesses. Different retail layouts share domain policy.
18. **Architecture:** retain Java 25/Spring Boot 4.1.2, `com.fac.pos` feature-first modular monolith, tenant/store/terminal service-level authorization, Flyway/`ddl-auto=validate`. Mobile refactors AppShell/API client incrementally. No new shared library modification or speculative payment/provider endpoint.
19. **Safety and proof:** record source/CI vs real staging vs device/provider/fiscal sign-off separately. Existing source-only money/ratio helpers and legacy priority rules are **NOT** provider authorization. Financial flags and payment/terminal mutations stay closed until explicit certified authority; never duplicate-charge after an unknown provider response.
20. **Merge discipline:** verify live PR head SHA and every required completed SUCCESS workflow before squash merge. Up to 3–5 independent PRs may run in parallel, avoiding stacked conflicts; update project status and accurate legacy matrix/contract evidence in each meaningful delivery. If missing/queued/failing CI, DO NOT merge.
