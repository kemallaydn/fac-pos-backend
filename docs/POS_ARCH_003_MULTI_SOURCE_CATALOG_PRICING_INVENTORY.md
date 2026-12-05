> **WITHDRAWN · 2026-12-05:** The user corrected a wrongly pasted ERP conversation. The EXTERNAL ERP/HYBRID source proposal below is historical reference only, NOT an active FAC POS target. B3 external-source runtime components and feature flags have been removed; Flyway V49–V51 remain historical, restricted tables to preserve upgrade/checksum safety. No live ERP integration is approved or planned by this document. The POS cashier and internally managed catalog/stock/pricing work remain separate.

# POS-ARCH-003 | Internal, external ERP/PMS and hybrid data sources

**Decision date:** 2026-12-01 | **Product direction: ACCEPTED** | **Detailed interface contracts: PROPOSED** | **Runtime delivery: NOT IMPLEMENTED**

Implementation stays OPEN under [backend epic #178](https://github.com/kemallaydn/fac-pos-backend/issues/178) and [mobile epic #327](https://github.com/kemallaydn/fac-pos-mobile/issues/327). This is a docs milestone only.

Canonical FAC POS Backend decision. Track [backend #176](https://github.com/kemallaydn/fac-pos-backend/issues/176) and [mobile #325](https://github.com/kemallaydn/fac-pos-mobile/issues/325). Companion [mobile architecture](https://github.com/kemallaydn/fac-pos-mobile/blob/main/docs/architecture/POS_ARCH_003_MULTI_SOURCE_CASHIER_MOBILE.md).

## 1. Why and scope

FAC POS shall serve both a merchant **without** an existing product/ERP system and a merchant **with** one, from the **same Java 25/Spring Boot backend and React Native CLI mobile app**. Neither the POS frontend nor a store without ERP must depend on a third-party PMS. A merchant may choose:
- **INTERNAL:** backend-owned product, barcode, approved units, tax policy, price, store inventory and stock ledger in PostgreSQL.
- **EXTERNAL:** an explicitly approved ERP/PMS provider is authoritative for configured capabilities; backend isolates transport, normalizes data and enforces scope.
- **HYBRID:** an explicit per-capability combination, e.g. external catalog and inventory but internal price rules, **only when product identity, currency, units, validity and tax ownership are compatible**.

PMS in existing integration docs means the legacy retail product/merchandise-management provider, **not** a universally required service. Third-party integrations are **optional plugins/adapters**, never a condition for the INTERNAL operating mode. This decision does **not** certify any external provider contract or implement product/price/stock writes.

## 2. Existing verified code vs missing work

| Existing source in backend | Status and implication |
| --- | --- |
| `catalog/port/PmsCatalogPort`, `integration/pms/adapter/LegacyHttpPmsCatalogPort` and disabled adapter | Read-only identity integration foundation; currently default **OFF**, not a full price/stock provider |
| `CatalogLookupController` / `PmsCatalogLookupService` | Authorized read-only identity results (`barcode`, `stockCode`, `description`); no price, stock or sale authority |
| `pricing/model/*` and `SaleQuoteArchive` | Pure exact-money/quantity and guarded archived quote foundations; **not** an authorized live price issuer |
| `ProposedUnitRatio` and `ProposedUnitTaggedConservation` | Proposed exact unit math without approved PMS unit mappings |
| `store/*`, tenant/store/terminal authorization, PostgreSQL 16 + Flyway | Scope and migration foundations; **no completed internal product price/inventory system** |

Existing `FAC_POS_PMS_ENABLED=false` stays unchanged. No other repository, payment integration, endpoint, table, secret or feature flag is changed by this document.

## 3. Authority and resolution (proposed contract)

Server-owned versioned `SourcePolicy` for **merchantId + storeId + capability**, with effective interval, provider key (or INTERNAL), policy version, approved readiness and audit metadata. Capability enumeration is conceptual, to be versioned before implementation:

| Capability | Authority chooses | Restriction |
| --- | --- | --- |
| `CATALOG_IDENTITY` | Product identity, barcode and reference mapping | Identity-only data can never imply price or stock |
| `UNIT_DEFINITION` | Canonical unit, dimension and valid exact conversions | No inferred AD/KG/G, multiplier/divisor or weighed-barcode policy |
| `PRICE_QUOTE` | Final server-authoritative price/tax/discount source and quote issuer | One committed quote provenance; no mixing two current prices |
| `INVENTORY` | Availability, reservation, decrement/reversal owner | Single writer per stock location/product at a time |
| `PROMOTION` (future) | Eligibility/discount authority | Must be included in quote evidence/version before sale |

`INTERNAL`, `EXTERNAL` and `HYBRID` are merchant-facing summaries. **Actual routing is capability-specific and store-scoped**, never a switch inferred from barcode, connectivity, UI or whichever provider responds first. Backend selects the policy after verifying authenticated actor, merchant/store/terminal, permissions and policy revision. Do not allow local or client-supplied provider selectors to override authority.

**No silent fallback**: if configured external price/stock/unit authority is unreachable, invalid, stale or unknown, return an explicit unavailable/unknown/HOLD state. Do **not** silently query internal data, produce a zero price, fabricate availability or trigger a sale. Identity-only read fallback may be proposed separately, must be explicit and labelled unverified, and never acquire monetary authority.

### Example routes (illustrative, not shipped)

| Merchant | Catalog | Price quote | Inventory | Result |
| --- | --- | --- | --- | --- |
| Store A / no ERP | INTERNAL | INTERNAL | INTERNAL | Operates entirely on owned backend tables when that implementation and acceptance ship |
| Store B / ERP | EXTERNAL `erp-x` | EXTERNAL `erp-x` | EXTERNAL `erp-x` | Scoped provider adapter with contracted read/reserve/commit semantics |
| Store C / hybrid | EXTERNAL `erp-y` | INTERNAL | EXTERNAL `erp-y` | Only if stable product mapping, unit compatibility, tax/stock and transaction coordination are proven |

### Canonical execution sketch

~~~text
Mobile scanner / user input
  -> Backend session + merchant/store/terminal authorization
  -> Versioned source policy resolver
  -> CatalogIdentityReadPort (INTERNAL or approved EXTERNAL)
  -> UnitDefinitionPort + authoritative PriceQuotePort + InventoryAvailabilityPort
  -> Immutable quote [policyVersion, source ids/revisions, line ordinals, TTL,
                      explicit currency/tax/units, verifiable evidence]
  -> Explicit stock hold/reservation via authoritative InventoryCommandPort
  -> Separate sale, PSP/TMS payment, fiscal/receipt and sync state machines
  -> Audited reconciliation / UNKNOWN or HOLD on uncertainty
~~~

The conceptual port names are **design guidance, not implemented Java APIs**. Avoid one all-purpose `ProductProvider` that suggests every supplier can price, reserve and settle. Create small ports only with a real caller/test: `CatalogIdentityReadPort`, `UnitDefinitionPort`, `PriceQuotePort`, `InventoryAvailabilityPort`, `InventoryCommandPort` and `SourcePolicyResolver`.

## 4. Backend packages and implementation

Stay in the existing `com.fac.pos` feature-first **modular monolith**. Incremental modules, not extra services:
- `catalog`: merchant-owned product/product variant, barcode aliases, categories and stable external crosswalk IDs; unique scoped identity, soft-disable/versioning.
- `pricing`: merchant/store price books, currency+minor-unit exact values, validity interval, tax and promotion provenance, quote issuance only after authority and tests. Different same-barcode quote lines retain separate row ordinals.
- `inventory`: store/location/product/unit availability, atomic ledger, adjustments, durable stock reservation/expiry/reversal; no negative oversell without explicitly approved policy.
- `unit` (only if needed): canonical units/dimensions, **explicit approved** rational conversions and weighted barcode profiles. Do not copy legacy assignment-expression factor bug.
- `integration/pms`: provider-specific adapter translates approved external responses to domain types, read-only or command capabilities explicitly declared. Secrets server-side only, HTTPS, bounded retry/timeouts/rates and signed/traceable evidence.
- `synchronization`: at-least-once durable outbox plus provider idempotency and reconciliation where supported; no dual-source blind writes or automatic duplicate stock commitment.

Use PostgreSQL 16/Flyway for new tables; Hibernate `ddl-auto=validate`. Enforce unique merchant/store/provider/product mappings, scoped indexes, optimistic/concurrency controls, integrity constraints, source-policy history and auditable change records. No migration is authorized in this documentation change.

## 5. External ERP/PMS adapter admission

A new external adapter is never "trusted" because its HTTP endpoint returns 200. Require sanitized approved request+response fixtures, provider contract version, authentication and certificate chain, scopes, identifiers, barcode/scale encoding, currency/tax precision, unit direction, availability versus reservation semantics, timestamps/TTL, timeout/UNKNOWN behavior, rate limits and stock commit/reversal protocol. Vendor credentials are provisioned and rotated outside GitHub and never returned to mobile.

Separate **read projections** from **write authority**. An ERP catalog cache may speed identity search but cannot become a current price or stock oracle unless explicitly contracted. Where external commit is not idempotent or its outcome cannot be observed, record HOLD/manual reconciliation rather than retrying a non-repeatable stock command or payment.

## 6. Hybrid invariants and source changes

- One explicit authoritative owner per capability/product/store/revision. Prevent two active stock writers and conflicting price issuers. External ↔ internal identifiers require versioned crosswalk, unique mapping and mismatch rejection.
- Every monetary quote/hold binds the exact policy revision, merchant/store/terminal, product+unit mapping, prices, stock evidence, expiry and ordered quote rows. No implicit rounding, fallback or mixed-currency/unit conservation.
- Source-policy changes require a separately approved privileged admin flow, policy audit, compare-and-swap/version checks, pending quote/hold handling, rollback/runbook and reconciliation. A mid-sale source switch must not mutate an already accepted quote.
- Unknown network state is not NOT_FOUND or zero. Payment UNKNOWN remains distinct from sale posting, stock commit and fiscal receipt.
- Cross-tenant reads/writes, arbitrary provider selection, duplicate/out-of-order callbacks, wrong-store mapping, replay, partial reservations and stale provider evidence must fail closed.

## 7. Phased delivery (not yet executed)

| Phase | Backend work | Acceptance gate |
| --- | --- | --- |
| B0: decision/contract | This ADR, mobile companion, documented policy/error/DTO sketch | Both doc PRs merged; docs alone do not enable runtime |
| B1: INTERNAL master | Products, barcodes, units, categories, price-books and inventory ledger + Flyway, restricted admin APIs | Java25/PostgreSQL tests, auth + tenant isolation, migrations and negative cases |
| B2: internal checkout authority | Valid immutable price/tax quote, stock reservation, optimistic concurrency, cancellation/refund unit restoration | Approved tax/rounding and device/fiscal gates; idempotent replay, partial/UNKNOWN tests |
| B3: source routing | Versioned merchant/store/capability source policy with INTERNAL as allowed self-sufficient mode, explicit capability resolver | No implicit external dependency, no silent fallback, policy-switch audit |
| B4: EXTERNAL | Narrow provider-specific adapter/crosswalk and authorized read/availability/reserve commands only as contracted | Golden provider fixtures, HTTPS/staging, unknown/retry and outage tests |
| B5: HYBRID | Explicit permitted combinations and mapping/quote/stock coordination | End-to-end consistency under out-of-order, offline, retries and provider outage |
| B6: rollout | Controlled per-store migration, monitor/reconcile, operator support | Provider, scanner/scale, PSP/TMS, fiscal and business sign-off separately |

Do not turn on payment or production-priced sale based on B0-B3 alone. Source policy/DTO changes require backwards-compatible migration and coordinated mobile contracts.

## 8. Required verification matrix

- INTERNAL-only store with no configured ERP: product, quote and stock are independent of external availability; no global PMS startup requirement.
- EXTERNAL with missing/expired credentials or HTTPS failure: fail closed, **no internal price/stock fallback**.
- HYBRID with mismatched product crosswalk or differing unit/tax/price versions: reject or HOLD; no double inventory reservation.
- Same barcode split into several monetary quote rows: retain distinct quote ordinals/price evidence; exact unit and quantity conservation.
- Tenant/store/role/terminal isolation, source-policy time/version changes, revocation, concurrent checkout and mixed-device replay.
- Provider rate limits, timeout, UNKNOWN, reconciliation, stock reservation expiry, idempotency and partial refund.
- Full Java25/PostgreSQL Testcontainers + OpenAPI/contract + staging golden fixtures + real supported hardware/fiscal proof prior to release.

## 9. Cross-repo responsibilities / do not forget

**Backend owns** source resolution, authoritative product/price/unit/stock state, quote and inventory mutations, secrets, audit, policy versioning and reconciliation.

**Mobile owns** one cashier UX, scanned input and safe local *unpriced* identity draft, a single versioned FAC POS backend client, display of backend quote and safe unavailable/HOLD states, and optional authorized admin configuration surface once backend exposes one. Mobile never talks to ERP/PMS directly. See [mobile companion](https://github.com/kemallaydn/fac-pos-mobile/blob/main/docs/architecture/POS_ARCH_003_MULTI_SOURCE_CASHIER_MOBILE.md).

**Deferred dependencies:** backend [#159](https://github.com/kemallaydn/fac-pos-backend/issues/159), [#161](https://github.com/kemallaydn/fac-pos-backend/issues/161) and mobile LEG device/checkout issues remain open for external provider, product/unit, money and hardware acceptance.

**Current release status:** INTERNAL price and inventory CRUD/transactions not implemented; PMS external adapter identity-only and default-off; HYBRID resolver not implemented; price/stock/PSP/fiscal/device acceptance NOT RUN. This ADR **does not alter runtime behavior or create approval**.


## B1.10 partial source checkpoint (2026-12-05): proposed store stock counts

This is a **non-authoritative infrastructure slice**, not B1 inventory completion:

- A new V47 additive PostgreSQL table stores explicit integer count atoms for a store, an active internal product, and an explicitly operator-proposed unit definition. Each count is a distinct historical `PROPOSED_UNVERIFIED` observation, with tenant/store/product/unit/member FKs and quantity bounds.
- `InternalStockCountProposalService` is separately **default OFF** behind `fac.pos.inventory.stock-count-proposal-enabled=true`. Even when enabled in tests, it exposes no HTTP API, sale quantity, aggregate balance, adjustment, stock reservation or inventory source policy. `MANAGE_CATALOG` authorization, exact store-scoped read/list and same-transaction audit apply.
- JUnit and PostgreSQL Testcontainers cover forbidden roles, cross-tenant/store access, invalid quantities, foreign product/unit FK rejection and append-only service behavior. Check the implementing PR's **exact-head CI** before treating tests as green.
- No unit is approved by referencing a `PROPOSED_UNVERIFIED` unit candidate. Physical count reconciliation, verified measurement, approved inventory balances, reservations and real source routing remain entirely **OPEN** under backend #178 and mobile #327.

## B1.11 partial source checkpoint (2026-12-05): unverified merchant category proposals

An additive V48 migration and separately default-OFF `InternalProductCategoryProposalService` introduce merchant-global historical category labels and per-product category assignment proposals, with exact canonical category codes, store/actor provenance, tenant-composite foreign keys, `MANAGE_CATALOG` RBAC and audit. Product mappings accept active INTERNAL product identities only and do not infer provider categories or change cashier lookup. The production profile rejects category writes; CI must verify the exact implementing PR head. No approved taxonomy, live source policy, unit, financial or stock authority. Backend #178 and mobile #327 stay OPEN.

## B3.1 partial source checkpoint (2026-12-05): unverified source policy proposals

An additive V49 PostgreSQL table and separately default-OFF, OWNER-only `SourcePolicyProposalService` establish historical **PROPOSED_UNVERIFIED** policy proposals for merchant/store/capability and an explicitly supplied unique *candidate* revision. Capabilities at this checkpoint are `CATALOG_IDENTITY`, `UNIT_DEFINITION`, `PRICE_QUOTE`, `INVENTORY`; source choices are `INTERNAL` (no provider key) and `EXTERNAL` (strict opaque provider key, not URL/secret). HYBRID stays a per-capability combination, never an implicit extra stock writer. Date interval, scoped FKs, unique store/capability/version, audit and production runtime DML denial are tested.

A proposal revision is **not** an approved source policy version and the interval is **not** an activation schedule. There is no resolver, source switching, policy approval, provider-ready evidence, financial quote, inventory write or mobile selector. Overlapping candidate intervals remain unapproved history and never choose a winner. Proper policy switch CAS, one-owner authority, audit and external-failure HOLD/no-fallback admission remain OPEN under backend #178 and mobile #327.

## B3.2 source checkpoint (2026-12-05): read-only policy proposal diagnostics

`SourcePolicyReadinessService` inspects a single unverified V49 store/capability candidate without exposing a resolver, activation endpoint or financial result. It requires OWNER authorization and uses a read-only repeatable-read bounded proposal-history snapshot. Findings disclose overlapping half-open candidate windows, newer/duplicate proposed versions, future/expired windows, and unverified EXTERNAL provider readiness. If more than 250 rows may exist, the result explicitly reports **INCOMPLETE_HISTORY_SNAPSHOT** rather than asserting a clean history. Wrong tenant/store/capability data is rejected.

The only possible verdict is `NOT_APPROVED_NOT_ACTIVATABLE`, regardless of whether overlap findings exist. It is a candidate-review aid, not proof that provider evidence or a business signoff exists. This service is independently default OFF and hard OFF in the production profile; no HTTP path, V50 migration, approved policy, runtime resolver, quote, inventory reservation, fallback, SDK or provider staging is introduced. Backend #178 and mobile #327 remain OPEN.

## B3.3 partial source checkpoint (2026-12-05): independent review claim revision

V50 adds two **non-authoritative** store/capability structures: `pos_source_policy_review_revisions` provides a transactional compare-and-swap counter for review **claims**, and `pos_source_policy_review_claims` records append-only `UNVERIFIED_REVIEW_CLAIM` events bound by composite keys to the immutable V49 candidate and its exact proposed revision. A second authorized OWNER, distinct from the original proposing actor, can record only a syntactically restricted case tracking reference. A database trigger blocks self-review and updates/deletes, and the same transaction advances review CAS, saves the claim and writes audit.

**This is not a policy approval or active version.** Claim references are not documents, provider readiness attestations, authorization for INTERNAL/EXTERNAL price/stock, or a source-switch permission. Stale expected review revisions fail without automatic retry or switch. The service defaults OFF and is hard-disabled in production with no runtime DB DML; there is no HTTP/API surface, no provider certification or external adapter. Approval admission/verified evidence, authoritative CAS policy switch, no-fallback and rollback continue OPEN under backend #178/mobile #327.

## B3.4a partial source checkpoint (2026-12-05): fail-closed outage diagnostic

`SourceCandidateFailureAssessment` is a **pure, non-authoritative** mapping of untrusted diagnostic observations to explicit `UNKNOWN`, `HOLD` or `SOURCE_UNAVAILABLE` for an *unverified* V49 INTERNAL/EXTERNAL proposal. EXTERNAL timeout, rate-limit or uncertain transport holds inventory and unit operations; price/identity remain UNKNOWN. Missing config, auth and TLS rejection produce SOURCE_UNAVAILABLE. Malformed, stale, cross-scope and merely unverified successful data never become trusted quotes/stock. No money, reservation, commit, payment, automatic command retry or EXTERNAL→INTERNAL fallback is permitted in **any** result.

An OWNER-only `SourceCandidateOutageAssessmentService` can examine exactly one merchant/store-scoped unverified proposal when separately opted-in for tests. It does NOT contact a real provider, certify readiness, create an active source policy, alter V49/V50 records or expose an HTTP endpoint. Neither a caller-supplied observation nor a proposed effective interval activates anything. The service defaults OFF and is hard OFF in production. Provider contract verification, approved active-policy CAS switching, safe live adapter/quote/stock integration and device/PSP/TMS/fiscal release remain OPEN under backend #178 and mobile #327.

## B3.5a partial source checkpoint (2026-12-05): EXTERNAL provider evidence metadata intake

V51 adds an immutable **SUBMITTED_UNVERIFIED** metadata ledger for narrowly scoped EXTERNAL source candidates (merchant/store/capability/proposal ID and version/provider key). The eight *declaration* categories cover sanitized contract fixture, TLS trust-chain, authentication scope matrix, unit mapping, money/tax precision, stock-read semantics, stock-commit idempotency and outage reconciliation. Only bounded canonical contract version, case tracking reference, caller-**declared** lowercase SHA-256 digest and declared observed/expiry times are recorded. No raw fixture, external URL, document bytes, signature, credential, token or financial amount is stored.

The database enforces tenant-scoped candidate/version and actor keys, exact EXTERNAL provider identity by immutable trigger, a <=180-day declared window, unique candidate+kind+digest and update/delete prevention. OWNER/MANAGE_CATALOG metadata submission/read requires exact merchant/store and same-transaction audit, behind a separate default-OFF, production-hard-OFF flag with runtime database no-write boundary.

**This does not verify a digest against a real artifact or prove any provider contract/staging certification.** The only service verdict is `UNVERIFIED_NOT_ADMISSIBLE`. No active source-policy revision, approval switch, provider adapter, HTTP API, quote, stock authority, automatic fallback, PSP/TMS/fiscal or device release is provided. Independently sourced signed/approved fixtures, security validation, staging test results and human business signoff remain OPEN under backend #178 and mobile #327.

## B3.6a partial source checkpoint (2026-12-05): byte-level SHA-256 comparison without attestation

A bounded streaming `ExternalEvidenceDigestAssessment` now hashes actual bytes (maximum 1 MiB), checks a V51 submitter-declared SHA-256 with constant-time comparison, and distinguishes mismatch, missing/empty, too-large and unreadable content. Exact full lookup scope for future storage is modeled by the backend-only `ExternalEvidenceArtifactPort`: tenant, store, capability, V49 proposal/version, V51 submission, provider key and declared digest. No production port implementation exists, no untrusted URL/file path/raw client bytes enter the assessment service, and raw content is neither returned nor persisted.

The separate `ExternalEvidenceArtifactAssessmentService` is default OFF and hard OFF in production. When enabled **with a test-only in-memory port**, it requires an independent OWNER other than the V51 metadata submitter, checks exact V51/V49 EXTERNAL provider binding and observation expiry, and validates the port's returned artifact origin. A matching digest can only report `CONTENT_HASH_MATCHED_UNATTESTED`; the universal verdict remains `UNVERIFIED_NOT_ADMISSIBLE`. Without the still-unimplemented trusted port, explicitly enabling the bean fails startup. No active routing, policy approval/CAS switch, quote, stock, payment, automatic fallback or backend/mobile HTTP API is added.

**Not proof:** a hash match against caller-declared metadata does not verify custody, signed provenance, contract correctness, supplier authorization, TLS/auth tests, or live ERP staging. Trusted authenticated artifact storage, independent signoff and live integration continue OPEN under backend #178 and mobile #327.
