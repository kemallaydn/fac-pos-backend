# FAC POS uygulama planı: Katalog, stok ve ölçü

[Uygulama planı dizini](../../../IMPLEMENTATION_PLAN.md) · [Güncel iş sırası](../EXECUTION_QUEUE.md) · [Karar dizini](../DECISION_INDEX.md)

Aşağıdaki tarihlenmiş bölümler orijinal plan metnini korur. Güncel scope/izin için karar dizini ve canlı issue/CI esas.

## LEG-034 B1.40 | Candidate atomic whole-basket settlement

- [x] V60 additive action and immutable exact evidence rules; shared unique request and batch namespace for RELEASE/FULFILL; preserve V59 data and release facade.
- [x] Dormant scoped JDBC full-basket settlement, no partial write on stale hold, exact action-bound replay; four PG16 integration tests and production boundary test authored.
- [ ] Exact current PR head Java25/PG16 CI SUCCESS before merge; local/device/provider NOT RUN.
- [ ] Independently authorized inventory feed, merchant-approved units/prices/VAT and PSP/fiscal reconciliation; UNKNOWN never triggers settlement or retry.


## LEG-034 B1.39 | Candidate basket scope and release race tests

- [x] Require exact V58 merchant/store scope before V59 release and receipt replay; preserve production denial.
- [x] Add real PostgreSQL16 foreign-scope and request replay/concurrency tests, including single-hold fulfillment racing whole-basket release.
- [ ] Exact PR HEAD full Java25/PG16 CI SUCCESS before merge; after merge verify main. Local/device/provider NOT RUN.
- [ ] Merchant-owned real stock authority, approved units/prices/VAT and processor reconciliation remain external release gates; never infer from synthetic balances.


## LEG-034 B1.38 | Candidate whole-basket explicit release

- [x] Source-only V59 RELEASE receipt and exact V57 per-line evidence; immutable PostgreSQL finality.
- [x] Dormant, non-Spring Java JDBC all-or-none RELEASE transaction for previously HELD untouched V58 basket; exact request replay, no payment/timeout API.
- [x] PG16 integration and production DML-denial tests authored.
- [ ] Exact PR HEAD Java25 + PostgreSQL16 Testcontainers CI SUCCESS, then squash merge and main CI recheck. Local Java/Postgres/Android/provider NOT RUN.
- [ ] Externally verified merchant opening stock, legal unit/currency/VAT/price, signed quote, PSP UNKNOWN reconciliation, device/fiscal acceptance. Production sale remains disabled.


## LEG-034 B1.37 | Multi-line candidate stock contention safety

- [x] Source/test-only V58 immutable batch and scoped line receipts, outcome/line-count/HELD-completeness trigger and default-denied production DB role.
- [x] Unregistered atomic PostgreSQL `InternalStockHoldCandidateBasketAdmission`: 1..16 unique product/unit candidate scopes per store, deterministic row lock ordering, single-transaction V56/V57 HELD per line, SAVEPOINT all-or-nothing rollback on insufficient line and persisted idempotent rejection, exact fingerprint replay or denial.
- [x] Java25 + real PG16 integration tests authored: inverted A/B two-cashier final-item contention, partial rollback, stale denial replay, cross-tenant/duplicate/invalid input, same request concurrent race, single-item overlap, DB immutable finality and production app DML denial.
- [ ] Create linked partial LEG-034 #104 PR, run **exact current PR HEAD** FAC POS Backend Verify full Java25/PostgreSQL16 Testcontainers, inspect/repair failures, squash only on complete SUCCESS, recheck new main CI. This is NOT live approved stock.
- [ ] Independently merchant-approved opening stock, active terminal scope, legal unit/tax/price, payment UNKNOWN reconciliation, signed quote, live ledger/correction, fiscal/PSP/TMS integration and Android acceptance (issues #104/#207/mobile #327 remain OPEN). Historic backend epic #178 was closed by owner; no reopening or false acceptance.


## POS-ARCH-003 B1.36 | Hold-scoped candidate settlement lifecycle

- [x] Design test-only V57 state per HELD receipt, immutable original vs remaining/released/fulfilled with SQL CHECK and trigger-based same-transaction opening, plus append-only unique settlement events.
- [x] Pure, unregistered PostgreSQL JDBC candidate `InternalStockHoldCandidateSettlement`: per-hold+scope+version CAS, RELEASE reserved only, FULFILL reserved+onHand, immutable request receipt, all-or-nothing rollback and exact replay. Real PG16 tests include final-atom concurrent RELEASE/FULFILL, changed request fingerprints, stale versions and wrong hold, corrupted aggregate rollback and production app denial.
- [ ] Reconcile against latest backend main (PR #262 includes fixes to V56 admission unique-index retry) and run exact new PR HEAD full Java25/PostgreSQL16 Testcontainers CI SUCCESS; squash only afterward. Current code has no approval for live stock.
- [ ] Independently approved merchant opening stock, SKU/unit authority and per-terminal rights; signed quote, refund/audit/outbox, per-cart sorted lock order, PSP/TMS/fiscal reconciliation and device staging. UNKNOWN payment never auto-releases stock. Blocked issues #178/#207/#327 stay OPEN.


## POS-ARCH-003 B1.35 | Prevent the last-item oversell race in PostgreSQL

- [x] Add dormant constrained V56 candidate balance + unique request/hold receipt rows, non-registered JDBC `InternalStockHoldCandidateAdmission` conditional atomic UPDATE under row lock, same-transaction receipt and exact idempotency-key fingerprint replay. Zero or foreign stock never authorizes a sale.
- [x] Write real PostgreSQL16/Testcontainers concurrency tests: two cashiers for last atom, twenty attempts for five, concurrent same key and restart, altered fingerprint, denied replay, foreign scope/DB constraints. Source-only; no Java synchronized or Redis-only fake guarantee.
- [ ] Exact PR HEAD complete Java25 + PostgreSQL16 CI SUCCESS and SHA-locked squash. Local tests/hardware NOT RUN.
- [ ] Merchant-approved opening stock and SKU/unit ownership, trusted actor/terminal rights, server-side quote and **durable per-hold release/fulfill/refund** with payment UNKNOWN reconciliation, deadlock-safe multi-item transaction, independent provider/fiscal staging. #207/#178/#327 remain OPEN. This candidate is NOT live stock authorization.


## POS-ARCH-003 B1.9c | V46 ratio canonicality at SQL boundary

- [x] Add immutable PostgreSQL16 bigint GCD CHECK by new Flyway V46; do not rewrite historical V45.
- [x] PostgreSQL integration tests for failed non-reduced direct inserts/updates and successful boundary inserts; production migrated-schema/no-insert checks.
- [ ] Exact PR-head Java25/PostgreSQL16 CI SUCCESS and SHA-locked merge.
- [ ] Real official unit authority, metrology evidence, legal approval #207 (external blocker): no price/stock/checkout activation.


## POS-ARCH-003 B1.9b | Unverified rational unit conversion candidates

- [x] Source-only V45 candidate table and exact ratio model, default/production disabled.
- [ ] Exact-head Java25/PostgreSQL16 CI + source integrity before merge.
- [ ] Official legal/issuer, whole-graph consistency and external approval remain blocked and must not enable financial use.


## POS-ARCH-003 B1.9a | INTERNAL merchant-wide unverified unit definition ledger (2026-12-02)

- [ ] [Backend scoped #212](https://github.com/kemallaydn/fac-pos-backend/issues/212): V44 `pos_internal_unit_definition_proposals` with merchant-scoped unique canonical unit code, explicit COUNT/MASS/VOLUME dimension, proposed 0..6 fractional precision, same-merchant origin store/member composite FKs, fixed PROPOSED_UNVERIFIED state and append-only audit. OWNER/MANAGER-only source-internal propose/read/list behind separate default-OFF and production forced-OFF flag; no HTTP/mobile, catalog product linkage, conversion or sale price. Unit/real PostgreSQL16 tests, production Flyway 44/runtime read-only gate; exact PR-head CI SUCCESS and SHA-locked squash. [Contract](../../../docs/POS_ARCH_003_B19A_INTERNAL_UNIT_PROPOSALS.md).
- [ ] B1.9b still requires independent business-approved exact conversion ratios and unit compatibility with products, quantities and scale rules. Do not infer EA/KG/G/L/mL mappings or turn proposal metadata into price/stock/checkout authority. Parent backend #178/mobile #327 and external real issuer/tax policy blocker #207 stay OPEN.


## POS-ARCH-003 B1.5 | Versioned HTTP product edit and disable (2026-12-02)

- [ ] [Scoped #187](https://github.com/kemallaydn/fac-pos-backend/issues/187): bearer JWT-only, default-OFF GET detail + PATCH description + POST disable, manager role, merchant/store scope, strict 6/4/3 fields, explicit version and 409 CAS, 404 inactive, no-store, OpenAPI and real Postgres/MockMvc negative tests; [contract](../../../docs/POS_ARCH_003_B15_VERSIONED_PRODUCT_ADMIN_API.md). Exact-head full Java25/PostgreSQL CI + SHA-locked squash before close. Parent backend #178 remains open for price/stock/hybrid/provider.
- [ ] Mobile M3 independent scoped issue after backend #187 green: versioned edit/disable with confirmation, stale response cancellation, uncertain outcome no retry, physical device acceptance separate. M1/M2 current create/list responses must not change.


## POS-ARCH-003 B1.4 | Versioned INTERNAL product metadata service (2026-12-02)

- [ ] [Scoped #185](https://github.com/kemallaydn/fac-pos-backend/issues/185): owner/manager tenant-scoped description update and no-reactivation soft disable, expected JPA row_version CAS, auditing, reserved SKU/barkod after disable; Java unit and actual Postgres concurrency/rollback tests. [Design and gate](../../../docs/POS_ARCH_003_B14_INTERNAL_PRODUCT_MUTATIONS.md). Exact PR HEAD Java25/Postgres CI then clean SHA-locked merge; #178 stays OPEN.
- [ ] B1.5 separately scoped restricted REST editing with explicit expected version, full HTTP security/contract tests, mobile companion; preserve B1.2 create/B1.3 list decoder compatibility. Pricing/stock and approved units require separate B1 tasks and provider authority.


## POS-ARCH-003 B1.3 | Bounded merchant product identity list (2026-12-01)

- [ ] [Scoped #183](https://github.com/kemallaydn/fac-pos-backend/issues/183): default-OFF OWNER/MANAGER GET internal products, verified identity/merchant/store `MANAGE_CATALOG`, deterministic paged Slice and full exact sorted barcodes, no-store/200, invalid/foreign/disabled denial and real JWT/PostgreSQL regressions. [Scope and contract](../../../docs/POS_ARCH_003_B13_INTERNAL_PRODUCT_LIST.md). Requires full same HEAD Java25/Postgres CI and no-conflict squash.
- [ ] B1.4 product description editing/soft-disable & optimistic concurrency, active store governance, audit; then B1 future category/approved units/pricebooks and stock ledger. Parent #178 and mobile #327 remain OPEN.


## POS-ARCH-003 B1.2 | Owner/manager internal product HTTP creation (2026-12-01)

- [ ] [Scoped #181](https://github.com/kemallaydn/fac-pos-backend/issues/181): default-OFF POST registered product `id, merchantId, SKU, description, barcode`, strict unpriced JSON, verified identity+MANAGE_CATALOG tenant role, no-store/201 and 400/401/403/409, Spring security and OpenAPI source contract; negative Mockito/JUnit and real PostgreSQL/MockMvc. [Source boundary](../../../docs/POS_ARCH_003_B12_INTERNAL_CATALOG_ADMIN_API.md). Parent [#178](https://github.com/kemallaydn/fac-pos-backend/issues/178) remains OPEN for category, inventory, approved units/pricing and external/hybrid routing.


## POS-ARCH-003 B1.1 | INTERNAL product/barcode master (2026-12-01)

- [ ] [Issue #179](https://github.com/kemallaydn/fac-pos-backend/issues/179): Flyway V36 merchant-constrained product+barcode, exact string identity, owner/manager-only default-OFF registration, read permission, audit and negative Java25/PostgreSQL tests. Source-only, no endpoints or financial scope. [Detail](../../../docs/POS_ARCH_003_B11_INTERNAL_CATALOG_IDENTITY_MASTER.md). Keep full B1+ [#178](https://github.com/kemallaydn/fac-pos-backend/issues/178) open.


## POS-CAT-009 | Unit-labelled mathematical conservation (2026-12-01)

- [ ] [Issue #174](https://github.com/kemallaydn/fac-pos-backend/issues/174): preserve exact proposed rational quantity conservation without allowing cross-unit allocations; canonical opaque unit tags from explicit caller input only, JUnit negative matrix. Source-only; exact PR HEAD Java25/PostgreSQL CI before merge. PMS canonical unit and factor semantics, stock/quote/refund/fiscal/provider/device evidence remain separately OPEN under #161 and #159.


## POS-CAT-002 safe catalog identity parity (2026-11-28)

- [ ] [Issue #151](https://github.com/kemallaydn/fac-pos-backend/issues/151): tighten legacy PMS `FOUND` identity so all fields meet the existing Mobile API decoder; exact-head Java 25 and PostgreSQL CI required. No real PMS category/price/stock API, bank terminal or financial release. LEG-011 broader source-provider parity remains OPEN.


## POS-CAT-001 (LEG-018 incremental catalog parity, 2026-11-28)

- [ ] [Issue #149](https://github.com/kemallaydn/fac-pos-backend/issues/149) pure list projection shipped in feature branch; exact-head Java 25/PostgreSQL CI required. Legacy `getProductList` provider contract, scoped category list, real PMS responses and UI remain separate LEG-018 acceptance. No production catalog/list endpoint or price authority introduced.
