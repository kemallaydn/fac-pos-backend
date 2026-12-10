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

## POS-ARCH-003 | Real INTERNAL extra barcode administration

- [x] Add versioned OWNER/MANAGER `POST /api/v1/internal-catalog/products/{productId}/barcodes` using already-existing merchant-scoped barcode uniqueness, active product and JPA CAS, opaque audit and transaction rollback. Keep old SKU/aliases immutable, production flag OFF, no financial side effects.
- [x] Update strict OpenAPI and bearer-only CSRF/route allowlist. Add Java unit + real JWT/MockMvc/PostgreSQL16 tests for valid alias, duplicate/retired alias, stale version, wrong tenant/role and malformed request. See [contract](docs/POS_ARCH_003_INTERNAL_BARCODE_ALIAS_WRITE.md).
- [ ] Exact PR-head full Java25 + PostgreSQL16 Testcontainers CI and SHA-locked squash; local tests NOT RUN.
- [ ] Mobile companion explicit alias entry, non-retry on unknown outcome, and product-list refresh after response; default-OFF remains.
- [ ] Real stock balance and approved currency/KDV/price/quote/payment/fiscal rules need independent authorization (#207). No automatic checkout from barcode identity.

## POS-ARCH-003 B1.35 | Prevent the last-item oversell race in PostgreSQL

- [x] Add dormant constrained V56 candidate balance + unique request/hold receipt rows, non-registered JDBC `InternalStockHoldCandidateAdmission` conditional atomic UPDATE under row lock, same-transaction receipt and exact idempotency-key fingerprint replay. Zero or foreign stock never authorizes a sale.
- [x] Write real PostgreSQL16/Testcontainers concurrency tests: two cashiers for last atom, twenty attempts for five, concurrent same key and restart, altered fingerprint, denied replay, foreign scope/DB constraints. Source-only; no Java synchronized or Redis-only fake guarantee.
- [ ] Exact PR HEAD complete Java25 + PostgreSQL16 CI SUCCESS and SHA-locked squash. Local tests/hardware NOT RUN.
- [ ] Merchant-approved opening stock and SKU/unit ownership, trusted actor/terminal rights, server-side quote and **durable per-hold release/fulfill/refund** with payment UNKNOWN reconciliation, deadlock-safe multi-item transaction, independent provider/fiscal staging. #207/#178/#327 remain OPEN. This candidate is NOT live stock authorization.

## POS-PRICE-008 | Digest-bound quote ordinal allocation candidate (2026-12-09)

- [x] Add pure proposed one-to-many `DraftQuoteLineAllocationWitness`, linking immutable quote digest/draft version, original draft-row index, each distinct quote-row ordinal and exact integer count. No active routes, database write, quantity conversion, financial state or quote issuance.
- [x] Add adversarial synthetic JUnit for exact quantity conservation, mixed price/VAT/evidence on one barcode, wrong source identity, repeated/missing/out-of-range ordinals, wrong scope/digest/draft version and no source mutation; document in [POS-PRICE-008](docs/POS_PRICE_008_DRAFT_QUOTE_LINE_WITNESS.md). These check implementation code, not verified vendor behavior.
- [ ] Same exact PR HEAD full Java25/PostgreSQL16/Testcontainers CI SUCCESS then SHA-locked squash merge; local tests and native staging NOT RUN at authoring.
- [ ] Official source/issuer and legally competent price/tax/unit authorization; inventory reservations, split allocation business rules, signed quote, refund ordinal/replay policy, PSP/TMS/fiscal/hardware staging. #159 / #207 / #178 and LEG-033/034/035/036 remain OPEN; **DO NOT wire the proposed witness into `SaleQuoteArchive.store` or payment.**

## LEG-143 | HTTP request ID (source-only partial)

- [x] New server-owned UUIDv4 response header and request MDC with exception-safe restore/cleanup; ignore inbound IDs.
- [x] Unit tests for spoof/401/exception/thread cleanup and Spring MVC 200/401 integration tests.
- [ ] Exact-current-head Java25/PostgreSQL16 full CI and SHA-locked merge.
- [ ] Independently approved PSP/TMS/receipt correlation, security/retention policy, physical device tests and staging (issue #146 OPEN).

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

- [ ] [Backend scoped #212](https://github.com/kemallaydn/fac-pos-backend/issues/212): V44 `pos_internal_unit_definition_proposals` with merchant-scoped unique canonical unit code, explicit COUNT/MASS/VOLUME dimension, proposed 0..6 fractional precision, same-merchant origin store/member composite FKs, fixed PROPOSED_UNVERIFIED state and append-only audit. OWNER/MANAGER-only source-internal propose/read/list behind separate default-OFF and production forced-OFF flag; no HTTP/mobile, catalog product linkage, conversion or sale price. Unit/real PostgreSQL16 tests, production Flyway 44/runtime read-only gate; exact PR-head CI SUCCESS and SHA-locked squash. [Contract](docs/POS_ARCH_003_B19A_INTERNAL_UNIT_PROPOSALS.md).
- [ ] B1.9b still requires independent business-approved exact conversion ratios and unit compatibility with products, quantities and scale rules. Do not infer EA/KG/G/L/mL mappings or turn proposal metadata into price/stock/checkout authority. Parent backend #178/mobile #327 and external real issuer/tax policy blocker #207 stay OPEN.

## POS-ARCH-003 B1.8e.2d | V43 exact V38 proposal↔V39 claim version boundary (2026-12-02)

- [ ] [Scoped backend #210](https://github.com/kemallaydn/fac-pos-backend/issues/210): Flyway V43 adds a scoped V38 proposal `(merchant_id,store_id,id,draft_version)` UNIQUE and **validated** V39 FK on `(merchant_id,store_id,proposal_id,draft_version)`; no historical data rewrite. Prevent forged claim version and retroactive historical version rewrite while allowing mutable V37 draft CAS revisions. Real PostgreSQL16 tests and production migration max 43 / validated FK, existing audit and BLOCKED unchanged. [Contract](docs/POS_ARCH_003_B18E2D_V43_PROPOSAL_EVIDENCE_VERSION.md). Exact PR-head full Java25/PostgreSQL CI SUCCESS and SHA-locked squash before closing #210.
- [ ] Independently verified real issuer key/legally competent policy approvals still external [#207](https://github.com/kemallaydn/fac-pos-backend/issues/207) and main backend epic #178/mobile epic #327 remain OPEN. No approved price/stock/quote, production feature switch or Kasa payment.

## POS-ARCH-003 B1.8e.2c | PostgreSQL V42 exact evidence identity FKs (2026-12-02)

- [ ] [Scoped #208](https://github.com/kemallaydn/fac-pos-backend/issues/208): Flyway V42 **validated** V39-to-V40/V41 composite foreign keys on repeated merchant/store/claim/fingerprint/submitter and (V41) draft version; no data repair, approval or policy status transition. Two extra parent UNIQUE keys permit exact FK references. Real PostgreSQL16 tests reject direct SQL forged metadata and retroactive V39 source mutation; legitimate owner/submission services still work, readiness stays BLOCKED. Prod migration gate raises version 41 -> 42 and confirms both FKs convalidated, restricted app role still no INSERT. [Contract](docs/POS_ARCH_003_B18E2C_V42_EXACT_CLAIM_IDENTITY.md). Full exact PR-head Java25/PostgreSQL16 CI required before SHA-locked merge.
- [ ] Separately verified external issuer key provenance and legal tax/merchant price approval remain open under [#207](https://github.com/kemallaydn/fac-pos-backend/issues/207), backend #178/mobile #327. Existing V39 SUBMITTED_UNVERIFIED, V40 INTEGRITY_ONLY, V41 STORED_UNVERIFIED unchanged. No Kasa/quote/stock/payment or production activation.

## POS-ARCH-003 B1.8e.2b | Deny-by-default issuer candidate key policy (2026-12-02)

- [ ] [Scoped backend #205](https://github.com/kemallaydn/fac-pos-backend/issues/205), partial issuer trust #203: immutable source-only `IssuerKeyCandidatePolicy` using operator-installed Ed25519 public key candidates, exact merchant/category authorization, not-before/until + revocation checks and trusted V39/V41 snapshot matching of store/claim/version/digest before detached cryptographic verification. No request key, no service route, no Flyway; positive is `SIGNATURE_VALID_POLICY_UNVERIFIED` only. [Contract](docs/POS_ARCH_003_B18E2B_ISSUER_CANDIDATE_POLICY.md). Exact Java25/Postgres CI required before scoped PR merge.
- [ ] Actual official source/issuer provenance, vetted key distribution/updates and signoff, active protected trust-anchor store, revocation event feed, legal approvals and price activation are NOT implemented. Main issue #203/backend #178/mobile #327 remain OPEN; B1.8b price readiness always BLOCKED.

## POS-ARCH-003 B1.8e.2a | Detached Ed25519 unverified signature envelope (2026-12-02)

- [ ] Partial [backend #203](https://github.com/kemallaydn/fac-pos-backend/issues/203): pure Java25, immutable length-prefixed issuer signature message for merchant/store/claim/draft version/category/SHA-256/key ID/time, pinned-key Ed25519 mathematical check with explicit `SIGNATURE_VALID_POLICY_UNVERIFIED` result. Tests for domain replay, scope mismatch, tampered digest, key/algorithm/time mismatch. **No official issuer key registry, verified authority or pricing permission.** [Contract](docs/POS_ARCH_003_B18E2A_DETACHED_SIGNATURE_BOUNDARY.md); full exact PR-head CI and SHA-locked squash before scoped PR merge.
- [ ] Source key provenance/attestation, revocation, V41 bytes and real issuer key binding, independent legal/merchant policy review remain open as B1.8e.2b+ under #203. B1.8b BLOCKED and backend epic #178/mobile epic #327 remain OPEN.

## POS-ARCH-003 B1.8e.1 | Internal encrypted evidence vault (2026-12-02)

- [ ] [Backend #201](https://github.com/kemallaydn/fac-pos-backend/issues/201): Flyway V41 one-per-claim append-only AES-256-GCM ciphertext with scoped tenant/store claim FK, random nonce, max 2MiB, versioned independent base64 key, AAD scope binding and claim hash verification, submitter-only store and different OWNER-only server-side V40 integrity review. Default/production OFF, no HTTP/mobile. Tests: JVM cryptography/permissions and real PostgreSQL16, production migrator only, exact PR-head CI before merge. [Contract](docs/POS_ARCH_003_B18E1_ENCRYPTED_EVIDENCE_VAULT.md).
- [ ] Independently authenticated real source/issuer, document security controls, legal tax/merchant approvals, pricebook, quote and stock remain B1.8e.2+ and backend #178 / mobile #327 remain OPEN.

## POS-ARCH-003 B1.8d | Independent OWNER-only SHA-256 integrity findings (2026-12-02)

- [ ] [Backend #199](https://github.com/kemallaydn/fac-pos-backend/issues/199): V40 append-only `INTEGRITY_ONLY` byte-consistency findings over V39 `SUBMITTED_UNVERIFIED` claims; only separately authenticated active store OWNER different from submitter; fixed max 2 MiB transient bytes and server-computed SHA-256 (never stored), outcomes MATCHED_UNVERIFIED/MISMATCH with DB consistency, duplicate, composite scoped FK and audit. Separate default-OFF source-only service; explicit prod OFF and migrator/app DB role boundary. [Contract](docs/POS_ARCH_003_B18D_POLICY_INTEGRITY_FINDINGS.md). Unit + real PostgreSQL16 tests required, exact-head Java25 CI before SHA-locked merge.
- [ ] A digest match proves **bytes match only**, not original document issuer, trust, legal/tax correctness, verified policy, approved unit/currency or effective sellable price. No change to B1.8b BLOCKED, mobile, checkout, stock or payment. Backend epic #178/mobile #327 OPEN; secure intake/issuer validation and independent policy approval remain B1.8e+.

## POS-ARCH-003 B1.8c | Append-only unverified policy fingerprint submissions (2026-12-02)

- [ ] [Backend #197](https://github.com/kemallaydn/fac-pos-backend/issues/197): Flyway V39 composite scoped immutable `SUBMITTED_UNVERIFIED` policy claim ledger for CURRENCY/UNIT/TAX/ROUNDING/VALIDITY, source-only separately default OFF service and production OFF, OWNER/MANAGER MANAGE_CATALOG, exact V38 review/V37 draft match, trusted user audit and PostgreSQL transaction rollback, no raw evidence or automatically trusted sources. [Contract](docs/POS_ARCH_003_B18C_POLICY_EVIDENCE_CLAIMS.md); unit and PostgreSQL16 CI before SHA-locked merge.
- [ ] Real evidence receipt/issuer signature verification, independent audit/approval separation, legally approved tax/currency/unit/validity and signed quote/publication remain B1.8d+ and external authority dependencies. Even with all five claims, B1.8b readiness remains BLOCKED; backend #178/mobile #327 stay OPEN.

## POS-ARCH-003 B1.8b | Administrative BLOCKED review readiness (2026-12-02)

- [ ] [Backend #195](https://github.com/kemallaydn/fac-pos-backend/issues/195): default-OFF GET-only OWNER/MANAGER review diagnostic, signed JWT and strict scope, current V38 PROPOSED snapshot vs V37 active DRAFT version/amount/currency/scale, proposed window check; always BLOCKED with independently missing currency/unit/tax/rounding/validity approvals. No amount, tax, quote, publish or source inference. [Contract](docs/POS_ARCH_003_B18B_REVIEW_READINESS.md), real JWT/PostgreSQL16 tests, OpenAPI and default-OFF/production gates. Same PR-head Java25/PostgreSQL CI and SHA-locked merge before closing.
- [ ] Real merchant-approved price publication, legal tax policy, verified unit master and sale quote authority remain separate B1.8c+ work; backend epic #178/mobile #327 OPEN.

## POS-ARCH-003 B1.8a | Immutable UNAPPROVED price review proposal (2026-12-02)

- [ ] [Backend #193](https://github.com/kemallaydn/fac-pos-backend/issues/193): Flyway V38 scoped immutable `PROPOSED` review snapshot linked to V37 draft and version, separately default-OFF source-only service, explicit **proposed** unit/tax/rounding/validity metadata, active OWNER/MANAGER authorization, audit rollback, unit + real PostgreSQL integration and production migrator role test; [contract](docs/POS_ARCH_003_B18A_PRICE_REVIEW_PROPOSALS.md). Exact-head Java25/Postgres CI before SHA-locked merge.
- [ ] B1.8b+ requires separately approved merchant currency, product/unit mapping, legal tax/rounding and price policy before creating any published/current effective price, checkout price read, quote or stock reservation. Backend #178/mobile #327 remain OPEN; no mobile API changes or production flag.

## POS-ARCH-003 B1.7 | Admin HTTP for unapproved DRAFT only (2026-12-02)

- [ ] [Backend issue #191](https://github.com/kemallaydn/fac-pos-backend/issues/191): guarded default-OFF create/read/revise price draft, owner/manager trusted JWT, strict canonical decimal STRING 64-bit amount/version and CAS, safe 201/200 no-store, 400/401/403/404/409, OpenAPI and real JWT/Postgres/CSRF/default-off tests; [contract](docs/POS_ARCH_003_B17_PRICE_DRAFT_ADMIN_HTTP.md). Exact PR HEAD Java25/Postgres SUCCESS + SHA-locked merge needed before close.
- [ ] Mobile M4 separate owner-manager draft form only after backend success (not cashier display).
- [ ] B1.8+: approved POS currency/tax/rounding/units/current price versions, signed quote authority, internal store inventory ledger, hardware and payment staging. EXTERNAL ERP/HYBRID source policy is withdrawn.

## POS-ARCH-003 B1.6 | Default-OFF store price DRAFT master (2026-12-02)

- [ ] [Backend #189](https://github.com/kemallaydn/fac-pos-backend/issues/189): Flyway V37 tenant-scoped draft amount row, versioned CAS + audit, source-only authorized OWNER/MANAGER service, no HTTP/sale authority, PostgreSQL constraint/rollback tests. [Contract and gate](docs/POS_ARCH_003_B16_STORE_PRICE_DRAFTS.md). Exact PR HEAD full Java25/PostgreSQL workflow then SHA-locked merge; backend epic #178 stays OPEN.
- [ ] B1.7 separate admin draft REST (non-sellable), then approved currency/tax/rounding/units/effective price publication and quote/stock gates B1.8+. Keep mobile #327 OPEN, external PMS optional only when sanctioned contracts are available.

## POS-ARCH-003 B1.5 | Versioned HTTP product edit and disable (2026-12-02)

- [ ] [Scoped #187](https://github.com/kemallaydn/fac-pos-backend/issues/187): bearer JWT-only, default-OFF GET detail + PATCH description + POST disable, manager role, merchant/store scope, strict 6/4/3 fields, explicit version and 409 CAS, 404 inactive, no-store, OpenAPI and real Postgres/MockMvc negative tests; [contract](docs/POS_ARCH_003_B15_VERSIONED_PRODUCT_ADMIN_API.md). Exact-head full Java25/PostgreSQL CI + SHA-locked squash before close. Parent backend #178 remains open for price/stock/hybrid/provider.
- [ ] Mobile M3 independent scoped issue after backend #187 green: versioned edit/disable with confirmation, stale response cancellation, uncertain outcome no retry, physical device acceptance separate. M1/M2 current create/list responses must not change.

## POS-ARCH-003 B1.4 | Versioned INTERNAL product metadata service (2026-12-02)

- [ ] [Scoped #185](https://github.com/kemallaydn/fac-pos-backend/issues/185): owner/manager tenant-scoped description update and no-reactivation soft disable, expected JPA row_version CAS, auditing, reserved SKU/barkod after disable; Java unit and actual Postgres concurrency/rollback tests. [Design and gate](docs/POS_ARCH_003_B14_INTERNAL_PRODUCT_MUTATIONS.md). Exact PR HEAD Java25/Postgres CI then clean SHA-locked merge; #178 stays OPEN.
- [ ] B1.5 separately scoped restricted REST editing with explicit expected version, full HTTP security/contract tests, mobile companion; preserve B1.2 create/B1.3 list decoder compatibility. Pricing/stock and approved units require separate B1 tasks and provider authority.

## POS-ARCH-003 B1.3 | Bounded merchant product identity list (2026-12-01)

- [ ] [Scoped #183](https://github.com/kemallaydn/fac-pos-backend/issues/183): default-OFF OWNER/MANAGER GET internal products, verified identity/merchant/store `MANAGE_CATALOG`, deterministic paged Slice and full exact sorted barcodes, no-store/200, invalid/foreign/disabled denial and real JWT/PostgreSQL regressions. [Scope and contract](docs/POS_ARCH_003_B13_INTERNAL_PRODUCT_LIST.md). Requires full same HEAD Java25/Postgres CI and no-conflict squash.
- [ ] B1.4 product description editing/soft-disable & optimistic concurrency, active store governance, audit; then B1 future category/approved units/pricebooks and stock ledger. Parent #178 and mobile #327 remain OPEN.

## POS-ARCH-003 B1.2 | Owner/manager internal product HTTP creation (2026-12-01)

- [ ] [Scoped #181](https://github.com/kemallaydn/fac-pos-backend/issues/181): default-OFF POST registered product `id, merchantId, SKU, description, barcode`, strict unpriced JSON, verified identity+MANAGE_CATALOG tenant role, no-store/201 and 400/401/403/409, Spring security and OpenAPI source contract; negative Mockito/JUnit and real PostgreSQL/MockMvc. [Source boundary](docs/POS_ARCH_003_B12_INTERNAL_CATALOG_ADMIN_API.md). Parent [#178](https://github.com/kemallaydn/fac-pos-backend/issues/178) remains OPEN for category, inventory, approved units/pricing and external/hybrid routing.

## POS-ARCH-003 B1.1 | INTERNAL product/barcode master (2026-12-01)

- [ ] [Issue #179](https://github.com/kemallaydn/fac-pos-backend/issues/179): Flyway V36 merchant-constrained product+barcode, exact string identity, owner/manager-only default-OFF registration, read permission, audit and negative Java25/PostgreSQL tests. Source-only, no endpoints or financial scope. [Detail](docs/POS_ARCH_003_B11_INTERNAL_CATALOG_IDENTITY_MASTER.md). Keep full B1+ [#178](https://github.com/kemallaydn/fac-pos-backend/issues/178) open.

## POS-ARCH-003 | Internal POS roadmap; ERP source switching WITHDRAWN (2026-12-05)

The user corrected the wrong conversation context. EXTERNAL ERP, HYBRID source policy, backend B3/B4/B5 sourcing and source activation are **removed** from this product plan. Backend #178 and mobile #327 are historical issue references requiring independent triage; they are not permission to revive the withdrawn ERP implementation.

- [ ] Internal POS product/barcode/category, canonical unit, price book, tax and stock ledger with reviewed contract and authorization.
- [ ] Independent approved internal quote and stock reservation/commit/reversal with exact quantity, VAT, idempotency and audit.
- [ ] Real cashier, scanner, scale, TMS/PSP/fiscal staging and operator acceptance before live priced checkout.

## POS-CAT-009 | Unit-labelled mathematical conservation (2026-12-01)

- [ ] [Issue #174](https://github.com/kemallaydn/fac-pos-backend/issues/174): preserve exact proposed rational quantity conservation without allowing cross-unit allocations; canonical opaque unit tags from explicit caller input only, JUnit negative matrix. Source-only; exact PR HEAD Java25/PostgreSQL CI before merge. PMS canonical unit and factor semantics, stock/quote/refund/fiscal/provider/device evidence remain separately OPEN under #161 and #159.

## POS-PRICE-006 draft-to-quote quantity conservation (2026-11-28)

- [ ] [Issue #162](https://github.com/kemallaydn/fac-pos-backend/issues/162) pure proposed exact identity quantity conservation for 1:N distinct priced quote lines, backed by JUnit and [constraints](docs/POS_PRICE_006_QUANTITY_CONSERVATION.md). Full exact-head Java25/PostgreSQL CI before merge. Never relax `SaleQuoteArchive.store` or expose issuer without approved PMS stock/price/discount/tax/lot allocation and durable device acceptance; #159 remains OPEN.

## POS-PRICE-003 canonical minor-unit formatting (2026-11-28)

- [ ] [Issue #157](https://github.com/kemallaydn/fac-pos-backend/issues/157) pure exact integer-to-decimal display conversion with explicit currency scale, 0–3 digits and roundtrip tests; dependency #156 merged following full CI; now targets `main` and requires separate exact-head Java 25/PostgreSQL CI before merge. Source distinction: old JS floating conversions are not price authority. LEG-033/034/035/036 still OPEN; no payment readiness claimed.

## POS-PRICE-002 canonical decimal to minor units (2026-11-28)

- [ ] [Issue #155](https://github.com/kemallaydn/fac-pos-backend/issues/155): pure exact decimal-text conversion with explicit currency/minor-digit policy and fail-closed input validation. Tests and [contract](docs/POS_PRICE_002_EXACT_MINOR_UNIT_BOUNDARY.md) in implementation PR; exact-head Java 25/PostgreSQL CI required. `LEG-033/034/035/036` provider, authoritative price/stock/tax and signed quote gates remain OPEN. No payment or fiscal enablement.

## POS-PRICE-001 line identity distinct from barcode (2026-11-28)

- [ ] [Issue #153](https://github.com/kemallaydn/fac-pos-backend/issues/153): preserve legitimate same-barcode quote rows as separate price/tax/refund line instances, expose quote digest + ordinal line references. First source assumption (Home catalog `uniqBy`) was disproven for sale lines by ItemRefundLedger CI; tests now protect the intended refund model rather than suppressing it. Full exact-head Java 25/PostgreSQL CI still required. LEG-033/034/035/036 remain OPEN; no financial activation.

## POS-CAT-002 safe catalog identity parity (2026-11-28)

- [ ] [Issue #151](https://github.com/kemallaydn/fac-pos-backend/issues/151): tighten legacy PMS `FOUND` identity so all fields meet the existing Mobile API decoder; exact-head Java 25 and PostgreSQL CI required. No real PMS category/price/stock API, bank terminal or financial release. LEG-011 broader source-provider parity remains OPEN.

## POS-CAT-001 (LEG-018 incremental catalog parity, 2026-11-28)

- [ ] [Issue #149](https://github.com/kemallaydn/fac-pos-backend/issues/149) pure list projection shipped in feature branch; exact-head Java 25/PostgreSQL CI required. Legacy `getProductList` provider contract, scoped category list, real PMS responses and UI remain separate LEG-018 acceptance. No production catalog/list endpoint or price authority introduced.

# FAC POS Backend implementation plan

## Verified integration checkpoint (2026-11-28)

- [x] **POS-INT-007 cross-repo coordination snapshot:** backend pre-docs `main` `1ccf4cca19dfab5dc43220e330cab721bf971129`, [exact-main Verify 46138347504](https://github.com/kemallaydn/fac-pos-backend/actions/runs/46138347504) **SUCCESS**; mobile pre-docs `main` `06f75bf8402000f73fe3b1eb104466a08926967f`, [source 46152065517](https://github.com/kemallaydn/fac-pos-mobile/actions/runs/46152065517) and [JS/HTTPS 46152065497](https://github.com/kemallaydn/fac-pos-mobile/actions/runs/46152065497) **SUCCESS**. Both repos had **zero open PRs before docs synchronization**. Documentation-only, not production approval.
- [x] **POS-INT-006 / POS-BE-063:** backend [#88](https://github.com/kemallaydn/fac-pos-backend/pull/88) and documentation [#89](https://github.com/kemallaydn/fac-pos-backend/pull/89) merged. Inclusive 453-test Java25/PostgreSQL source baseline verified on `02bdde23ac9588db4f9744fb5c833de6282e535b` in [run 45787548525](https://github.com/kemallaydn/fac-pos-backend/actions/runs/45787548525). Current backend main has a separately **successful workflow**, but don't transfer the old test count to that run without inspecting its job evidence.
- [x] **Mobile integration dependencies:** #63 HTTPS SAMPLE contract, #66 release guard, #69 read-only day-close and #70 Android instrumentation source merged; #64/#65 replaced and closed unmerged. Strict TLS sample tests pass. Source code integration is not provider/financial/staging validation.

## Still-open acceptance and authorization

- [ ] Publish and verify approved live staging endpoints/CA chains and run end-to-end authenticated backend/mobile interactions with scoped provisioned identities.
- [ ] Run isolated Android emulator process-death tests and physical POS device/vendor/printer/scanner acceptance.
- [ ] Independently approve provider SDK, PSP/banking/fiscal evidence, financial decision admission, reauthentication and case/financial release, before any real payment or production release.

## Earlier backend module tasks (historical authoring state or separate acceptance requirements)

The task notes below retain original authoring context, including old `CI pending` snapshots. The verified main checkpoint above supersedes those snapshots; it does **not** complete production or external certification gates.

- [ ] POS-BE-062: Internal dual-session admission and revocation recheck staged; active-session verifier implemented using published v1.0.0 ports; independent token verifier implemented; safe orchestration and atomic decision integration remain OPEN. No public decision endpoint or release. CI pending.

- [ ] POS-BE-061: Default-off OWNER HOLD request submission with durable idempotency, no-store receipt and exact scoped evidence. Prepared on POS-BE-060 branch; CI, grant review and mobile durable submission pending. Actual decision endpoint and independent reauthentication remain OPEN.

- [ ] POS-BE-060: Read-only review request and decision history page and exact request status GET, exact scope and OWNER authorization. Prepared branch only; open PR after existing CI backlog clears. Mobile integration and exact-head CI remain OPEN.

- [ ] POS-BE-059: V35 exclusive immutable HOLD acknowledgment/rejection with dual control, expiry, evidence freshness and audit. CI pending. Public decision admission and actual financial resolution remain OPEN.

- [ ] POS-BE-058: V34 immutable exact-evidence HOLD review request journal, expiry and audit; CI pending. Independent reviewer decision and authenticated request API remain OPEN.

- [ ] POS-BE-057: Read-only OWNER scoped HOLD observation history, bounded pages and contract tests. CI and mobile integration pending; actual resolution remains OPEN.

- [ ] POS-BE-056: V33 HOLD-only evidence review journal and independent verifier port; exact-head CI, real provider protocol, evidence retention and final resolution policy remain OPEN.

- [ ] POS-BE-055: Proposed internal dual-control review admission with exact case/sale scope and fresh role checks. CI pending; independent evidence admission, atomic decision/audit and actual resolution remain OPEN.

- [ ] POS-BE-054: Exact sale-to-open-case read-only handoff, contract and regression tests; CI/mobile integration pending. Real case resolution and independent provider evidence remain OPEN.

- [ ] POS-BE-053: Scoped sale recovery metadata GET, CI and approved staging/mobile binding pending.

- [ ] POS-BE-052: Read-only durable financial request history discovery; CI and mobile staging pending.

- [ ] POS-BE-051: Local financial decision status GET; CI and mobile explicit recovery pending.

- [ ] POS-BE-050: Detail and separately gated rejection, immutable exclusive decision, audit; CI, mobile and public approval admission OPEN.


- [ ] POS-BE-049: V31 review previews, pending OWNER-only GET and approval recheck; CI and mobile read-only panel pending.


- [ ] POS-BE-048: V30 two-person financial action request/approval, exact command and atomic audit; CI, approved RBAC, identity/session recheck and enabled integration OPEN.


- [ ] POS-BE-047: Local cancellation marker and conservative VOID/refund classification; CI, actual provider entitlement/settlement contract, authorization and reporting status OPEN.


- [ ] POS-BE-046: Compatible separate refund-aware report GET, scoped single snapshot, OpenAPI and tests; CI/mobile/E2E pending.


- [ ] POS-BE-045: Internal refund-aware day cohort projection from same durable snapshot. CI, compatible versioned reporting API/mobile and fiscal/settlement policy OPEN.


- [ ] POS-BE-044: V28 confirmed item refund followup obligations, scoped exact replay. CI, stock inspection/receipt policy and fiscal correction authority OPEN.


- [ ] POS-BE-043: V27 unified item-aware refund journal and immutable allocation replay. CI, approved tax policy, multi-tender and external authority OPEN.


- [ ] POS-BE-042: PROPOSED item-aware refund calculation, quantity capacity and original rounded tax conservation. CI and atomic integration with V26 refund journal OPEN.


- [ ] POS-BE-041: V26 scoped immutable refund event/review journal, serialized replay and capacity. CI, independent evidence/authority, review resolution and fiscal/stock/report policy OPEN.


- [ ] POS-BE-040: PROPOSED per-original-tender refund capacity model; exact-head CI, durable authorization/reconciliation and fiscal/item/void policy OPEN.


- [ ] POS-BE-039: Gated scoped day report GET and lossless decimal contract. CI, enabled staging authorization/E2E, scalable projection and mobile integration OPEN.


- [ ] POS-BE-038: Strict canonical quote archive decoder and bounded DB snapshot reader. CI, production read-only projection, authorized endpoint and provider evidence OPEN.


- [ ] POS-BE-037: PROPOSED scoped day cohort summary; CI, consistent DB projection, authorized reporting API and provider reconciliation OPEN.


- [ ] POS-BE-036: V25 durable sale sync intent, completion and UNKNOWN reconciliation; CI and authorized transport/evidence OPEN.


- [ ] POS-BE-035: V24 fiscal receipt intent and UNKNOWN reconciliation, CI and approved fiscal issuer contract OPEN.


- [ ] POS-BE-034: V23 durable TMS preparation/recording intent, one-shot journal transition and UNKNOWN reconciliation, exact-head CI and verified provider transport OPEN.


- [ ] POS-BE-033: V22 dormant immutable funding seal and downstream-only lifecycle handoff. CI, independent proof admission, case resolution and provider dispatch OPEN.


- [ ] POS-BE-032: V21 dormant split tender journal, bound quote, version/replay lock, uncertainty outbox and exclusive payment modes. Exact-head CI and trusted funding-to-sale bridge OPEN.


- [ ] POS-BE-031: PROPOSED split tender model, exact funding, unknown guard, no duplicate attempt/evidence; tests pending CI. Provider/cash authority, partial approvals, durable journal and lifecycle integration OPEN.


- [ ] POS-BE-030: Dormant V20 immutable quote archive and one-to-one scoped reservation binding; exact-head CI, verified pricing and transactional checkout admission remain OPEN.


- [ ] POS-BE-029: PROPOSED immutable canonical quote, scope/draft/version, expiration, evidence horizon, server-computed versioned digest. CI and trusted pricing issuer/persistence/single-use admission remain OPEN.


- [ ] POS-BE-028: PROPOSED pure minor-unit calculation, explicit tax treatment and rounding, overflow/bounds tests. CI and authoritative pricing/stock/quote policies remain OPEN.


- [ ] POS-BE-027: Default-off read-only store reconciliation review, JWT + VIEW_REPORTS and strict metadata projection; no payment/resolve endpoint. CI and enabled staging validation pending.


- [ ] POS-BE-026: Atomic dormant lifecycle-to-V9 reconciliation outbox and audit, V19 receipt/sync reasons; replay/rollback tests. Exact-head CI pending; provider evidence, worker and resolution remain OPEN.


- [ ] POS-BE-025: V18 dormant append-only sale lifecycle journal with scoped reservation lock, versioned event replay, idempotency, PostgreSQL tests. Exact-head CI, evidence admission, approved runtime grants and outbox integration remain OPEN.


- [ ] POS-BE-024: Immutable sale lifecycle model (PROPOSED), distinct payment/recording/receipt/sync with fail-closed UNKNOWN; domain tests staged. Exact-head CI, durable persistence and trusted provider evidence remain OPEN.


- [ ] POS-BE-023: Paired timestamp+UUID cursor for caller-owned UNPRICED history, unchanged response shape, PostgreSQL scope/tie-break tests. Exact-head CI pending; mobile POS-MOB-023 dependent. No financial API.


- [ ] POS-BE-022: OWNER-only immutable operational audit history, sensitive-reference redaction, allowlisted actions and timestamp+UUID cursor. Code, PostgreSQL/JWT and docs staged; depends on POS-BE-021 PR #48 and exact-head CI. No production financial mutation exposed.


- [ ] POS-BE-021: OWNER read-only staff/assignment roster, verified JWT, bounded UUID cursor and no-store response. Backend source/tests/docs implemented in independent feature branch; exact-head Java25/PostgreSQL16 CI and a mobile OWNER review UI remain open. No operator provisioning action exposed.



- [ ] POS-BE-020: Server-issued unpriced product draft deletion with author/tenant/terminal scoped version CAS. Source and tests in feature branch; CI and mobile confirmation integration still OPEN. No payment, no pricing authority.


> **2026-11-22 evidence checkpoint:** Some historical task boxes below remain unchecked after their PRs were merged. POS-BE-014–019 are in `main` (PRs #40–#45); exact backend `main` CI [#45016454838](https://github.com/kemallaydn/fac-pos-backend/actions/runs/45016454838) passed. They remain **NONFINANCIAL** and/or default OFF. Read [CURRENT_CHECKPOINT_2026_11_22](docs/CURRENT_CHECKPOINT_2026_11_22.md) for verified delivery state, unresolved dependencies and production NO-GO. Do not mark hardware/bank/fiscal work complete from source tests.

Updated: 2026-11-15. Source of truth for actual runtime evidence is PROJECT_STATUS.md.

- [x] POS-BE-000: Spring Boot 4.1.2 / Java 25 bootstrap. Merged PR #1.
- [x] POS-BE-001: PostgreSQL 16 + Flyway + Testcontainers baseline, migrations V1-V3. Merged PRs #4/#7/#8; CI #43721325523 passed.
- [x] POS-BE-002: Merchant/store/terminal/POS user and tenant-scoped authorization services. Merged PR #4; RBAC still provisional.
- [ ] POS-BE-014: Gated internal OWNER-only CASHIER/AUDITOR provisioning of already verified identity-login EMAIL accounts into scoped ACTIVE stores with same-transaction POS user, membership and audit. Source/test staged; actual operator approval/HTTP/CLI absent, exact-head CI pending; default and production OFF.
- [x] POS-BE-013: PostgreSQL16 account/source login limits (8+30 per 60s), HMAC-only keys, 48h cleanup, fail-closed 429/503. Merged PR #38; 286/286 Java25/PostgreSQL16 tests #44509592159 PASS, post-merge main CI #44509990150 SUCCESS. Ingress gateway controls and independent review OPEN.
- [x] POS-BE-012: Narrow staging-only email/password login and verified logout via shared identity-login 1.0.0 merged PR #36; backend main 275/275 Java25/PostgreSQL16 CI #44337816478 PASS. Default/production OFF. Trusted operator provisioning and independent security review remain OPEN.
- [x] POS-BE-003: Identity Login published starter 1.0.0 integration and protected GET /api/v1/auth/me. Merged PR #7; full registration/login remains disabled.
- [x] POS-BE-008 (read-only auth context): GET /api/v1/auth/context merged PR #34, post-merge CI #44329578420 PASS. Terminal activation, payment and operator provisioning remain disabled; independent security review OPEN.
- [x] POS-BE-004: Owner/bootstrap, last-owner protection, terminal pending/suspend/revoke, audit records. Merged PR #8; operational bootstrap and attested activation remain disabled/open.
- [ ] POS-INT-001: Source-derived legacy HTTP contract inventory and sanitized fixtures. Observed call inventory and fail-closed status interpreter **merged in PR #9** (CI #43722837887 PASS); full real-provider fixtures and authority still OPEN.
- [x] POS-INT-002: OpenAPI 3.1 contract for shipped GET routes merged PR #12, feature CI #43725815700 passed (50 tests). Structured 401/403 response format remains separate work.
- [ ] POS-BE-018: Nonfinancial identity-only draft persistence (POST/GET/PUT, PostgreSQL JSONB V16, scoped ownership, optimistic CAS, strict no-money fields) source/test staged; mobile sync and authorized financial quote still OPEN.
- [ ] POS-BE-016: Scoped verified SELL terminal list GET, bounded ACTIVE rows and independent key/activation/credential checks. Mobile dropdown contract pending green CI.
- [ ] POS-BE-015: Scoped authenticated read-only barcode lookup GET backed by existing terminal-attested PMS adapter and explicit UNKNOWN status. Source/tests staged; real provider configuration + terminal eligibility still required. No price or sale quote.
- [ ] POS-BE-005: Legacy catalog mapper merged PR #10, internal gated HTTPS PMS getItem adapter merged PR #13 (64 tests, CI #43727108213). Disabled by default. Authorized staging connectivity, contract, price/stock authority and hardware attestation OPEN.
- [ ] POS-BE-006: Sales state machine, amount units and transactional idempotency. V8 merchant-wide idempotency reservation foundation staged in `feat/pos-be-006-sale-idempotency`; NO payment or public sale API; CI #43761953330 PASS (109 tests). Amount/currency, payment lifecycle and server canonical payload still OPEN.
- [ ] POS-BE-007: Durable outbox receiver and synchronization/reconciliation. V9 scoped reconciliation case + metadata-only PENDING outbox **foundation staged** in stacked feature branch, no worker/receiver/payment API; CI #43763284016 PASS (121 tests); remote provider status and settlement OPEN.
- [ ] POS-BE-008: Provider-specific payment/refund/cancel status adapters; no actual charges before hardware and compliance approval.
- [ ] POS-BE-009: Campaign/pricing and stock ownership policy.
- [ ] POS-BE-010: Reports, settlement and end-of-day.
- [ ] POS-BE-011: E-archive, fiscal and regulatory integrations.
- [ ] POS-INT-003: Mobile-to-backend staging integration and parity tests.
- [ ] POS-OPS-001: Secure release process, endpoint admission, terminal attestation, audit retention, threat model.

Every implementation PR updates PROJECT_STATUS.md with commit, exact run/test evidence and remaining risks. All financial endpoints remain closed until verified.
- [ ] POS-OPS-002: Signed one-time terminal proof foundation staged in PR #15; V4 + PostgreSQL16 tests PASS in CI #43729165256 (73 tests). Trusted device key issuer, safe enrollment delivery and audited activation remain OPEN.

- [ ] POS-OPS-003: V5 trusted-key registry, independent attestation port and audited key revocation staged in PR #16; Java25/PostgreSQL16/Flyway V5 CI #43730977223 PASS (85 tests). Real issuer/root CA, remote credential, activation and fiscal certification remain OPEN.

- [x] POS-OPS-004 (local): Atomic local terminal/key revocation and persistent remote cleanup intent merged PR #17 (main CI #43733058187 PASS). External provider revoker/ACK, retry and reconciliation OPEN.

- [ ] POS-OPS-005: V7 activation model, fail-closed internal gate and sales evidence checks staged PR #18; feature CI #43756071556 PASS (97 Java25/PostgreSQL16 tests). Real certificate/credential receipt authority, activation transport, provider revocation and fiscal approval OPEN.
- [ ] POS-BE-007B: Read-only operator case inventory and separate acquiring/TMS status probe ports staged in `feat/pos-be-007-operator-inquiry` (stacked on PR #20). Default adapters return UNKNOWN; no provider connection or resolution. CI pending.
- [ ] POS-BE-007C: Immutable provider-origin reference correlation V10 with HMAC and trusted-evidence verifier port. Staged in `feat/pos-be-007-provider-proof-binding` (stacked on PR #21), defaults OFF; no real authority or external status lookup. CI #43834857118 PASS on code commit (152 tests); documentation head CI pending.
- [ ] POS-BE-007D: AES-256-GCM encrypted reference escrow (Flyway V11), server-owned v1 key, AAD bound to verified provider evidence and scoped OPEN-case resolution. Staged in `feat/pos-be-007d-reference-vault` stacked on PR #22. No provider I/O / payments. CI #43837767459 PASS (173 tests) at code SHA 8536e9a6; exact documentation HEAD needs reverify.
- [ ] POS-BE-007E: Append-only V2 escrow rewrap and V10/V11/V12 immutable-row triggers. Staged in `feat/pos-be-007e-vault-rotation` stacked on PR #23. OWNER-only internal key rotation, default OFF; normal new writes remain V1, so V1 retirement NOT supported. CI #43840709787 PASS (190 tests) at code SHA 61b6e425; documentation HEAD CI pending. See `docs/PROVIDER_REFERENCE_ROTATION_V2.md`.
- [ ] POS-BE-007F: Direct, explicit V2 encryption of NEW verified provider IDs and OWNER-only store-level V1/V2 migration counts. Staged in `feat/pos-be-007f-v2-write-cutover` stacked on PR #24. Default V1 and all finance flags OFF. No global V1 key retirement; CI #43845303029 PASS on code commit (206 tests); documentation HEAD CI pending. See `docs/PROVIDER_REFERENCE_V2_WRITE_CUTOVER.md`.
- [ ] POS-BE-007G: Optional one-way PostgreSQL V13 global V1 INSERT fence and V2-only boot preflight; staged in `feat/pos-be-007g-global-key-preflight`, stacked on PR #25. V13 defaults OPEN, preflight OFF; no key retirement or financial API. CI #43847530760 PASS (217 tests) on `3ec03ac0`; documentation HEAD CI pending. See `docs/PROVIDER_V1_GLOBAL_FENCE.md`.
- [ ] POS-BE-007H: Default-deny independent security auditor gate + bounded/read-only V2 AES-GCM decryptability scan across merchants. Staged in `feat/pos-be-007h-v2-integrity-audit` stacked on PR #26. No vendor I/O or key retirement; CI #43851058084 attempt 2 PASS (229 tests) at code SHA 934e1dc6. See `docs/PROVIDER_V2_INTEGRITY_AUDIT.md`.
- [ ] POS-BE-007I: append-only HMAC-pseudonymized V2 global integrity scan access trail (V14), DENIED/STARTED/SUCCEEDED/FAILED, separate REQUIRES_NEW transactions, default-DENY security auditor. Staged in `feat/pos-be-007i-v2-audit-trail` stacked on PR #27. CI #43855462265 PASS (239 tests) at code SHA b473215e; documentation HEAD CI pending, no provider calls or V1 key retirement. See `docs/PROVIDER_V2_INTEGRITY_AUDIT_TRAIL.md`.
- [ ] POS-OPS-006: staged PR #19–28 pre-merge safety review and explicit `FinancialSafetyDefaultsTest` for checked-in default-off flags; documentation `docs/PR_19_28_MERGE_READINESS.md`; parent PR #28 code CI #43855462265 PASS (239 tests), updated test and documents HEAD CI pending. No automatic merge or financial feature enablement.

- [ ] POS-BE-007J: CI runtime MVC route inventory and active-JWT unimplemented financial POST denial, stacked on PR #28. New branch CI PENDING; no new financial route. `docs/HTTP_ATTACK_SURFACE_GATE.md`.

- [ ] POS-BE-007K: opt-in effective least-privilege PostgreSQL runtime role startup guard for V10–V14 evidence, backed by real limited-role Testcontainers integration. Stacked on PR #29; parent CI #43969615066 PASS (243 tests), new branch CI pending. `docs/EVIDENCE_DB_ROLE_PREFLIGHT.md`; no production grants changed.

- [ ] POS-BE-007L: production app profile disables Flyway and requires restricted DB_APP_USER; isolated `scripts/run-production-flyway.sh` uses separate migration-only secrets; actual PostgreSQL16 + Spring production-profile integration, code CI #43975751522 PASS (257 tests) at SHA `4a0ef970`; documentation HEAD CI pending. Stacked on PR #30, documentation `docs/PRODUCTION_DB_MIGRATION_BOUNDARY.md`; no real production grant changes.

## POS-INT-008 | AI agent continuity, cross-repo design and LEG delivery

The unified procedure for future agents is [AI_HANDOFF.md](AI_HANDOFF.md) and [backend execution playbook](docs/POS_BACKEND_DELIVERY_PLAYBOOK.md), paired with mobile [AI_DELIVERY_WORKFLOW](https://github.com/kemallaydn/fac-pos-mobile/blob/main/docs/AI_DELIVERY_WORKFLOW.md), [RETAIL_POS_DESIGN_SYSTEM_PLAN](https://github.com/kemallaydn/fac-pos-mobile/blob/main/docs/design/RETAIL_POS_DESIGN_SYSTEM_PLAN.md) and [LEGACY_FEATURE_EXECUTION_PLAYBOOK](https://github.com/kemallaydn/fac-pos-mobile/blob/main/docs/legacy-parity/LEGACY_FEATURE_EXECUTION_PLAYBOOK.md). Four workstreams: reusable Design System; market cashier phone/tablet reference including unsafe/UNKNOWN states; 145-LEG issue-to-mobile/backend capability delivery; separate physical hardware/provider/fiscal/staging acceptance. **Docs only** in POS-INT-008; no runtime route, feature flag or financial operation changes.

## LEG-138 | Audit kayıtlarına serbest metin sızmasını engelle (2026-11-29)

- [ ] [LEG-138 #143](https://github.com/kemallaydn/fac-pos-backend/issues/143): `PosAuditService` action/ref admission fail-closed; sadece OWNER_BOOTSTRAPPED/OPERATOR_PROVISIONED için approval ticket, log injection/Bearer/email/JSON/PAN-looking değerleri reddet, hata içine yazma. [Sözleşme ve aşama sınırı](docs/LEG_138_AUDIT_INPUT_SAFETY.md), yeni `PosAuditServiceTest`, mevcut owner audit ve bootstrap/regression, exact-head backend Java 25 Maven CI şart. P sadece kısmi kaynak, full third-party/logback/HTTP access log/PII retention ve security review **NOT RUN**; ödeme/PSP/fiscal kapalı.


## LEG-140 | PMS salt okunur kaynak çağrısında giriş limiti (2026-11-29)

- [ ] [Backend LEG-140 #144](https://github.com/kemallaydn/fac-pos-backend/issues/144) kısmi kaynak altyapısı: `PmsReadOnlyRequestGate` yalnız mevcut yetkili, default OFF `LegacyHttpPmsCatalogPort.lookup` çağrılarını aynı JVM'de 4 concurrency + 32 start/1s ile sınırlar. Aşım, önceden interrupt veya mevcut taşıma timeout'u UNKNOWN; hiçbir kuyruk/otomatik ikinci provider isteği/payments/finansal POST, eski ServiceBus key/logger/Basic token kopyası YOK. Saat ve permit/release testleri, mevcut HTTPS/2s connect/5s request/256KiB sınırları korunur. [Kaynak doğrulama ve security-review kapsamı](docs/LEG_140_PMS_SOURCE_ADMISSION.md). Java25 + PostgreSQL16 Testcontainers exact-head CI SUCCESS şart; in-JVM cap dağıtık değil, stream body cancel, multi-source ingress/WAF, real provider staging, PSP/TMS/fiscal review **NOT RUN**; issue açık.


## LEG-141 | Server tarafında aynı işlem UUID'sini ilk kasiyere bağla (2026-11-29)

- [ ] [Backend LEG-141 #145](https://github.com/kemallaydn/fac-pos-backend/issues/145) source-only: V8 tenant-scoped DB unique/FK ve `SaleIdempotencyService.reserve` mevcut default OFF atomik key rezervasyonunu koru; aynı UUID+digest+mağaza+terminal yeniden çağrısında ilk `created_by_user_id` ile güncel **server-authorized user** eşleşmezse generic conflict, veri/audit sızması veya row overwrite yok. Stored merchant/client UUID/actor/RESERVED/id uyuşmazlığı fail-closed; ilk kasiyerin doğru replay'i aynı reservation ID'yi döndürür. `SaleIdempotencyServiceTest` ve gerçek Postgres `SaleIdempotencyRepositoryIntegrationTest` eşzamanlılık/owner regression. [Kaynak ve sağlayıcı kabul sınırları](docs/LEG_141_ORIGINAL_ACTOR_IDEMPOTENCY.md). Exact PR HEAD FAC POS Backend Verify Java25/PostgreSQL16 CI tamamlanmadan merge yok. Public financial route, client device idempotency journaling, signed provider/TMS statuses, audit/legal handover, real staging/hardware/fiscal/security review **NOT RUN**; sadece matris N→P, issue açık.

## LEG-145 | Legacy ödeme kodları ve tam tutar golden testleri (2026-11-29)

- [ ] [LEG-145 backend #147](https://github.com/kemallaydn/fac-pos-backend/issues/147): pinned `Payment/utils.js` ödeme kodları 0/1/2/3/5/7/8/9/10/13 ve type4 paraüstü, JS `parseFloat` yuvarlama, NaN/0 fallback, doğrulanmamış provider mapping ve type11/13 çelişkisi OBSERVED. Yalnız `src/test/resources/legacy/leg-145-payment-types.csv` (fixture) ve `LegacyTenderGoldenFixtureTest` (Junit) ekle, üretim kodu değişme: dormant `SplitTender` CASH/CARD minor-unit 0.01, 0.10+0.20, 30+70, sınır, fazla/eksik tutar, currency/scale mismatch, UNKNOWN/HOLD ve no-retry regresyonu. [Kaynak ve kısıtlar](docs/LEG_145_TENDER_GOLDEN_FIXTURES.md). Backend LEG-145 N→P **yalnız kaynak/test fixture**, real PSP/TMS/fiscal/paraüstü tipi, provider fixtures, staging, Android/security **NOT RUN** ve issue açık. Exact current HEAD Java25 Maven/Postgres16 CI SUCCESS olmadan merge yok; backend #171 bağımsız CI kuyruğunda.


## POS-INT-009 | Mobile LEG-075 11/13 HopiPay kaynak çelişkisi kanıtını Backend matrise aynala (2026-11-29)

- [ ] [Mobile LEG-075 #115](https://github.com/kemallaydn/fac-pos-mobile/issues/115): [Mobile #223](https://github.com/kemallaydn/fac-pos-mobile/pull/223) MERGED `ad0a2178b25f05a9a67a8cd1fcc1b02dbde04c12`, exact PR HEAD `42261cfba2c8e72e16cd5f6cdf564b4474a2d4ed`, JS/TypeScript/ESLint/Jest [CI 46270366127](https://github.com/kemallaydn/fac-pos-mobile/actions/runs/46270366127) **377/377 PASS**, Source Contracts [46270366200](https://github.com/kemallaydn/fac-pos-mobile/actions/runs/46270366200) SUCCESS. Frozen `Payment/utils.js` catalog HopiPay 13, modal switch 11, reducer 13, handler default 13; farklı Hopi points 10. Mobile `legacyHopiPayCodeEvidence.ts` pasif, hem 11 hem 13 `CONFLICT_BLOCKED`, `paymentAllowed:false`. Backend matrix LEG-075 N→P **yalnız Mobile source evidence**, backend LEG-145 P korunur. [Kaynak](https://github.com/kemallaydn/fac-pos-mobile/blob/ad0a2178b25f05a9a67a8cd1fcc1b02dbde04c12/docs/design/LEG_075_HOPIPAY_CODE_CONFLICT.md). Canlı provider code normalization/PSP/TMS/fiscal/Android/staging/security NOT RUN, issue açık, backend/financial production code değişmedi. Backend exact current HEAD Java25/PostgreSQL CI SUCCESS olmadan bu docs PR merge yok.
