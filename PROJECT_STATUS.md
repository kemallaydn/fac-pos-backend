## 2026-12-14 | POS-ARCH-003 #178 | Historical observation page integrity

- Shared filtered/unfiltered service validation rejects duplicate observation IDs, more rows than requested, and short/empty slices advertising continuation. Preserve valid terminal pages, exact scope/pair, descending repository order and page-1000 continuation ceiling. Two new JUnit regression methods exercise both read modes; no schema, response shape, live stock, payment, provider or operational authority changes. Backend #304 merged b0862e36 after 991/991 Java25/PostgreSQL SUCCESS; this independent change requires fresh exact-head Verify. Local Java/PG/device/staging NOT RUN. [Session](docs/agent/sessions/2026-12-14-stock-history-page-integrity.md).

## 2026-12-14 | POS-ARCH-003 | Explicit server filter response marker

- Successful authorized filtered history GET adds `X-POS-Stock-History-Filter: exact-product-unit-v1` without changing JSON; empty filtered pages also marked. Unfiltered and rejected requests omit it. Existing clients remain compatible. One new controller test, one OpenAPI regression and existing real PostgreSQL/JWT history integration assertions extended. Full local Java/PG/device/staging NOT RUN; exact-head Verify required. Companion mobile verification remains separate; no migration, query semantics, live stock or financial authority changes. [Session](docs/agent/sessions/2026-12-14-stock-history-filter-contract-marker.md).

## 2026-12-14 | POS-ARCH-003 | Stock observation dimension history index

- V63 adds a nonunique B-tree index on exact merchant/store/product/unit/status scope and descending timestamp/UUID order for the server-filtered history GET merged in #302. Retain V47 unfiltered history index. PostgreSQL metadata and deterministic tied timestamp pagination/tenant isolation regression, production-profile migration boundary and disabled controller/write privilege assertions authored. No API, stock balance, financial or authority changes. Full local Java/PG/device/staging NOT RUN; exact-head full Verify required. Production index build requires an approved maintenance window; no deployment or measured speedup claimed. [Session](docs/agent/sessions/2026-12-14-stock-observation-dimension-index.md).

## 2026-12-14 | POS-ARCH-003 #178 | Server-filtered historical stock observations

- Add optional exact productId + unitProposalId UUID pair to existing authorized store history GET; both omitted preserves old behavior, partial/blank/malformed pair returns 400. Filter exact merchant/store/status/product/unit before paging, reject inconsistent returned dimension, preserve existing response shape, stable sort, bounded continuation and no-store. Unknown pair yields empty scoped history, not active availability. Six new service/controller/JWT PostgreSQL test methods plus OpenAPI assertions authored. Full local Java/PG/device/staging NOT RUN; require exact-head Verify SUCCESS. No schema/index, financial, live stock, provider or production changes. Mobile server-filter integration remains separate. [Session](docs/agent/sessions/2026-12-14-stock-history-dimension-query.md).

## 2026-12-13 | POS-ARCH-003 #178 | Exact stock observation receipt integrity

- Validate exact requested product/unit IDs before saving and exact saved observation identity, scope, product/unit, quantity and observer before audit. Exact single reads and both comparison operands reject wrong IDs; all receipt paths reject missing dimensions, wrong state or out-of-range atoms. Reject incomplete read scope before authorization. Five JUnit regressions authored using synthetic inconsistent repository responses. Full local Java/PG NOT RUN; require exact-head full Verify SUCCESS. No schema, API shape, audit format, flag, provider or operational stock/financial changes. [Session](docs/agent/sessions/2026-12-13-stock-observation-receipt-integrity.md).

## 2026-12-12 | POS-BE-023 | Exact owner-terminal draft history index

- Additive V62 nonunique B-tree matches merchant/store/terminal/author and descending updated_at/id keyset. Preserve the V16 index, queries, DTOs, authorization and data. PG16 regression checks exact index definition and interleaved owner/terminal pages with timestamp ties; production migration test checks V62 and both indexes. Full local Java/PG NOT RUN; exact-head Verify required. No measured speedup or production migration claimed; schedule index build in an approved migration window. No financial or privilege changes. [Session](docs/agent/sessions/2026-12-12-draft-history-scope-index.md).

## 2026-12-12 | POS-ARCH-003 #178 / LEG-034 | Candidate settlement journal consistency

- Extend B1.41's unregistered read-only PostgreSQL diagnostic to compare each HELD state's released/fulfilled sums and contiguous unique versions against APPLIED settlement events, reject committed PENDING events, and retain exact four-dimensional balance scope and MISSING_BALANCE. Lateral per-hold aggregation avoids double counting remaining atoms across events. Three additional PostgreSQL regressions authored; full local Java/PG NOT RUN. Require exact-head Verify before squash. No schema, API, automatic repair, actual inventory, provider, payment or production authority. [Session](docs/agent/sessions/2026-12-12-candidate-stock-settlement-consistency.md).

## 2026-12-12 | POS-BE-018 | Bounded draft revision and exact update readback

- PostgreSQL integer revision CAS admits the last representable version and returns the existing 409 conflict on exhaustion without overflow or item mutation. Exact owner-scoped update readback must match the requested ordered items and next revision, otherwise the transaction rolls back. GET/history/versioned DELETE remain available at the final revision. Two service tests plus PostgreSQL boundary coverage authored; full local Java/PG NOT RUN, exact-head Verify required. No schema/API shape, financial, provider or production changes. [Session](docs/agent/sessions/2026-12-12-draft-revision-exhaustion.md).

## 2026-12-12 | LEG-018 #101 | Stored catalog label integrity

- Internal identity list/search and exact barcode lookup reject persisted descriptions outside the current bounded Unicode write admission instead of publishing invalid identities. Existing valid literal labels and exact aliases are unchanged. No automatic repair, deletion, normalization, audit or financial authority. Privileged versioned rename remains an explicit repair path; no schema/API shape/flag/provider changes. One service regression (five malformed labels across four read routes plus valid Unicode) and one PostgreSQL historical-row/repair regression authored. Local Java/PG NOT RUN; exact-head Verify required. Device/staging and verified catalog acceptance remain open. [Session](docs/agent/sessions/2026-12-12-catalog-read-label-integrity.md).

## 2026-12-12 | LEG-016/018 #100/#101 | Catalog label Unicode admission

- Product create/rename and category proposal now share the existing bounded literal Unicode search admission; reject isolated/reversed UTF-16 surrogates before authorization or repository writes. Category entity uses the same rule. Preserve exact Turkish/supplementary characters, existing whitespace/control/nonblank and UTF-16 length limits. Two new pure JUnit tests and extended service/entity regressions authored; local full suite NOT RUN, exact-head Verify required. No schema/API/flag or operational financial change. [Session](docs/agent/sessions/2026-12-12-catalog-label-unicode.md).

## 2026-12-12 | POS-ARCH-003 | Stock observation last-page continuation

- `hasNext` now false at page 1000 even if more history exists; returned rows and store scope unchanged. Four boundary combinations, invalid next request, no writes/audit tested in one JUnit regression (authored, pending CI). OpenAPI aligned with existing mobile decoder. No operational inventory/financial/provider changes. [Session](docs/agent/sessions/2026-12-12-stock-observation-final-page.md).

## 2026-12-12 | LEG-018 #101 | Server catalog search Unicode admission

- Share optional and required query admission across both controllers and service. Reject isolated/reversed UTF-16 surrogate code units and existing ISO controls before identity, authorization or repository reads. Preserve literal Turkish text, valid supplementary Unicode, original strip/length rules and optional filter semantics. Three pure JUnit cases plus controller/service regressions authored; Java25/PostgreSQL CI required before squash, local full tests NOT RUN. Existing financial and external acceptance gates unchanged. [Session](docs/agent/sessions/2026-12-12T1300Z-internal-catalog-query-unicode.md).

## 2026-12-12 | LEG-018 #101 | Bounded last-page continuation

- Both manager catalog list and attested-terminal identity search already reject pages greater than 1000. Preserve the last permitted page's products and aliases while returning hasNext=false there even when the underlying database Slice has more rows. Earlier pages retain normal Slice continuation; this is not a guarantee of complete catalog enumeration. Matches existing strict mobile decoder and UI bounds.
- Service regression covers both authorized callers, page 999 and page 1000, exact identity/aliases and no audit write; both OpenAPI descriptions clarify continuation semantics. Source commits 7c6561d9 and a1a947fc, contract commit 7a1bf657. New Java/Maven/PG16 CI NOT RUN at authoring. Require exact-head complete CI before squash. #101 stays OPEN pending wider legacy/device/staging acceptance; no API shape, schema, permission, feature flag, finance or production changes.
- [Session](docs/agent/sessions/2026-12-12-leg-018-internal-catalog-final-page.md).

## 2026-12-11 | LEG-017 | Independent OWNER review preflight before durable intent

- Backend #287 and mobile #393/#394/#395 merged after exact-head required CI SUCCESS. Native bridge #396 remains pending. New GET-only preflight under existing default-OFF review flags shares independent OWNER/store authorization with POST and exact receipt recovery; returns scoped current version without author identity or review/audit write. Self-review and non-OWNER are denied before version access. Exhausted version returns 409. Existing contracts/POST checks preserved.
- Four service tests, two controller tests, JWT/PostgreSQL integration and OpenAPI path/schema assertions authored. Local Java/PostgreSQL tests NOT RUN; exact-head full CI required. Mobile preflight client/coordinator wiring and UI, device and staging acceptance remain open; no flags activated. [Session](docs/agent/sessions/2026-12-11-leg-017-category-review-preflight.md).

## 2026-12-11 | LEG-143 #146 server-owned diagnostic response header

- Preserve the generated UUIDv4 X-Request-Id through synchronous servlet response reset; prevent ordinary downstream string/integer/date header replacement or duplication under any case. Other headers, response body/status and MDC cleanup remain delegated/preserved. Two mock servlet regressions authored. Local tests NOT RUN; exact-head Java25/PostgreSQL16 CI required. Async/container/proxy behavior and provider/device/fiscal acceptance remain unverified. No API shape, payment, database or production flag change. #146 remains open.

## 2026-12-10 | LEG-105 #134 recipient checksum observation (SOURCE ONLY)

- Frozen EArchiveInvoice and utils arithmetic characterized. Pure `RecipientChecksumObservation` classifies bounded ASCII VKN/TCKN input, missing/malformed/mismatch, distinct legacy placeholder, and checksum-match-unverified; retains leading zero in VKN, denies TCKN leading zero and preserves signed legacy remainder. No raw value leaves the function; no provider/customer/issuance/API/storage wiring. Six synthetic JUnit cases authored. Local tests NOT RUN; exact-head full Java25/PG16 CI required. Partial source foundation only, external fiscal/identity/privacy/provider/device policy gates remain OPEN. [Contract](docs/LEG_105_RECIPIENT_CHECKSUM_OBSERVATION.md).

## 2026-12-10 | LEG-102 #133 optional cash projection isolation

- Separate V3 cash-inclusive snapshot reader from legacy V1/V2 sales/refund projection. Optional gross-received/change subtotal overflow cannot invalidate otherwise representable legacy applied/refund totals. V3 retains existing exact arithmetic, cash detail integrity checks, fail-closed semantics and same repeatable-read cohort. One service dispatch regression and one real PostgreSQL synthetic int64 boundary regression authored; local tests NOT RUN; require complete exact-head Java25/PG16 CI. No payment, API shape, schema or financial authority changes. #133 remains OPEN.

## 2026-12-10 | LEG-018 #101 bounded alias materialization

- #275 post-merge full CI SUCCESS. Bound internal catalog list/search alias query to actual returned products × 200 + 1 overflow witness, preserving fail-closed aggregate and per-product guards. Two new regressions (service multi-product and PG repository limit), updated existing stubs. No API/schema/feature flag changes; exact-head CI pending; local/device tests NOT RUN. See docs/LEG_018_BOUNDED_ALIAS_PAGE_READ.md.

## 2026-12-12 | LEG-017 / LEG-016 | Bounded category page continuation

- Four existing read-only category proposal endpoints (list, assignment history, reverse product identities and OWNER review history) already reject page >1000. At the final page retain all valid rows, but report hasNext=false regardless of the underlying Slice; earlier pages retain the normal continuation value. This aligns with existing strict mobile decoders without asserting complete history or category publication.
- Two service regression methods authored, exercising four routes at pages 999/1000 with both underlying continuation values (16 route/boundary cases), exact retained identity and no writes/audit. Four OpenAPI GET descriptions clarified. Full Java25/Maven/PG16 CI NOT RUN at authoring; require exact-head Verify SUCCESS before squash. No schema, API shape, permission, flag, price, stock, payment or production changes. Backend #100 and mobile #81 remain open. [Session](docs/agent/sessions/2026-12-12-leg-017-category-last-page.md).

## 2026-12-10 | POS-ARCH-003 B1.27 coherent category product snapshot

- Reverse category proposal page uses one PostgreSQL REPEATABLE_READ transaction for authorized category, active association Slice and product identity batch. Concurrent product disable/rename cannot mix statement revisions within that page; a new request excludes disabled identities. No instant revocation or cross-page consistency claim. Real PG16 independent connection lock/disable regression authored; local tests NOT RUN; complete exact-head Java25/PG16 CI required. No new API/schema, category publication, financial or production authority.

## 2026-12-10 | POS-ARCH-003 B1.28 insert-only category review evidence

- Assigned request UUID must not make a newly constructed immutable review event enter JPA merge admission. Use Persistable new-entity lifecycle so a fresh event must INSERT; an existing ID/version collision remains a database conflict, never another created receipt/audit. Exact service replay and default-OFF review-only semantics unchanged. Three real PostgreSQL integration regressions authored: repository duplicate ID, concurrent distinct OWNER requests at same version, concurrent identical request and explicit replay; assert one event, one audit and unchanged PROPOSED_UNVERIFIED category. Local tests NOT RUN; full exact-head Java25/PG16 CI required. No migration, financial or production changes.

## 2026-12-10 | LEG-102 #133 | gated cash funding report API

- #272 full exact-head CI #48556014758 SUCCESS; merged as `9dbc5301cb42c667f3e0106f5be39858db5467c5`. New read-only same-snapshot sales/refunds/cash report uses existing authorization and default-OFF gate; OpenAPI and three service tests authored. CI pending; no live deployment, UI integration or official fiscal/drawer statement.

## 2026-12-10 | LEG-140 #144 complete PMS response deadline

- Read-only `getItem`: Java 25 bounded 256KiB body subscriber, full-response 5s wait and best-effort cancel on timeout/interruption. Existing connect limit, HTTPS validation, no retry, UNKNOWN and disabled default preserved. Three loopback regressions authored; local tests NOT RUN, exact-head CI pending. No real provider, payment, production or device activation. See docs/LEG_140_PMS_SOURCE_ADMISSION.md.

## 2026-12-10 | LEG-102 #133 | recorded cash funding cohort (SOURCE ONLY)

- #271 full Java25/PG16 CI #48552741244 SUCCESS, squash main `b19e13d4a1fba5ea4a393959bdb519fae2f6c04c`. Mobile main `a36da50e19efaedbacf4b676f2bb96c99de3dec1` both main CI SUCCESS.
- Existing bounded repeatable-read day snapshot now projects V61 recorded cash received/applied/change, missing historical detail count/applied, currency and completed/pending/reconciliation buckets. Unmatched or inconsistent details fail closed. Two PostgreSQL regressions authored; exact-head CI pending. V1/V2 HTTP response unchanged. Not cash drawer balance, payment-day report, net refund or fiscal X/Z close. No runtime writes/activation; #133 remains open.

## 2026-12-10 | LEG-046 historical cash detail transition guard

- Before any tender command or funding seal (including exact replay), validate persisted supplemental cash rows against exact scoped confirmation history and remaining payable amount at that event. Bound evidence to 20+1 rows under existing reservation lock; reject orphan/mismatched or premature-change evidence. Historical absent detail remains compatible; plain journal reads keep the base projection and do not aggregate optional receipt totals. Real PostgreSQL synthetic regression authored: malformed partial change blocks subsequent command/replay and seal even with fully funded tender history; no new events/seal or history rewrite. Local tests NOT RUN; full exact-head Java25/PG16 CI required. No migration, API, permission or production change.

## 2026-12-10 | LEG-046 | durable cash confirmation detail (SOURCE ONLY)

- Backend #270 main `43bc3812dcafbd66883e06125f29cbe39dc3596a` CI #48550935573 SUCCESS. Mobile #372 merged `a36da50e19efaedbacf4b676f2bb96c99de3dec1` after both checks SUCCESS.
- V61 and dormant SplitTenderJournal.appendCashConfirmation record received/applied/change atomically against exact cash confirmation, with exact replay, no late generic replay retrofit and no overpayment of debt. Existing generic histories preserved. Three PG16 regressions and production restricted-role migration test authored. No runtime API, approved cash policy, payout or production deployment. Local tests NOT RUN; exact-head CI pending.

## 2026-12-10 | LEG-035 #105 basket VAT observation

- #269 main CI #48545649095 SUCCESS. Frozen Logging.js:143–154 sums included VAT before rounding. Added exact rational basket VAT helper with explicit rounding, separate from existing per-line quote. Three regression tests authored; exact-head CI pending. No fiscal approval, fractional quantities, discount allocation or runtime wiring.

## 2026-12-10 | LEG-033 #103 price-list missing-reference correction

- #268 merged as `7e9d8390467d82ddf03d5299d8c05beb7a8eee23`; main CI #48535223745 SUCCESS.
- Correct normalized non-HOPI missing-reference fallback against frozen Utils.js:732–767; regression tests authored. Exact-head CI pending. No authoritative store price, approved PMS fixtures or runtime pricing introduced; #103 remains open.

## 2026-12-10 | LEG-034 B1.40 | atomic candidate whole-basket settlement (SOURCE-ONLY)

- B1.39 #267 exact-head Java25/PG16 CI #48522687963 SUCCESS, squash-merged into backend main `d38dfa5937487d356cdb9db9df0347094fa35a46`. B1.38 post-merge CI #48522336665 SUCCESS. New main #48527024636 IN_PROGRESS at implementation; mobile main unchanged.
- V60 extends the existing V59 immutable receipt with an explicit action and shared request/batch uniqueness for RELEASE and FULFILL. A dormant scoped JDBC class applies all untouched holds and V56 balances in one transaction; old release facade remains compatible. PG16 tests authored for entire-basket fulfillment/replay, competing actions, partial failure rollback and SQL action/evidence forgery. Production migration boundary expects V60 and no Spring bean/runtime writes.
- B1.40 exact-head CI **NOT YET VERIFIED**; local JVM/Postgres/Android/real processor/fiscal verification NOT RUN. No live stock source, merchant/legal unit/price/VAT approvals, quote, provider UNKNOWN resolution, runtime API/grants or actual checkout. #207 and mobile #327 remain external dependencies.

## 2026-12-10 | LEG-034 B1.39 | exact-scope candidate basket release and race regressions (SOURCE-ONLY)

- B1.38 #266 full exact-head Java25/PG16 CI #48518954384 SUCCESS, squash-merged into backend main `4e8331fc211a3e89cbd834146730a7685a2b30f7`. Post-merge CI #48522336665 was IN_PROGRESS at B1.39 implementation. Mobile main `99f4bc128756dbb970031649f115b2af1e83f6db` unchanged.
- Dormant V59 release helper now requires exact merchant/store on both fresh release and replay, read from immutable V58 HELD parent; returns scoped receipt. No new migration or runtime authority. PG16 tests authored for foreign scope, changed request/batch, duplicate identical and distinct concurrent release, racing V57 FULFILL against V59 all-line RELEASE (one winner, no partial loser writes).
- Full exact-head backend CI **NOT YET VERIFIED** for B1.39; local Java25/Postgres, hardware, merchant and provider/fiscal tests NOT RUN. No production bean, endpoint, new grants, real inventory, payment UNKNOWN auto-release or checkout enabled. External #207 and mobile #327 remain unresolved.

## 2026-12-10 | LEG-034 B1.38 | explicit atomic candidate basket release (SOURCE-ONLY)

- Verified backend main `b085c3caa411ddf2ce4dfb64e694ebe6be853c2c`; post-merge CI #48368223262 SUCCESS for prior B1.37 only. No open PR at start in backend/mobile.
- V59 new immutable candidate release header/line proof and unregistered `InternalStockHoldCandidateBasketRelease`: a V58 HELD basket can be explicitly RELEASED only when **all** V57 holds are still untouched; PostgreSQL one-transaction V57 release receipts and scoped V56 balance restoration, with exact idempotent replay, no partial commit on stale/fulfilled hold.
- PG16 source tests authored for full success, duplicate/restart, prior partial FULFILL rollback and SQL forged completion. Production boundary now requires V59 and proves runtime role has no write rights, no Spring release bean. [B1.38 design](docs/POS_ARCH_003_B138_ATOMIC_BASKET_RELEASE_POSTGRES.md). Exact-head Java25/Postgres16 CI **NOT YET VERIFIED**; local tests/device/provider NOT RUN.
- No actual inventory authority, automatic release on PSP UNKNOWN, approved currency/unit/price/tax, quote, checkout, production DML or fiscal integration. Official #207 and mobile #327 OPEN. Backend LEG-034 #104 is GitHub CLOSED as of 2026-12-10, not acceptance of real stock.

## 2026-12-09 | LEG-034 B1.37 | PostgreSQL atomic candidate basket holds (source-only)

- Partial open [LEG-034 #104](https://github.com/kemallaydn/fac-pos-backend/issues/104); do not treat **closed backend epic #178** as production acceptance. Legacy pinned `NetworkProxy.js` `stockBarcode.quantity` cannot establish real inventory. Current source remains `SIMULATION_ONLY_UNVERIFIED`; no approved stock/unit/price/checkout.
- **V58 candidate tables** `pos_internal_stock_hold_candidate_batches` and `_batch_lines` store unique request/batch IDs and immutable merchant/store/product/unit/hold/amount input snapshots. PostgreSQL triggers require PENDING→HELD/INSUFFICIENT finality and every V56 HELD receipt + V57 hold-state evidence for a completed basket; deny partial/forged batches.
- New **unregistered, no-API** `InternalStockHoldCandidateBasketAdmission` sorts all 1–16 unique product/unit lines deterministically for PostgreSQL row lock ordering, performs one transaction for all V56/V57 holds, and rolls back every line to a SAVEPOINT before persisting durable INSUFFICIENT on one unavailable line. Identical requestId retries return the same outcome even after synthetic restock; mutated request/batch key fails closed.
- Actual PostgreSQL16 Testcontainers integration tests authored for two-cashier inverted order race, rollback/denial replay, same-request concurrency, single-item competition, malformed/cross-scope input, immutable DB guards and no synthetic balance. Production-role migration test expects V58 and no INSERT/UPDATE/DELETE rights or registered Spring bean. [B1.37 design](docs/POS_ARCH_003_B137_ATOMIC_BASKET_HOLD_POSTGRES.md). **CI NOT YET VERIFIED** on the new PR head; local Java/Postgres/Android/PSP/TMS/fiscal NOT RUN. Official #207 and mobile #327 open, #104 stays open.

## 2026-12-09 | POS-ARCH-003 B1.36 | candidate hold RELEASE/FULFILL PostgreSQL fence (SOURCE-ONLY)

- Partial [backend internal POS #178](https://github.com/kemallaydn/fac-pos-backend/issues/178). B1.35 V56 secured hypothetical last-unit hold admission, but per-hold quantity release/fulfill and durable settlement request idempotency were absent. Built **dormant** V57 simulation-only hold state, CHECK conservation `original = remaining + released + fulfilled`, one-row-per-HELD trigger in admission transaction and append-only unique settlement request receipts.
- New unregistered JDBC `InternalStockHoldCandidateSettlement` performs versioned, merchant/store/product/unit-scoped, per-hold partial RELEASE/FULFILL plus aggregate balance change and APPLIED receipt in one PostgreSQL transaction. Duplicate identical requestId returns saved result, changed input, unknown/foreign/exhausted hold, stale version and cross-hold release fail closed. **No registered bean or API**; payment UNKNOWN never triggers release. [Detailed B1.36 spec](docs/POS_ARCH_003_B136_HOLD_SETTLEMENT_POSTGRES.md).
- Synthetic real PostgreSQL16 Testcontainers integration tests written for partials, two distinct concurrent RELEASE vs FULFILL requests on the final hold atom, duplicate request/restart, cross-hold fraud, mismatch rollback, CHECK and append-only event finality; production app role write-denial and Flyway V57 expected. Full exact PR HEAD Java25/PostgreSQL16 CI **NOT RUN** at authoring. No official opening stock, quote, terminal policy, live sale, PSP/TMS/fiscal or production activation; #178/#207/#327 stay OPEN.

## 2026-12-09 | POS-ARCH-003 | OWNER/MANAGER versioned immutable barcode alias write (SOURCE-ONLY, DEFAULT OFF)

- Partial [internal POS #178](https://github.com/kemallaydn/fac-pos-backend/issues/178), mobile companion #327. Verified previous product master already allows many immutable `pos_internal_catalog_barcodes` per product, but had only an initial register write. Added an explicit **extra barcode** endpoint `POST /api/v1/internal-catalog/products/{productId}/barcodes`, exact `{merchantId,storeId,expectedVersion,barcode}`, with signed current actor, `MANAGE_CATALOG` permission, active product, strict regex and parent product JPA `@Version` CAS. Merchant-wide barcode uniqueness including retired products remains enforced, with a new opaque audit action in the same transaction.
- Existing SKU and original aliases unchanged. Response still only six versioned nonfinancial product fields; existing product-list returns all aliases sorted. SecurityConfiguration allowlists exactly the new authenticated stateless bearer route; OpenAPI declares it and contract tests compare route/shape/gate.
- Added service/controller Mockito negatives and signed-JWT+real-PostgreSQL16 MockMvc tests for two-alias visibility, version bump, stale 409, duplicate 409/rollback, foreign tenant/CASHIER, malformed inputs, retired identity reuse, no price or stock. [Contract](docs/POS_ARCH_003_INTERNAL_BARCODE_ALIAS_WRITE.md).
- **Local execution NOT RUN**, require exact PR-head Java25/PostgreSQL16/Testcontainers CI SUCCESS before squash. `fac.pos.catalog.internal-master-enabled` remains default OFF and production OFF. No SKU edit, alias delete, money, inventory, tax, checkout or provider rollout; physical Android/scanner acceptance NOT RUN. Backend epic #178, mobile #327, issuer/tax approval #207 remain OPEN.

## 2026-12-09 | POS-ARCH-003 B1.35 | PostgreSQL last-unit race candidate fence (SOURCE-ONLY)

- User explicitly confirmed two cashiers contending for the final unit is a critical race. Backend issue [#178](https://github.com/kemallaydn/fac-pos-backend/issues/178) contains mandatory atomic stock, idempotency, multi-instance concurrent JDBC and UNKNOWN payment acceptance criteria.
- Implemented dormant, **not registered** `InternalStockHoldCandidateAdmission` and V56 empty `SIMULATION_ONLY_UNVERIFIED` candidate balance + unique request/hold receipt tables. Conditional PostgreSQL `UPDATE reserved_atoms += requestedAtoms WHERE on_hand_atoms - reserved_atoms >= requestedAtoms RETURNING ...` is inside one JDBC transaction together with request receipt. Original result is returned for the exact same request ID+fingerprint; mutation/hold reuse fails, denied receipts stay denied; DB CHECK enforces 0 <= reserved <= onHand. No production opening balances.
- Actual PostgreSQL16 Testcontainers integration tests target two separate database connections contending for one item (1 HELD/1 denied), 20 contenders for five atoms, same request ID concurrently, restart/denied replay, wrong scope, conflicting hold and DB bounds. Docs: [B1.35](docs/POS_ARCH_003_B135_ATOMIC_HOLD_POSTGRES.md).
- No Spring bean, HTTP endpoint, provider, issuer, barcode price, stock balance publication, release/fulfill/TTL, approved opening stock, signed quote, checkout or payment/fiscal activation. Local JVM/Postgres NOT RUN; full exact-head CI required before source-only squash, and real merchant/terminal/unit approval remains BLOCKED (#207). Keep #178/#327 OPEN.

## 2026-12-09 | POS-PRICE-004 / POS-PRICE-008 | proposed quote ordinal allocation witness (SOURCE ONLY)

- Partial [#159](https://github.com/kemallaydn/fac-pos-backend/issues/159) / parent [#178](https://github.com/kemallaydn/fac-pos-backend/issues/178). Backend `CanonicalSaleQuote` legitimately preserves separate same-barcode priced rows, while mobile `catalogDraftModel.ts` combines repeated identity-only scans; the dormant `SaleQuoteArchive.store` deliberately rejects price splits pending approved vendor/merchant policy.
- Pure, unregistered `DraftQuoteLineAllocationWitness` adds an immutable `quoteId+documentSha256+draftId+draftVersion` candidate with explicit draft-row and quote-row ordinal plus positive whole-count quantity. `requireExact` reuses aggregate quantity conservation, then checks no missing/repeated quote ordinals, cross-draft identity substitution, silent same-barcode/different-stock code joins, excess/remainder and wrong quote/draft/scope digests. No aggregation/reorder of priced quote rows, no price or tax inference.
- Synthetic JUnit covers valid distinct same-barcode price/evidence/VAT splits, duplicate/out-of-range/missing ordinals, mismatched source identity, malicious quantity, immutable witness and quote/draft/merchant replay mismatch. No HTTP, Flyway/SQL, Spring bean, `SaleQuoteArchive` relaxation, feature switch, catalog money output, reservations, PSP/TMS/fiscal or production checkout. [Design and blocked real approval gates](docs/POS_PRICE_008_DRAFT_QUOTE_LINE_WITNESS.md).
- Local Java25/PostgreSQL16/Android/provider staging tests **NOT RUN**. Exact PR HEAD full Backend Verify CI including PostgreSQL Testcontainers required SUCCESS before squash merge. Official issuer/source, tax/currency/unit/discount policy, reserved stock, per-lot allocation and real hardware/staging remain BLOCKED under #207; keep #159 and LEG-033/034/035/036 open.

## 2026-12-09 | POS-INT-010 | macOS runner idle-sleep guard, diagnostics (CI PROPOSED, NOT VERIFIED)

- Issue [#259](https://github.com/kemallaydn/fac-pos-backend/issues/259): backend `main` and PR verification have intermittently terminated during full PostgreSQL16 Testcontainers execution, often without a completed test step or downloadable GitHub job log. The actual cause is **UNCONFIRMED**. Prior backend PR #257 exact-head full CI eventually succeeded; #258 exact-head attempt 2 subsequently completed SUCCESS and PR #258 was merged to main as `7fedc19ef7fd0a5d64781935a7a6cd04d5c87b22`.
- Source-only CI change: wrap **unchanged** `mvn -B -ntp clean verify` in macOS `caffeinate -ims` to request an idle-sleep assertion for the duration of the test command, and record sanitized UTC start/exit, boot/power assertions and disk space. An absent exit marker can help identify abrupt runner termination, but cannot prove the cause. This does not prevent lid closure, host shutdown, lost network or forced process termination.
- Preserve existing Java25/Maven/Docker steps, full PostgreSQL gate, concurrency groups, permissions and job timeout. **No tests skipped, no CI SUCCESS claimed**. Local macOS runner tests NOT RUN; new exact-HEAD CI required before merge. No production financial/inventory flags, runtime stock write privileges, prices, payment, issuer authorization, device or fiscal capabilities changed.

## 2026-12-08 | POS-ARCH-003 B1.33 | two-connection candidate revision race (SOURCE TEST ONLY)

- Stacked on V55 #257. A real PostgreSQL16 integration test opens two independent JDBC connections and races distinct request UUIDs for the same merchant/store/product/proposed-unit candidate version 1; exactly one insert is accepted, one fails with PostgreSQL 23505/23514, final candidate count is 1 and proposed counts remain untouched.
- This proves only database candidate evidence uniqueness under this test; no authorized stock position, reservation, payment or fiscal route. No migration or runtime code added. Local tests NOT RUN; exact-head CI queued after PR. Backend #178, mobile #327, policy #207 OPEN.

## 2026-12-08 | POS-ARCH-003 B1.32 | unverified candidate insert-version sequencing (SOURCE ONLY)

- Stacked on backend #256 (V54) until #256 full PostgreSQL16 CI SUCCESS and merge. V55 INSERT trigger uses merchant/product row FOR UPDATE to serialize hypothetical candidate version checks, requiring exact scoped `max(version)+1` starting at 1; V54 request uniqueness, immutable evidence, no production runtime writes remain.
- PostgreSQL integration negatives: version 2 before version 1 denied, gap from 1 to 3 denied, version 1 and 2 accepted, sibling store starts independently. Production migration check expects V55 and trigger. Documentation: [B1.32](docs/POS_ARCH_003_B132_CANDIDATE_SEQUENCE_GUARD.md).
- Not a real inventory journal, live stock, reservation, unit approval, quote or sale authority. Local tests NOT RUN; exact PR-head Java25 + PostgreSQL16 CI required. Backend #178, mobile #327, issuer #207 OPEN.

## 2026-12-08 | POS-ARCH-003 B1.31 | V54 stock candidate evidence schema (SOURCE ONLY)

- New V54 `pos_internal_stock_candidate_events`: hypothetical, immutable `SIMULATION_ONLY_UNVERIFIED` merchant/store/product/proposed-unit event identity with UUID/unique scoped version, integer bounds, FK guards, UPDATE/DELETE/TRUNCATE denial. NO live stock or reservation authority, API/service/entity/writer, and no app role grants.
- PostgreSQL Testcontainers integration negative tests exercise cross-scope FK, quantity/version/UUID duplicates, rejected event kind and immutable history. Production-role migration test requires V54 and forbids runtime writes. Document: [B1.31](docs/POS_ARCH_003_B131_STOCK_CANDIDATE_EVENT_EVIDENCE.md).
- PR exact-head Java25/PostgreSQL16 pending; local Maven/device/staging NOT RUN. Backend #178, mobile #327, issuer/unit #207 stay OPEN. No feature flag enabled.

## 2026-12-08 | POS-ARCH-003 B1.30 | in-memory event stream proof (SOURCE ONLY)

- Pure `StockMovementReplay` applies hypothetical B1.29 stock movements with exact merchant/store/product/unit scope, unique request UUID, contiguous expected state versions and all-or-nothing result. No duplicate UUID may be applied twice. No persistence, database lock, authorization, price, sellable stock or checkout rights.
- JUnit negative and conservation fixtures for ordered replay, stale/gap/reordered version, tenant/store/product/unit mismatch, duplicates, nulls, over-dispatch, overflow and preservation of initial immutable state.
- [B1.30 source boundary](docs/POS_ARCH_003_B130_STOCK_EVENT_REPLAY.md). CI exact PR head pending; local Maven/Android/device and staging NOT RUN. Backend #178, mobile #327 and issuer #207 remain OPEN; production flags OFF.

## 2026-12-08 | POS-ARCH-003 B1.29 | pure store-scoped stock movement math (SOURCE ONLY)

- Backend epic #178; mobile epic #327, policy #207 remain OPEN. Add `StockMovementArithmetic`: immutable candidate (merchant,store,product,unit) scope, on-hand/reserved conservation, RECEIVE/DISPATCH/RESERVE/RELEASE/FULFILL_RESERVED. Reject cross-scope, negative, zero, overflow, excessive dispatch, reserve, release or fulfillment. Positive atoms only, signed integer math, max 1e12.
- JUnit tests for exact reversibility, reservation conservation, all four scope dimensions, reserved dispatch boundary, negative/huge values and exact bounds. This is NOT a deployed stock ledger, service bean, database migration, live stock authority, certified units, price, quote, payment or fiscal flow.
- Design/limits: [B1.29 mathematical-only proof](docs/POS_ARCH_003_B129_STOCK_ARITHMETIC_PROOF.md). Local Maven/Java25/PostgreSQL, Android and staging NOT RUN; exact PR-head Java25+PostgreSQL Testcontainers CI is required before squash. Existing inventory proposals remain PROPOSED_UNVERIFIED and production OFF.

## 2026-12-08 | POS-ARCH-003 B1.28 — independent OWNER category proposal review evidence, NOT approval

- **Partial implementation only**: backend epic [#178](https://github.com/kemallaydn/fac-pos-backend/issues/178), mobile LEG-017 #81 and #327, external official issuer/legal unit/price/tax #207 remain OPEN. No payment, price, unit conversion, stock, published category, signed quote, provider or checkout activation.
- New V53 PostgreSQL16 immutable `pos_internal_category_review_events` on existing `PROPOSED_UNVERIFIED` V48 merchant category proposals: composite tenant/store/category/reviewer FKs, OWNER-only independent maker/checker SQL guard, strictly contiguous version/unique merchant+category+version, `request_id` idempotency key and history index. V53 also adds database UPDATE/DELETE/TRUNCATE-deny triggers to original V48 category and product-category proposal evidence; existing V48 rows/statuses are **not modified**.
- Separate double default-OFF `fac.pos.catalog.internal-category-review-enabled` + `internal-category-proposal-enabled` required. POST `/api/v1/internal-category-proposals/{categoryId}/reviews` OWNER + MANAGE_CATALOG with exact `merchantId,storeId,requestId,expectedVersion` **canonical string**, `decision: READY_FOR_FURTHER_VERIFICATION|NEEDS_REVISION`, never APPROVED. Independent reviewer different from proposer, no self-review. Exact request replay 200/no new audit, new review 201/atomic audit, stale/conflicting/reused request 409, unauthorized 403, no bearer 401, missing/foreign proposal 404, malformed extra field 400. Separate GET same path OWNER/MANAGER 0..1000/1..50 paged newest-first history. All rows have `REVIEW_ONLY_UNVERIFIED`, no reviewer identity, price, stock or approved data; no-store.
- JUnit service/controller/OpenAPI contract, signed JWT MockMvc and real PostgreSQL16 Testcontainers regression cover owner write, manager read, maker/checker, tenant/cross-store/anonymous denial, exact replay, CAS next version, audit count and V53 direct SQL forgery/mutation guard. Production Testcontainers separate migrator max **53** and no runtime INSERT/bean/feature flag. Java25 local Maven/PostgreSQL/Android/staging/device NOT RUN; full exact-HEAD CI required before squash and claims. Session [B1.28](docs/agent/sessions/2026-12-08-pos-arch-003-b128-owner-category-review-evidence.md).

## 2026-12-08 | POS-ARCH-003 B1.27 — bounded category proposal to active product identity preview (PARTIAL)

- Scope: partial backend [#178](https://github.com/kemallaydn/fac-pos-backend/issues/178), mobile LEG-017 [#81](https://github.com/kemallaydn/fac-pos-mobile/issues/81) and mobile epic #327, official issuer #207 still BLOCKED. This is **not an approved/sellable category API**. Existing category and product-category rows are `PROPOSED_UNVERIFIED` only.
- Added **default-OFF**, authenticated `GET /api/v1/internal-category-proposals/{categoryId}/products?merchantId&storeId&page&limit` requiring service-level OWNER/MANAGER MANAGE_CATALOG **before** category or product repository reads. Unknown/foreign category generic 404, invalid 400, denied 403, missing JWT 401. Bounded live offset page (0..1000, limit 1..50), stable newest proposal timestamp/ID order and `Cache-Control: no-store`. Response exact `merchantId,storeId,categoryId,status=PROPOSED_UNVERIFIED,page,limit,hasNext,products[{proposalId,originStoreId,productId,sku,description,status=PROPOSED_UNVERIFIED}]`, no price, stock, VAT, unit, published category/checkout or provider aliases.
- New repository tenant+category+status+**active product EXISTS filter before pagination**, followed by single bulk merchant+active product identity read (no N+1). Fail closed on corrupt/missing products or mis-scoped assignments. Additive Flyway V52 `idx_internal_category_product_history (merchant_id,category_id,created_at DESC,id DESC)` speeds read, **does not change immutable V48 records or production flags**. Production migration test updated expected max version 52, validates index and DB read-only boundaries.
- JUnit service/controller and Java25/PostgreSQL16 Testcontainers plus actual signed-JWT MockMvc cover owner read, merchant/store denial, cashier rejection, anonymous, missing/foreign category, disabled product before pagination, bounded ordering and method denial. OpenAPI exact schema, GET-only path/matcher, no-store/default-OFF properties contract-tested. All existing catalog and financial endpoints remain unchanged.
- This is source PR work, not device, merchant/staging or official published product taxonomy proof. Backend exact-HEAD full Java25/PostgreSQL16 Verify SUCCESS required before SHA-locked merge; local Java/PostgreSQL/physical Android/staging NOT RUN. Mobile product/category live navigation, legal issuer policy, canonical price/stock/quote/payment/fiscal stay OPEN. [Session](docs/agent/sessions/2026-12-08-pos-arch-003-b127-unverified-category-product-read.md).

## 2026-12-08 | POS-ARCH-003 B1.26: authenticated read-only unverified rational unit conversion candidate history

- Partial backend [#178](https://github.com/kemallaydn/fac-pos-backend/issues/178), mobile #327. Adds default-OFF GET `/api/v1/internal-unit-conversion-proposals` and `/{id}`. Reuses existing `InternalUnitConversionCandidateService` privileged MANAGE_CATALOG for authenticated OWNER/MANAGER and exact merchant/store **before** any repository access. Tenant-only merchant-wide history allows different origin stores; `page 0..1000`, `limit 1..50`. Candidate status fixed `PROPOSED_UNVERIFIED`, unknown/foreign candidate generic 404, invalid page 400, denied role 403, disabled 404. Both successful responses `Cache-Control: no-store`, exact schema without actor, stock, price or approved unit.
- Canonical PostgreSQL lower/upper unit identities and **exact decimal-string** reduced rational numerator/denominator 1..1e12, never JS floating-point numbers, no inferred direction/calibration/approved conversion. Adds read controller + JUnit scope/role/invalid/foreign/reduced-bound tests, OpenAPI exact GET-only schema/feature flag, SecurityConfiguration GET matcher and OpenApiV1ContractTest reflection. No POST/PUT/PATCH/DELETE, DB migration, new flag, price/tax/quote/sellable stock/checkout/payment/fiscal/provider or production activation.
- Local Java25/Maven/PostgreSQL16/Android/staging/device NOT RUN, exact PR HEAD full FAC POS Backend Verify including Testcontainers **must be SUCCESS** before SHA-locked squash. [Session](docs/agent/sessions/2026-12-08-pos-arch-003-b126-unit-conversion-read.md). Remaining approved units/stock/price/device acceptance blocked.

## 2026-12-07 | POS-ARCH-003 B1.25: signed JWT + real PostgreSQL test of read-only stock observation comparison

- Partial backend #178 / mobile #327. Adds **only** real MockMvc + verified identity-login JWT + PostgreSQL16 regression cases to already merged B1.24 `GET /api/v1/internal-stock-count-proposals/compare`: OWNER/MANAGER success with signed delta and `Cache-Control: no-store`, forged identity header ignored, sibling/foreign merchant/store isolation, CASHIER/AUDITOR/missing bearer denial, malformed/same IDs and incompatible product/unknown observation 400/404, POST method blocked. Exact output has no price, balance, reservations, approval or payment and creates no stock/audit mutation. Unverified comparison/production feature flag remains OFF; no API/schema/role changes.
- Source/test only; local Java25/PostgreSQL16 NOT RUN. Exact PR-head full backend Verify CI, including PostgreSQL16 Testcontainers, REQUIRED before SHA-locked squash. No real device/staging/operator, no official unit approval or checkout authority. [Session](docs/agent/sessions/2026-12-07-pos-arch-003-b125-stock-delta-jwt-integration.md).

## 2026-12-07 | POS-ARCH-003 B1.24: store-scoped UNVERIFIED count observation comparison

- Partial backend [#178](https://github.com/kemallaydn/fac-pos-backend/issues/178), mobile #327. Adds default-OFF read-only `GET /api/v1/internal-stock-count-proposals/compare` requiring authenticated OWNER/MANAGER MANAGE_CATALOG BEFORE both exact tenant/store/status reads. Two V47 PROPOSED_UNVERIFIED observations must share merchant/store/product/unit proposal; missing/incompatible => generic 404, identical IDs => 400. `deltaCountAtoms=to-from` is a bounded signed **UNVERIFIED observation difference**, not an adjustment, ledger movement, stock on hand, approved unit, quote or available stock. Success no-store. No schema/migration change, money/stock approval, provider/ERP/PMS/fiscal or sale authority.
- Added service/controller, JUnit and PostgreSQL16 tenant/scope/no-write tests plus strict OpenAPI schema, security GET allowlist and route reflection. Local Java/PostgreSQL/Android NOT RUN; exact current HEAD full Java25/PostgreSQL16 CI SUCCESS required before SHA-locked merge. [Session](docs/agent/sessions/2026-12-07-pos-arch-003-b124-unverified-count-delta-backend.md).

## 2026-12-07 | POS-ARCH-003 B1.23: default-OFF attested-terminal INTERNAL identity keyword search

- Partial backend [#178](https://github.com/kemallaydn/fac-pos-backend/issues/178), mobile [#327](https://github.com/kemallaydn/fac-pos-mobile/issues/327). Adds bounded authenticated `GET /api/v1/internal-catalog/items/search` with verified JWT, merchant/store/terminal, mandatory trimmed 2..64 character query and bounded 0..1000 page / 1..20 limit. Reuses existing tenant-only active SKU/description substring and exact barcode matching with deterministic identity-only page. Checks SELL scope and trusted active terminal before any DB read, including no-store and 400/401/403/404 fail-closed behavior. Existing manager product list and exact barcode lookup unchanged.
- Returns only merchant/store/page/limit/hasNext and active `id,sku,description,barcodes`; no approved price/stock/KDV/units/quote, no PMS/ERP or financial action. Default internal-master feature OFF in production; no schema migration. Adds service/controller, OpenAPI/security/reflection and real JWT/PostgreSQL synthetic terminal negative+positive tests. Local Java/PostgreSQL/staging/device NOT RUN; exact current PR head full Java25/PostgreSQL16 CI SUCCESS required before merge. [Session](docs/agent/sessions/2026-12-07-pos-arch-003-b123-terminal-search-backend.md).

## 2026-12-07 | POS-ARCH-003 B1.22: synthetic JWT/HTTP/PostgreSQL internal identity regression

- Partial backend [#178](https://github.com/kemallaydn/fac-pos-backend/issues/178), mobile #327. Builds on merged B1.21 #245, with **test-only synthetic** active terminal, consumed challenge, trusted public key and activation receipt rows in actual PostgreSQL16. New MockMvc tests use verified identity-login JWT to exercise FOUND exact leading-zero identity, distinct same-barcode tenant identities, malicious identity header/cross-tenant denial, explicit NOT_FOUND, disable/retired visibility, cache-control no-store, absence of price/stock/tax/payment and immediate denial following trusted-key revocation.
- No production application/OpenAPI/DB migration change, no feature flag activation or actual hardware/issuer credential. A synthetic activation record is a regression fixture, NOT certified terminal/proof-of-possession/provider acceptance. Java25/PostgreSQL16 exact PR HEAD CI required; local Maven/Android/staging/device NOT RUN. Parent issues remain OPEN. [Session](docs/agent/sessions/2026-12-07-pos-arch-003-b122-internal-barcode-http-proof-backend.md).

## 2026-12-07 | POS-ARCH-003 B1.21: terminal-verified INTERNAL barcode identity-only lookup

- Partial backend [#178](https://github.com/kemallaydn/fac-pos-backend/issues/178), mobile [#327](https://github.com/kemallaydn/fac-pos-mobile/issues/327). Adds default-OFF `GET /api/v1/internal-catalog/items/lookup` for a verified operator, active scoped merchant/store and independently attested/activated/unexpired SELL terminal. Exact barcode (including leading zeros) resolves only active INTERNAL product identity to FOUND, otherwise NOT_FOUND. No PMS lookup or provider fallback.
- Reuses current `InternalCatalogMasterService`, enforced authorization before merchant-only barcode/product reads, `Cache-Control: no-store`, restrictive barcode/UUID parsing, 401/403/400 and default-OFF 404. Separate OpenAPI schema exposes only `status,item:{barcode,stockCode,description}`, no published category, tax/price/stock, quote, basket sale or financial privileges. Existing manager-only admin list search and stock/unit proposal routes are unchanged.
- Controller, service authorization/unknown/retired negatives, contract reflection and actual JWT/Postgres untrusted-terminal denial tests included. Local Java/PostgreSQL NOT RUN; exact-head backend Java25+PostgreSQL16/Testcontainers Verify CI SUCCESS and security review REQUIRED before merge. No Android/scanner/staging/operator acceptance. [Session](docs/agent/sessions/2026-12-07-pos-arch-003-b121-barcode-lookup-backend.md).

## 2026-12-06 | POS-ARCH-003 B1.19: privileged UNVERIFIED unit proposal submission

- Partial backend [#178](https://github.com/kemallaydn/fac-pos-backend/issues/178); related mobile #327. Adds one default-OFF authenticated `POST /api/v1/internal-unit-proposals` to record merchant-wide operator **PROPOSED_UNVERIFIED** units; read-only B1.18 GET remains unchanged.
- Strict allowlisted body `merchantId,storeId,unitCode,dimension,proposedFractionalDigits`; validates UUIDs, service enforces uppercase code `[A-Z][A-Z0-9_-]{0,15}`, COUNT/MASS/VOLUME and integer 0..6 precision, no floating/string numeric coercion. Actor from verified identity only; existing `InternalUnitDefinitionProposalService.propose` requires store MANAGE_CATALOG, tenant scope, audited append/unique (merchant,unitCode).
- Returns 201 `Cache-Control:no-store`; invalid 400, denied 401/403, unique conflict 409. Security POST allowlist + stateless bearer CSRF exemption, OpenAPI request/receipt schema and negative Java tests added. Flag `FAC_POS_INTERNAL_UNIT_PROPOSAL_ENABLED` stays default OFF. No unit approval, calibration, scale, conversion, money/price, current stock, quote, payment or fiscal/ERP.
- Local Java25/Maven/PostgreSQL NOT RUN; require exact PR HEAD full backend Verify CI SUCCESS and diff/security review before merge. Android/staging/provider/business acceptance NOT RUN. [Session](docs/agent/sessions/2026-12-06-pos-arch-003-unit-proposal-submit-backend.md).

## 2026-12-06 | POS-ARCH-003 B1.17 unverified store stock observation POST

- Partial [backend #178](https://github.com/kemallaydn/fac-pos-backend/issues/178), related mobile #327. Existing B1.15 default-OFF store stock observation GET endpoints remain unchanged. Adds strictly authenticated `POST /api/v1/internal-stock-count-proposals` to append independent historical `PROPOSED_UNVERIFIED` observation only, with `201 no-store`.
- Strict JSON key allowlist `merchantId,storeId,productId,unitProposalId,quantityAtoms`. Quantity must be a nonnegative integer 0..1,000,000,000,000 atoms, **not** a string or float, no rounding. Actor resolved solely from verified identity. Existing `InternalStockCountProposalService.propose` enforces store MANAGE_CATALOG, active merchant-owned product, same-merchant PROPOSED_UNVERIFIED unit, audited persisted observation. Wrong product/unit returns generic 404; denied roles/other merchant 403; invalid body 400.
- Security permits only exactly authenticated POST to historical observations; static bearer-only CSRF exemption, OpenAPI request/receipt schemas and controller/contract tests added. `FAC_POS_INTERNAL_STOCK_COUNT_PROPOSAL_ENABLED` stays default OFF. Append-only observation is NOT current, available or reserved stock, and MUST NOT be automatically retried if HTTP result is ambiguous.
- Local Java25/Maven/PostgreSQL NOT RUN. Exact PR-head full backend Verify CI required; Android, device, merchant acceptance and staging NOT RUN. [Session](docs/agent/sessions/2026-12-06-pos-arch-003-stock-count-create-backend.md).

## 2026-12-06 | POS-ARCH-003 B1.18 merchant-wide UNVERIFIED unit proposal GET

- Partial [backend #178](https://github.com/kemallaydn/fac-pos-backend/issues/178), mobile counterpart #327. Exposes `GET /api/v1/internal-unit-proposals` (bounded 0..1000 page, 1..50 limit) and `GET /api/v1/internal-unit-proposals/{id}` under existing separately default-OFF `fac.pos.catalog.internal-unit-proposal-enabled`.
- Only verified OWNER/MANAGER with store MANAGE_CATALOG via existing `InternalUnitDefinitionProposalService`. Unit proposals are merchant-wide master evidence: an authorized store can view entries originating in a different store of the **same merchant**, never another merchant. Responses include only `PROPOSED_UNVERIFIED`, code/dimension/precision as operator proposals, with `Cache-Control:no-store`; strict 401/403/404 and invalid pagination 400.
- No unit approval/certification, calibrated scale, conversion, current/sellable stock, money/tax/quote/payment authority. No writes, migration, live Kasa integration, ERP or production flag changes. OpenAPI source, GET-only security and controller/contract tests added.
- Source-only local Java25/PostgreSQL tests NOT RUN. GitHub exact PR-head full backend Verify and security review required before merge; actual staging/device/unit policy acceptance NOT RUN.
- [Session](docs/agent/sessions/2026-12-06-pos-arch-003-unit-read-backend.md).

## 2026-12-06 | POS-ARCH-003 B1.15 historical UNVERIFIED stock-count read API

- Partial [backend #178](https://github.com/kemallaydn/fac-pos-backend/issues/178), related [mobile #327](https://github.com/kemallaydn/fac-pos-mobile/issues/327). The existing V47 `InternalStockCountProposalService` already supports MANAGE_CATALOG authorized, merchant+store scoped read/list for **PROPOSED_UNVERIFIED** observational history.
- New default-OFF `InternalStockCountProposalReadController` exposes **GET** `/api/v1/internal-stock-count-proposals` (bounded page/limit) and `/api/v1/internal-stock-count-proposals/{id}` (exact observation). No-store, verified actor before service, authorization before DB. Wrong store/unavailable entries return 404, no cross-store detail. HTTP security admits only authenticated GET; no write routes.
- Contract documents strictly historical observation fields `quantityAtoms` and `unitProposalId`, not current or sellable stock; no stock balance, availability, reservations or approval. OpenAPI + controller + reflection negative tests added. Existing `fac.pos.inventory.stock-count-proposal-enabled` remains default OFF. No migrations or financial/cashier/provider integration.
- Local Maven/Java/PostgreSQL NOT RUN. Exact PR-head backend Verify Java25/PostgreSQL16 full suite required before merge; real Android, merchant, staging or device acceptance NOT RUN. [Session](docs/agent/sessions/2026-12-06-pos-arch-003-stock-count-read-backend.md).

## 2026-12-06 | POS-ARCH-003 B1.13 — authenticated UNVERIFIED category submissions

- Partial [backend #178](https://github.com/kemallaydn/fac-pos-backend/issues/178); related [mobile #327](https://github.com/kemallaydn/fac-pos-mobile/issues/327).
- New `InternalCategoryProposalWriteController` exposes only default-OFF merchant/store `POST /api/v1/internal-category-proposals` and `POST /api/v1/internal-category-proposals/products/{productId}`. Strict JSON body field allowlists and UUID validation; actor from verified identity only; service requires `MANAGE_CATALOG` before database interaction. Responses 201 `no-store` and status `PROPOSED_UNVERIFIED`; duplicate key/pair 409, unavailable product/category 404, malformed requests 400.
- Uses previously tested `InternalProductCategoryProposalService` transaction/audit and Flyway V48 tenant references; no new migration. Adds explicit POST bearer authorization + CSRF exemption, OpenAPI v1 with strict request schemas, controller/contract tests. No published category, live price/stock/tax, financial or cashier routing.
- Source PR HEAD CI Java25 + PostgreSQL16 required; at PR creation NOT RUN. Physical devices/staging/merchant acceptance NOT RUN. Production `FAC_POS_INTERNAL_CATEGORY_PROPOSAL_ENABLED` remains false.
- [Session](docs/agent/sessions/2026-12-06-pos-arch-003-category-submission-backend.md).

## 2026-12-05 | POS-ARCH-003 B1.12 read-only UNVERIFIED category history API

- Partial [backend #178](https://github.com/kemallaydn/fac-pos-backend/issues/178), mobile counterpart [#327](https://github.com/kemallaydn/fac-pos-mobile/issues/327). New `InternalCategoryProposalReadController` adds two manager-only GETs for merchant-wide category proposal history and product-category association proposals. Both expose only `PROPOSED_UNVERIFIED` status, require verified principal + service-level `MANAGE_CATALOG` store scope, bounded page/limit and `no-store`.
- Security admits only these exact read-only paths; all writes to them remain denied. Existing `fac.pos.catalog.internal-category-proposal-enabled` stays **default OFF**; this is NOT category approval/publication, cashier routing, price, stock, quote or payment activation.
- Controller unit tests and OpenAPI annotation/response contract checks added; existing PostgreSQL16 V48 tenant isolation/service tests remain unchanged.
- At PR creation local Maven/Java25/PostgreSQL NOT RUN; exact PR-head backend Verify CI required before merge. Physical devices, authenticated staging, approved category governance and operator acceptance NOT RUN.
- [Session checkpoint](docs/agent/sessions/2026-12-05-pos-arch-003-category-proposal-reads-backend.md). Backend product search #238 and mobile counterpart #346 are separate dependencies and must pass their own exact-head CI.

## 2026-12-05 | User correction: external ERP source B3 is withdrawn

- User rejected external ERP work carried over from the wrong conversation. The prior erroneous #230–#234 code was reverted by #235, and this follow-up cleanup removes the earlier B3.1–B3.6 source-policy proposal/review/outage/external-evidence application module, source-only tests and six `fac.pos.sources` feature flags from #224–#229.
- Historical V49/V50/V51 Flyway migration SQL remains on disk to preserve schema checksums, upgrade order and databases that may already contain these restricted tables. These historical tables have no application-side B3 writers/readers. A production schema-drop migration was NOT made, to avoid destructive data loss.
- Existing POS internal catalog/categories, pricing, stock count, sale/payment safety and optional **legacy PMS getItem catalog identity** connector were not part of the B3 rollback. The PMS lookup is not ERP price/stock activation; it remains disabled and separate.
- POS-ARCH-003 EXTERNAL/HYBRID plan is WITHDRAWN in its ADR and related engineering docs. Backend source removal requires exact-head Java25/PostgreSQL16 CI before merging; no production release is asserted.

## 2026-12-05 | User-directed rollback of incorrectly routed ERP evidence work

- The user clarified that the ERP-related continuation was pasted into the wrong POS conversation. The subsequent assistant-authored backend PRs **#230–#234** (B3.7a–d and B3.8) are being reversed in a traceable rollback PR, without rewriting `main` history.
- Their newly added source-only external artifact custody, detached signature, ERP staging matrix and joined evidence chain files/docs/tests were removed; the modified B3.6 digest and assessment service were restored to their **pre-#230** state. This rollback does not modify the mobile repository, POS cashier functionality, earlier independent backend work through **#229**, or the existing backend #178 / mobile #327 issue records.
- No ERP production keys, real object storage or live staging were ever deployed by #230–#234. Source configuration/financial/payment flags are not enabled by this rollback. Java25/PostgreSQL16 CI must pass on the rollback PR exact HEAD before merge.

## POS-ARCH-003 B3.6a | Bounded provider artifact byte-digest assessment (2026-12-05)

- Partial backend epic #178/mobile #327: introduces pure streaming `ExternalEvidenceDigestAssessment` to compute SHA-256 on **actual bytes** from a test fixture or future trusted backend artifact port, capped at 1 MiB and returning explicit match-unattested, mismatch, empty, oversized or read-failed. Match means only **CONTENT_HASH_MATCHED_UNATTESTED**, never authentic provider origin/signature/contract readiness.
- New `ExternalEvidenceArtifactPort` defines exact tenant/store/proposal/version/submission/provider/digest lookup; **no production port implementation**, URL or arbitrary file path is provided. A separately default-OFF `ExternalEvidenceArtifactAssessmentService` requires a distinct authorized OWNER, validates exact V51/V49 EXTERNAL scope, declared validity and full artifact origin key; no persisted result/approval or financial/source side effect. Enabling it without a trusted port fails startup rather than silently trusting caller-supplied bytes.
- Unit tests, fake in-memory port and PostgreSQL16 Testcontainers verify SHA256, bounds, I/O, nonowner/self-review denial, exact store and provider binding, expired declarations and no metadata mutation. Production flag hard OFF and service/port bean absent; existing V51 migration unchanged. Local tests NOT RUN; exact-head CI Java25/full PostgreSQL16 SUCCESS required. Genuine provider artifact custody/signature, staging/contract certification, active source CAS, prices, inventory, PSP/fiscal/device remain OPEN.

## POS-ARCH-003 B3.5a | Unverified EXTERNAL provider evidence metadata (2026-12-05)

- Partial backend epic #178 / mobile epic #327. Additive Flyway V51 stores only **SUBMITTED_UNVERIFIED** sanitized metadata for exact V49 EXTERNAL merchant/store/capability/provider/candidate revision: enumerated contract artifact category, declared contract version, claimed SHA-256 digest, bounded case reference and expiry. Composite scoped FK, mandatory EXTERNAL provider-key comparison trigger, immutable SQL guard and duplicate-digest uniqueness; no documents, URLs, raw payloads, credentials or active policy.
- Separately default-OFF `ExternalProviderEvidenceSubmissionService` requires authenticated OWNER / MANAGE_CATALOG, rejects mismatched INTERNAL/candidate/provider/version, future/expired/long-lived claims, appends audit in the same transaction and offers bounded store-scoped historical metadata reads. Verdict strictly **UNVERIFIED_NOT_ADMISSIBLE**. A caller-entered digest is not a verified file, independent attestation, real staging result or readiness proof.
- Java Mockito and PostgreSQL16 Testcontainers regressions cover tenant/store mismatch, direct SQL forgery, duplicate digest, roles, audit, trigger immutability and exact variant bindings. Production profile hard OFF, app DB no INSERT/UPDATE, V51 Flyway migration boundary and static default-off checks added. Local tests NOT RUN; require exact-head Java25 / full PostgreSQL CI SUCCESS. B3 approval CAS/source routing, B4 provider fixture/security validation, price/stock/payment/fiscal/hardware acceptance remain OPEN.

## POS-ARCH-003 B3.4a | Unverified candidate outage/HOLD diagnostic (2026-12-05)

- Partial backend #178/mobile #327: pure `SourceCandidateFailureAssessment` contract encodes provider-not-configured, TLS/auth rejection, timeout, rate limiting, transport UNKNOWN, invalid/stale/cross-scope data and unverified response for all V49 candidate capabilities. Explicit UNKNOWN, HOLD and SOURCE_UNAVAILABLE; no fallback, payable quote, stock reservation/commit, payment or automatic command replay can ever be authorized.
- Separate default-OFF and production hard-OFF `SourceCandidateOutageAssessmentService` accepts only an OWNER with `MANAGE_CATALOG`, reads one exact merchant/store V49 `PROPOSED_UNVERIFIED` candidate and maps an *untrusted* observation into a fail-closed diagnostic. No runtime resolver, provider HTTP/SDK, price/stock integration, approval, certified evidence or endpoint. Existing V49/V50 migrations unchanged.
- Added exhaustive 80-state pure-matrix checks, Mockito scope/role tests and PostgreSQL16 Testcontainers tenant/store/audit-no-write regressions, YAML default-off and production bean-absence tests. Local tests NOT RUN; require exact-head Java25 and complete PostgreSQL16 CI green. B3/B4 and hardware/PSP/TMS/fiscal acceptance gates remain OPEN.

## POS-ARCH-003 B3.3 | Review-only claim CAS, NOT source approval (2026-12-05)

- Partial backend #178/mobile #327. V50 records immutable store/capability/source-proposal **UNVERIFIED_REVIEW_CLAIM** records tied by composite tenant/store/capability/proposal/version FK to V49; a separate PostgreSQL review-revision head provides atomic expected-version compare-and-swap and replay rejection. Claims have a strictly formatted external case *tracking ID* only, not independently verified evidence.
- Separately default-OFF `SourcePolicyReviewClaimService` requires authenticated OWNER distinct from the original proposing actor, checks exact candidate version, writes claim and audit in the same transaction. Postgres trigger blocks self-review or mutation via raw SQL. The receipt verdict is always **NOT_APPROVED_NOT_ACTIVATABLE**; review revision is not an active source-policy revision.
- Java/Mockito and PostgreSQL Testcontainers regressions include stale CAS, two-owner separation, wrong tenant/store/version, immutable SQL and audit. Production profile forces OFF, runtime lacks INSERT/UPDATE privilege, migration boundary expects Flyway V50. Local tests NOT RUN; require exact PR head Java25/PostgreSQL16 SUCCESS before merge. Provider attestation, active source switch, price/stock/quote, real payment/fiscal release remain OPEN.

## POS-ARCH-003 B3.2 | Fail-closed source policy proposal diagnostics (2026-12-05)

- Backend epic #178 / mobile #327 partial: separate default-OFF `SourcePolicyReadinessService` evaluates one **unverified** V49 proposal via verified OWNER/MANAGE_CATALOG and exact merchant/store/capability bounded 250-row repeatable-read snapshot. Half-open time-window overlap, newer/duplicate proposal revision, future/expired window, external provider readiness unverified and incomplete snapshot are explicitly diagnosed.
- Verdict is **always NOT_APPROVED_NOT_ACTIVATABLE**. Readiness diagnostics are never approved source policy, provider certification, money/stock authority, route selection, automatic fallback or release gate. No HTTP endpoint or Flyway migration; V49 schema unchanged.
- Added unit + PostgreSQL16 integration tests and production hard-OFF/service-bean absence assertion. Local tests NOT RUN. Require exact PR-head Java25 and full PostgreSQL CI SUCCESS before squash. B3 policy admission, CAS, approved provider readiness, inventory, quote, PSP/TMS/fiscal remain OPEN.

## POS-ARCH-003 B3.1 | Store capability source policy proposals (2026-12-05)

- Partial [backend epic #178](https://github.com/kemallaydn/fac-pos-backend/issues/178), mobile #327. V49 records **immutable PROPOSED_UNVERIFIED** source candidates with exact merchant/store/capability/revision, effective interval, operator identity and INTERNAL or EXTERNAL provider-key syntax. PostgreSQL enforces tenant/store/member FKs, unique revision, date/source/version constraints. HYBRID is per-capability ownership, not a third source writer.
- `SourcePolicyProposalService` is separately default-OFF and production hard-OFF. Only an authenticated OWNER (after MANAGE_CATALOG authorization) can propose/read/list bounded store-specific history; transactional audit on creation. No endpoint, active policy resolver, price/stock switch, fallback, external credentials, quote, payment or fiscal authority.
- Mockito and PostgreSQL 16 tests cover OWNER/MANAGER/CASHIER boundaries, store+tenant isolation, malformed provider strings, INTERNAL provider exclusion, duplicate version, invalid intervals and database constraints. Production migration boundary now expects V49 and denies runtime INSERT/UPDATE. Local tests NOT RUN; exact-head Java25/PostgreSQL CI required. Backend B3 still OPEN until approval, CAS/switch, readiness and fallback invariants are proven.

## POS-ARCH-003 B1.11 | Merchant product category proposals (2026-12-05)

- Partial backend epic [#178](https://github.com/kemallaydn/fac-pos-backend/issues/178). Additive Flyway V48 introduces merchant-scoped category proposals and product/category association proposals, with composite merchant FKs, exact unique codes/pairs, store/actor provenance, `PROPOSED_UNVERIFIED` constraints and bounded history indexes. No live taxonomy authority or sale routing.
- Separate default-OFF `fac.pos.catalog.internal-category-proposal-enabled` service requires `MANAGE_CATALOG` and audits each append-only proposal. Category/master identity is merchant-wide; only active same-merchant products can be linked. Mockito and PostgreSQL Testcontainers cover cashier denial, foreign product/category/store FKs, duplicates, tenant isolation and cross-store authorized read.
- Production explicitly forces OFF and separate migration-boundary assertions require V48 and reject runtime INSERT. Local tests NOT RUN; exact-head Java25/PostgreSQL CI needed. Parent #178, mobile #327 and approved unit/price/inventory/fiscal/provider gates remain OPEN.

## POS-ARCH-003 B1.10 | Unverified store stock count proposals (2026-12-05)

- Partial [backend epic #178](https://github.com/kemallaydn/fac-pos-backend/issues/178), [PR #222](https://github.com/kemallaydn/fac-pos-backend/pull/222): additive Flyway V47, merchant/store-scoped product + proposed-unit FKs, bounded nonnegative exact count atoms, append-only service observations, MANAGE_CATALOG permissions, audit and exact store isolation. Unit and PostgreSQL integration regressions are included.
- Service is default OFF (`fac.pos.inventory.stock-count-proposal-enabled`); no HTTP endpoint, authoritative stock balance, inventory adjustment/reservation, certified units, price/quote, PSP/TMS/fiscal or provider fallback. Local tests NOT RUN; **exact PR HEAD Java25/PostgreSQL Testcontainers CI SUCCESS required**. Parent #178 and mobile #327 remain OPEN.

## LEG-143 | Safe HTTP request correlation (2026-12-03)

- Partial scoped [backend issue #146](https://github.com/kemallaydn/fac-pos-backend/issues/146): server-generated per-servlet-request UUIDv4 `X-Request-Id` + scoped SLF4J MDC, ignored untrusted caller ID, strict finally cleanup; 200/401 integration and unit regressions. No financial/provider/TMS correlation or HTTP status change. Docs: `docs/LEG_143_HTTP_REQUEST_CORRELATION.md`. Source-only partial, external acceptance OPEN.
- At PR authoring: Java25/Postgres16 local NOT RUN; exact-head CI required. No production provider/payment flags enabled; #207 stays OPEN.

## POS-ARCH-003 B1.9c | PostgreSQL reduced-ratio constraint V46 (2026-12-03)

- Scoped [backend issue #218](https://github.com/kemallaydn/fac-pos-backend/issues/218), follow-up to completed #214: V45 misleading positivity-only `ck_unit_conversion_reduced` fixed by additive Flyway V46 using PostgreSQL 16 bigint `gcd(numerator, denominator)=1`; migration checks historical rows and does not repair anything. Direct SQL tests reject 2/4 and accept exact 2/3, assert failed update and high-range 1e12/1; production role remains unable to INSERT and Flyway max 46. No new HTTP, price, inventory, fiscal, or approval authority.
- At PR authoring: local Java/PostgreSQL NOT RUN; full exact-head CI mandatory before merge. External legal issuer/metrology #207 and parent #178 remain OPEN.

## POS-ARCH-003 B1.9b | Graph cycle guard follow-up (2026-12-02)
- Under scoped #214: conservative no-cycle forest validator + merchant row serialization on candidate insert. Same merchant full graph bounded to 2000 edges, >2000 fail closed. Separate source tests and PostgreSQL integration cycle test. No legal/unit approval, no price/stock/checkout, production OFF. Exact-head CI must pass before merge.

## POS-ARCH-003 B1.9b | Explicit unverified rational unit conversion candidates (2026-12-02)

- Backend scoped issue #214, partial backend epic #178. New V45 merchant-bound canonical unordered unit pair conversion candidate ledger, strict ratio limits/reduction, exact BigInteger arithmetic, same proposed dimension, MANAGE_CATALOG role, audit, no HTTP. Default and production OFF. Source tests added. See docs/POS_ARCH_003_B19B_UNIT_CONVERSION_CANDIDATES.md.
- No approved conversion, graph consistency/authority, Kasa/stock/tax/price activation, legal source #207 or device acceptance. Full Java25/PostgreSQL16 exact PR head CI required. Current status: in development.

## POS-ARCH-003 B1.9a | Tenant-bound proposed unit identity, no conversion authority (2026-12-02)

- Scoped [backend #212](https://github.com/kemallaydn/fac-pos-backend/issues/212): Flyway V44 immutable merchant-wide `unit_code`, COUNT/MASS/VOLUME and fractional digits proposal metadata, unique canonical unit per merchant, true merchant/store+membership FK, only PROPOSED_UNVERIFIED. Source-only `InternalUnitDefinitionProposalService` requires active MANAGE_CATALOG actor, default OFF and production hard OFF; tenant-filtered bounded read/list, audited transaction, no HTTP/mobile. Unit tests and PostgreSQL16 scenarios for duplicate/tenant/auth/SQL checks/audit rollback and production migration 44/no INSERT. [Contract](docs/POS_ARCH_003_B19A_INTERNAL_UNIT_PROPOSALS.md).
- Local Maven NOT RUN; exact PR-head Java25/PostgreSQL16 CI required before merge. No official verified unit, conversion ratio, product unit mapping, price/tax, stock, weighted barcode, real quote, Kasa or provider/fiscal activation. Backend #178/mobile #327 and external #207 OPEN.

## POS-ARCH-003 B1.8e.2d | Historical review/evidence version DB tie (2026-12-02)

- Scoped [backend #210](https://github.com/kemallaydn/fac-pos-backend/issues/210) under backend epic #178/mobile epic #327. Flyway V43 validates that V39 unverified claim `draft_version` matches exactly its V38 historical PROPOSED review snapshot, in addition to scoped merchant/store/proposal ID. A direct SQL forged child or historical parent version rewrite is denied; current V37 DRAFT still legitimately changes under CAS. [Contract](docs/POS_ARCH_003_B18E2D_V43_PROPOSAL_EVIDENCE_VERSION.md).
- PostgreSQL16 Testcontainers source-written tests plus production migration max 43/convalidated FK. Local Maven NOT RUN; exact PR-head Java25/PostgreSQL CI required before squash. B1.8b readiness BLOCKED unchanged; independently authenticated source/issuer & merchant/legal tax policy #207 remain OPEN. No Kasa, mobile, approved prices, inventory, signed quotes, PSP/TMS/fiscal or production activation.

## POS-ARCH-003 B1.8e.2c | DB-bound evidence metadata chain (2026-12-02)

- Scoped [backend #208](https://github.com/kemallaydn/fac-pos-backend/issues/208): PostgreSQL Flyway V42 adds **validated exact-identity FKs**, not only scoped claim UUID. V40 duplicate SHA-256+submitter and V41 duplicate claim version+SHA-256+submitter must match V39, preventing direct SQL tampering or forged diagnostics. No data rewrite; migration fails if historical rows disagree. PostgreSQL16 Testcontainers checks direct forged INSERT/UPDATE and parent V39 mutation rejection, legitimate service/audit and perpetually BLOCKED readiness. Production migration version 42 and convalidated FK checks. [Contract](docs/POS_ARCH_003_B18E2C_V42_EXACT_CLAIM_IDENTITY.md).
- Local Maven NOT RUN through GitHub editor. Exact PR HEAD Java25/Postgres CI SUCCESS required to merge. Still no independently authenticated official issuer, VAT/rounding/unit/currency approval, pricebook, stock/quote, provider/fiscal or production activation. External blocker #207/backend epic #178/mobile #327 OPEN.

## POS-ARCH-003 B1.8e.2b | Offline candidate key scope + revocation guard (2026-12-02)

- Scoped [backend #205](https://github.com/kemallaydn/fac-pos-backend/issues/205) under parent #203/#178 and mobile #327. Pure Java immutable catalog denies unknown/duplicate/revoked/out-of-window/out-of-merchant-or-category Ed25519 key candidates; compares the signed envelope to a trusted V39/V41 claim snapshot before existing detached Ed25519 math verification. Still **NOT an official issuer trust source**; even a correct signature yields `SIGNATURE_VALID_POLICY_UNVERIFIED`. [Contract](docs/POS_ARCH_003_B18E2B_ISSUER_CANDIDATE_POLICY.md).
- No API, Spring bean, migration, mobile, provider, Kasa, tax rule or price authority. Tests authored for scope/version/digest replay, forged candidate, revocation/expiry, wrong alg and mutable grants; local JVM NOT RUN, require same-head Java25/Postgres CI. Parent #203/#178/#327 OPEN; V41 source remains OFF in production, B1.8b BLOCKED.

## POS-ARCH-003 B1.8e.2a | Ed25519 detached signature format (2026-12-02)

- After B1.8e.1 PR #202 merged with **650/650 PostgreSQL PASS** at `907831a2bb02e9330b35c6a0c5ee7af1d3c047ae`, partial [issue #203](https://github.com/kemallaydn/fac-pos-backend/issues/203) introduces pure source-only versioned canonical message + Ed25519 verifier, mathematically authenticates signature under a provisioned key but **not official issuer authenticity**, VAT/legal approval, price, quote, or stock. No new Flyway, Spring service, HTTP or mobile. [Contract](docs/POS_ARCH_003_B18E2A_DETACHED_SIGNATURE_BOUNDARY.md).
- Unit tests written; local Maven NOT RUN, full exact PR head Java25/PostgreSQL CI required before merge. Separate authority trust registry, revocation, legal verifications remain OPEN; B1.8b stays BLOCKED. Parent backend #178/mobile #327 OPEN.

## POS-ARCH-003 B1.8e.1 | Source-only encrypted evidence vault (2026-12-02)

- Scoped [backend #201](https://github.com/kemallaydn/fac-pos-backend/issues/201) under backend epic #178 and mobile epic #327. V41 scoped AES-256-GCM bytea with 12-byte random nonce, 16-byte tag, 2MiB max and server-held independent key; original claimant attaches matching bytes, independent OWNER checks via V40 integrity. Append-only audit and Postgres FK/duplicate constraints; prod/runtime restricted, default/production OFF. [Contract](docs/POS_ARCH_003_B18E1_ENCRYPTED_EVIDENCE_VAULT.md). JVM/PostgreSQL tests authored; local Maven NOT RUN, require CI exact PR-head before merge.
- No public intake, signed issuer or legal approval; B1.8b readiness remains BLOCKED, Kasa/quote/stock/payments untouched.

## POS-ARCH-003 B1.8d | Independent OWNER-only digest integrity (2026-12-02)

- Scope [backend #199](https://github.com/kemallaydn/fac-pos-backend/issues/199), partial backend epic #178/mobile epic #327. V40 `pos_internal_price_policy_integrity_findings` stores bounded, independent OWNER/server-computed SHA-256 comparison findings as `INTEGRITY_ONLY` with outcomes MATCHED_UNVERIFIED / MISMATCH; separate reviewer != claim submitter, strict scoped composite FK, unique review and transactional audit. No issuer authenticity or legal approval. Source-only, separately default-OFF and production hard OFF. [Contract](docs/POS_ARCH_003_B18D_POLICY_INTEGRITY_FINDINGS.md).
- Mock/real PostgreSQL16 tests authored; local Maven NOT RUN through GitHub editor. Exact PR-head Java25/Postgres CI SUCCESS required before merge. Existing B1.8b BLOCKED remains unchanged; live price, current quote, inventory and fiscal/payment behavior untouched.

## POS-ARCH-003 B1.8c | Unverified policy fingerprint claim ledger (2026-12-02)

- Scoped [backend #197](https://github.com/kemallaydn/fac-pos-backend/issues/197), partial backend epic #178/mobile epic #327. Flyway V39 stores five category-specific, tenant/store/proposal-linked immutable **SUBMITTED_UNVERIFIED** SHA-256 fingerprint claims with actor/UTC audit. No raw documents, signatures, provider keys or legal approval. Separately default-OFF internal service checks current OWNER/MANAGER permission, active product and exact existing V38/V37 review/draft match, audit transaction and duplicate scope rejection. [Contract](docs/POS_ARCH_003_B18C_POLICY_EVIDENCE_CLAIMS.md).
- Unit and PostgreSQL16 tests written; local Maven NOT RUN through GitHub connector. Mandatory exact PR-head Java25/PostgreSQL CI before merge. B1.8b diagnostic remains perpetually BLOCKED until independent proof + authorized policy and price publication implemented; no Kasa/PSP/fiscal/stock/production activation.

## POS-ARCH-003 B1.8b | BLOCKED admin review readiness diagnostics (2026-12-02)

- Scoped [backend #195](https://github.com/kemallaydn/fac-pos-backend/issues/195), after B1.8a #194 merged. GET-only separately default-OFF owner/manager diagnostic comparing active V37 price DRAFT and V38 immutable PROPOSED snapshot. Always returns `BLOCKED` and missing five independent approvals, plus draft staleness/proposed window mismatches. Never exposes price, VAT, stock, quote or approval writes. [Contract](docs/POS_ARCH_003_B18B_REVIEW_READINESS.md). Strict JWT/tenant/store, OpenAPI and real PostgreSQL16 tests written; local Maven NOT RUN before CI.
- Production gate remains OFF, no DB migration or mobile changes. Genuine policy approval, price publication, actual quote/stock/provider/fiscal/staging/device gates still missing. Backend #178/mobile #327 OPEN.

## POS-ARCH-003 B1.8a | Unapproved versioned price review proposal (2026-12-02)

- Scoped [backend #193](https://github.com/kemallaydn/fac-pos-backend/issues/193) after merged B1.7 #192. V38 proposed-only immutable tax/rounding/unit/validity review snapshot stores exact V37 draft-version and amount, composite scoped FK, append-only audit and separately default-OFF server-internal `InternalPriceReviewProposalService`. **No approved/effective price, tax, stock, public API or checkout**. [Contract](docs/POS_ARCH_003_B18A_PRICE_REVIEW_PROPOSALS.md).
- Unit and PostgreSQL16 Testcontainers source tests authored; local Maven NOT RUN. Full exact PR-head Java25/Postgres CI required before merge. Production app role denied INSERT and service OFF; backend #178 and mobile #327 remain OPEN.

## POS-ARCH-003 B1.7 | Store price DRAFT admin HTTP (2026-12-02)

- [Scoped backend #191](https://github.com/kemallaydn/fac-pos-backend/issues/191), under epic [#178](https://github.com/kemallaydn/fac-pos-backend/issues/178), after B1.6 #190 full 576/576 green and merge. Default-OFF JWT authenticated OWNER/MANAGER create/read/versioned-PATCH of unapproved price DRAFT; strict request allowed fields, canonical **decimal string** long amount and version, no-store 201/200, 400/401/403/404/409, service CAS+audit. Existing M1–M3 mobile contracts untouched. [Detailed route and safety contract](docs/POS_ARCH_003_B17_PRICE_DRAFT_ADMIN_HTTP.md).
- Unit + real JWT/MockMvc/PostgreSQL16 integration, versioned OpenAPI/reflection and default-OFF/production profile tests authored; local Maven NOT RUN, exact PR HEAD CI mandatory.
- No published price, approved currency/tax/rounding/unit validity, stock ledger, quote/sale/PSP/TMS/fiscal, EXTERNAL/HYBRID source policy or production activation. Backend #178/mobile #327 OPEN.

## POS-ARCH-003 B1.6 | Store-scoped INTERNAL price DRAFT source (2026-12-02)

- Scoped [issue #189](https://github.com/kemallaydn/fac-pos-backend/issues/189), partial [backend epic #178](https://github.com/kemallaydn/fac-pos-backend/issues/178): new Flyway V37 draft-only integer minor-unit records with merchant+store+product composite FKs and uniqueness, explicit unapproved uppercase currencyCode and 0–3 minorDigits, @Version CAS, admin-only default-OFF `InternalPriceDraftService` create/read/revise and transactional audit. [Contract](docs/POS_ARCH_003_B16_STORE_PRICE_DRAFTS.md).
- Direct unit and real PostgreSQL16 Testcontainers tests for active product, OWNER/MANAGER permission, schema FKs, stale conflicts, merchant/store isolation and audit rollback; local Maven NOT RUN; full exact PR-head Java25/Postgres CI required before merge/issue closure.
- No new REST/mobile API, published price, effective tax/rounding/unit/currency policy, inventory ledger, signed quote, external/hybrid routing, PSP/TMS/fiscal device or production feature enablement. Backend #178 and mobile #327 OPEN.

## POS-ARCH-003 B1.5 | Verified-version INTERNAL product admin API (2026-12-02)

- Scoped [#187](https://github.com/kemallaydn/fac-pos-backend/issues/187) under still-open backend epic [#178](https://github.com/kemallaydn/fac-pos-backend/issues/178): default-OFF authenticated OWNER/MANAGER GET `/{productId}`, strict PATCH description and POST `/{productId}/disable`; explicit nonnegative integer expectedVersion, 200/no-store, 400/401/403/404/409, existing B1.2/B1.3 mobile DTOs unchanged. Backed by B1.4 transactional @Version+audit; [documented boundary](docs/POS_ARCH_003_B15_VERSIONED_PRODUCT_ADMIN_API.md).
- Direct controller unit, real JWT/MockMvc/PostgreSQL integration, default-OFF bean/mapping, versioned OpenAPI and annotation contract tests authored. Local Maven NOT RUN; exact PR HEAD full Java25/Postgres CI required before merge.
- No pricebook/stocks/unit/VAT/source override/provider/quote/payment/fiscal, production enablement, or mobile edit controls. Backend epic #178 and mobile epic #327 remain OPEN.

## POS-ARCH-003 B1.4 | INTERNAL product versioned edit/disable source (2026-12-02)

- [Scoped issue #185](https://github.com/kemallaydn/fac-pos-backend/issues/185) under [epic #178](https://github.com/kemallaydn/fac-pos-backend/issues/178): default-OFF internal-only `readAdminProduct/renameDescription/disableProduct`; OWNER/MANAGER `MANAGE_CATALOG`, merchant-scoped active lookup, explicit expectedVersion + JPA `@Version` CAS, audit/transaction rollback, immutable SKU/barcodes reserved after disable. [Detailed contract](docs/POS_ARCH_003_B14_INTERNAL_PRODUCT_MUTATIONS.md).
- Java unit + real PostgreSQL16 integration tests authored for stale mutation, tenant/role denial, inactive identity, uniqueness after disable and audit-failure rollback. Local Maven NOT RUN; exact-head Java25/PostgreSQL CI required.
- No new REST endpoint or mobile change, category/pricebooks/inventory/units/quotes/provider/payment/fiscal/production activation. B1.5 HTTP governance pending; parent #178 and mobile #327 remain OPEN.

## POS-ARCH-003 B1.3 | Admin-only INTERNAL product list (2026-12-01)

- Scoped [issue #183](https://github.com/kemallaydn/fac-pos-backend/issues/183) under still-open [multi-source backend epic #178](https://github.com/kemallaydn/fac-pos-backend/issues/178). Added default-OFF authenticated OWNER/MANAGER `GET /api/v1/internal-catalog/products`, merchant/store-scoped 1–50 product slices, page ≤1000 and deterministic `createdAt DESC,id DESC`, all exact sorted barcodes via a single tenant-scoped batch read, no-store 200, 400/401/403/404. [Contract and tests](docs/POS_ARCH_003_B13_INTERNAL_PRODUCT_LIST.md).
- Real signed JWT/PostgreSQL/MockMvc and unit/OpenAPI/default-OFF regressions authored. Local Maven/JUnit NOT RUN; exact-head Java25/Postgres/Testcontainers CI required before merge.
- No priced sale, stock, VAT, units, provider/external/hybrid authority, edit/disable UI, payment/fiscal/physical device or deployment activation. Backend #178 and mobile #327 remain OPEN.

## POS-ARCH-003 B1.2 | Default-OFF internal product registration API (2026-12-01)

- [Scoped issue #181](https://github.com/kemallaydn/fac-pos-backend/issues/181) under still-open [epic #178](https://github.com/kemallaydn/fac-pos-backend/issues/178). Internal product B1.1 (V36, issue #179) already merged, CI green. B1.2 adds default-OFF OWNER/MANAGER protected `POST /api/v1/internal-catalog/products` with strict field allowlist, exact barcode, verified JWT actor, 400/401/403/409, no-store 201. [Source contract and tests](docs/POS_ARCH_003_B12_INTERNAL_CATALOG_ADMIN_API.md).
- Real MockMvc/PostgreSQL tests and Java unit tests authored; local Maven/JUnit NOT RUN. CI exact-head Java25/Postgres/Testcontainers and OpenAPI test required before merge.
- No price, VAT, stock, external source fallback, signed quote, payment/PSP/fiscal, real device/provider acceptance, mobile admin screen or production rollout. All B1/B2/B3+ and mobile epic #327 remain OPEN.

## POS-ARCH-003 B1.1 | INTERNAL product identity storage (2026-12-01)

- Partial [implementation epic #178](https://github.com/kemallaydn/fac-pos-backend/issues/178), scoped [issue #179](https://github.com/kemallaydn/fac-pos-backend/issues/179): additive Flyway V36 tenant-keyed INTERNAL product/SKU and exact barcode tables, JPA repository and backend-internal default-OFF registration/read service, audited MANAGE_CATALOG owner/manager permission. [Detailed architecture](docs/POS_ARCH_003_B11_INTERNAL_CATALOG_IDENTITY_MASTER.md).
- Added unit/role and PostgreSQL 16 Testcontainers tests for exact leading-zero barcodes, tenant isolation and cross-tenant FK, duplicate SKU/barcode, invalid input and denied actors. Local Maven/JUnit NOT RUN at authoring; exact-head backend CI mandatory before merge.
- Product identity ONLY. No HTTP API/mobile integration, source policy, prices/stocks/tax/units, signed quote, payment/fiscal, external PMS credentials or device acceptance. Parent #178, financial #159/#161 and mobile #327 remain OPEN.

## POS-ARCH-003 | Accepted multi-source product direction (2026-12-01)

- **Documentation only**, tracked by [backend #176](https://github.com/kemallaydn/fac-pos-backend/issues/176) + [mobile #325](https://github.com/kemallaydn/fac-pos-mobile/issues/325). Single FAC POS backend/mobile, INTERNAL self-contained product/price/stock, optional EXTERNAL ERP/PMS, HYBRID only with explicit per-capability source-of-truth. [Canonical ADR](docs/POS_ARCH_003_MULTI_SOURCE_CATALOG_PRICING_INVENTORY.md) details scope, ownership, phase gates and the mobile companion.
- Current backend has read-only, default-OFF legacy PMS identity adapter and pure pricing/quantity foundations; **INTERNAL full catalog/price/stock CRUD and verified checkout, external provider approval and HYBRID routing are NOT DONE**. No Java, Flyway, API, secrets or feature flags changed by this doc milestone.
- Requires future provider/scanner/scale/PSP/fiscal acceptance and source policy/idempotency/reconciliation before real checkout. Backend #159/#161 remain OPEN; exact HEAD backend CI required for doc merge.

## POS-CAT-009 | Explicit-unit exact quantity conservation (2026-12-01)

- Partial provider-blocked [POS-CAT-006 #161](https://github.com/kemallaydn/fac-pos-backend/issues/161) and allocation [#159](https://github.com/kemallaydn/fac-pos-backend/issues/159), scoped by [issue #174](https://github.com/kemallaydn/fac-pos-backend/issues/174): pure `ProposedUnitTaggedConservation` wraps `ExactQuantity` with caller-explicit canonical `UnitTag`, refuses mixed units even for identical rational numbers, and reuses exact 500-part bounded conservation. No inferred PMS/legacy factor conversions, defaults or rounded financial quantities.
- JUnit tests cover 1/3+1/6 and 1/1000 split, mixed KG/G and AD/KG rejection, malformed tags, nulls, under/overallocation, 501 parts and list order preservation. Local Maven/Java tests NOT RUN at authoring; exact current PR HEAD Java25/PostgreSQL `FAC POS Backend Verify` SUCCESS required before merge.
- No API/DTO, persistence/Flyway, PMS provider, real unit/granularity, stock/price/VAT, quote/payment/fiscal/device/flags changes. Real scanner/scale, staging/approved provider fixtures, financial sign-off NOT RUN. Parents #161/#159 remain OPEN. Details: `docs/POS_CAT_009_PROPOSED_UNIT_TAGGED_CONSERVATION.md`, session `docs/agent/sessions/2026-12-01-pos-cat-009-unit-labelled-conservation-backend.md`.

> **CURRENT AGENT HANDOFF (POS-INT-009):** This is a historical engineering log, not a live dashboard. Before relying on any dated status below, read [SESSION_STATE.md](SESSION_STATE.md) and the latest `docs/agent/sessions/` record, then recheck GitHub main, PR head and CI in both repositories. Follow [SESSION_PROTOCOL.md](docs/agent/SESSION_PROTOCOL.md) for start/end writes; pending CI is not a PASS.

## POS-INT-008: AI backend handoff and cross-repo source/acceptance rules (authored 2026-11-28)

- Documentation-only [backend PR #167](https://github.com/kemallaydn/fac-pos-backend/pull/167) with companion [mobile PR #183](https://github.com/kemallaydn/fac-pos-mobile/pull/183): adds `AI_HANDOFF.md` and `docs/POS_BACKEND_DELIVERY_PLAYBOOK.md`, updates `AGENTS.md`, `ARCHITECTURE.md`, `IMPLEMENTATION_PLAN.md`. Covers 145-LEG issue-first migration, design/backend handoff, Java25/Postgres exact-head CI and provider/device/business acceptance. No Java, Flyway, API, feature flags or payment behavior changed.
- **Authoring-time state:** the PR/CI result and merge were not verified when written; check the live PR and current main. Source-model math, golden SAMPLE data, scanner, PMS, payment/fiscal and physical hardware acceptance must not be mislabeled production-ready.

## POS-PRICE-006: proposed UNPRICED-to-priced quantity conservation (2026-11-28)

- [Issue #162](https://github.com/kemallaydn/fac-pos-backend/issues/162) introduces pure `DraftQuoteQuantityConservation.requireConserved` to assert that each exact (barcode,stockCode) UNPRICED draft quantity equals the sum of one or more **distinct** quote row instances, including same-barcode price/tax split lines. Rejects missing/extra/mismatched identities, duplicate draft entries, nonpositive or unsafe quantities; JUnit keeps priced row instances and refund ordinals distinct.
- [Source/evidence and release gates](docs/POS_PRICE_006_QUANTITY_CONSERVATION.md): no change to strict `SaleQuoteArchive.store`, no issuer/price/stock signature, no checkout, payment or fiscal permission. Provider-approved split and golden fixtures remain OPEN in #159 and LEG-033/034/035/036. Exact-head Java25/PostgreSQL CI required.

## POS-PRICE-003: canonical display text from exact minor units (2026-11-28)

- [Issue #157](https://github.com/kemallaydn/fac-pos-backend/issues/157) adds a pure proposed `CanonicalMinorUnitText.format(long, CurrencyUnit)`. It renders **only nonnegative** long integer minor-unit values as exact canonical ASCII major-unit decimal text, with explicit 0–3 fractional digits and no floating-point, inferred currency or rounding.
- Roundtrip tests with `ExactMinorUnitAmount.parse` from dependency #156 cover 0, boundaries including `Long.MAX_VALUE`, and fail-closed negative/null cases. Documented under `docs/POS_PRICE_003_CANONICAL_MINOR_TEXT.md`; dependency #156 passed full Java 25/PostgreSQL CI and merged; this PR now targets `main` and still requires a separate green exact-head CI before merge. No provider price, VAT, stock, bank/fiscal operation, SDK or runtime financial activation.

## POS-PRICE-002: exact decimal / explicit currency scale boundary (2026-11-28)

- [Issue #155](https://github.com/kemallaydn/fac-pos-backend/issues/155) introduces pure `ExactMinorUnitAmount.parse(String, CurrencyUnit)`: converts only canonical fixed-scale ASCII **major-unit text** into exact nonnegative long minor units using explicit currency scale. No JS floating-point inference, implicit rounding, sign, grouping, exponent, overflow wrapping or price authority.
- JUnit tests cover TRY, USD, 0/1/3 fractional scales, long boundaries, ambiguous notation, invalid Unicode digits and overflow. This helper does **not** parse old `stockPrice.unitPrice` directly: authoritative PMS price units, store/seller rules, stock and KDV/rounding approval remain OPEN. See [boundary doc](docs/POS_PRICE_002_EXACT_MINOR_UNIT_BOUNDARY.md). Full exact-head Java 25/PostgreSQL CI required; no runtime endpoint or financial activation.

## POS-PRICE-001: preserve distinct quote rows for same barcode (2026-11-28)

- [Issue #153](https://github.com/kemallaydn/fac-pos-backend/issues/153): quote-level duplicate-barcode rejection was intentionally reversed after the exact-head CI exposed failing `ItemRefundLedgerTest`. Refunds legitimately distinguish rows by zero-based ordinal even when barcode, stockCode, price/quantity/tax/evidence differ. The old `Home/Small` dedup rule applies to product *lists*, not sale lines.
- `CanonicalSaleQuote.lineReference(index)` supplies a read-only quoteId + SHA-256 digest + row ordinal + identity/evidence metadata. It preserves old canonical V1 format, row order and existing item refund semantics; tests include duplicate-barcode roundtrip, references, boundaries and whole refund suite. **A hash is not authorization**. Real price/stock/tax, provider signatures and production payment remain CLOSED. See [contract note](docs/POS_PRICE_001_CANONICAL_QUOTE_IDENTITY.md). Exact-head CI required.

## POS-CAT-002: PMS FOUND description/mobile boundary validation (2026-11-28)

- [Issue #151](https://github.com/kemallaydn/fac-pos-backend/issues/151) adds fail-closed validation to `LegacyPmsCatalogMapper`: a `FOUND` item requires canonical barcode, nonblank stockCode (max 100), and nonblank description (max 300), matching Mobile `decodeCatalogIdentity`; malformed responses remain UNKNOWN. Exact old synthetic null/null barcode+stockCode stays NOT_FOUND.
- Tests characterize null, blank, wrong type, 100/101 and 300/301 boundaries, invalid barcode and Turkish Unicode, without fabricating price, tax or stock. [Contract note](docs/POS_CAT_002_CATALOG_ITEM_IDENTITY_PARITY.md). No provider activation. Full exact-head CI required. LEG-011 remains OPEN.

## POS-CAT-001: Legacy catalog list barcode-order characterization (2026-11-28)

- [Issue #149](https://github.com/kemallaydn/fac-pos-backend/issues/149) documents the observed `mobile-sales-new` Home product-list rule: cap first 1,500 **raw** flattened products, then preserve first barcode occurrence. New pure immutable `LegacyProductListBarcodeOrder` performs safe barcode validation and never returns price, tax, stock or payment authority; no endpoint or Spring bean.
- Java 25 tests cover truncation-before-dedup, stable leading-zero/exact-case ordering, first-occurrence immutability, malformed input. Exact-head CI still required at authoring; [LEG-018](https://github.com/kemallaydn/fac-pos-backend/issues/101) broader provider/category parity remains OPEN. See `docs/LEG_CAT_001_PRODUCT_LIST_BARCODE_ORDER.md`.

# FAC POS Backend | Project status

## Verified latest backend/mobile source and CI checkpoint — 2026-11-28 (Europe/Istanbul)

This is the **current observed code/CI state before the documentation-sync PR** and supersedes earlier dated authoring snapshots which still describe mobile #63–#66 as open or TLS tests as pending.

- Backend `main` `1ccf4cca19dfab5dc43220e330cab721bf971129`: [FAC POS Backend Verify run 46138347504](https://github.com/kemallaydn/fac-pos-backend/actions/runs/46138347504) **SUCCESS**, zero open backend PRs as of this pre-docs snapshot. The previously documented **453-test** inclusive Java 25/PostgreSQL suite was verified on the **earlier** `02bdde23ac9588db4f9744fb5c833de6282e535b` code baseline in [run 45787548525](https://github.com/kemallaydn/fac-pos-backend/actions/runs/45787548525); do not attach that exact count to the later SHA without fresh run-level proof.
- Mobile `main` `06f75bf8402000f73fe3b1eb104466a08926967f`: [source 46152065517](https://github.com/kemallaydn/fac-pos-mobile/actions/runs/46152065517) **SUCCESS**, [JS/Jest/HTTPS 46152065497](https://github.com/kemallaydn/fac-pos-mobile/actions/runs/46152065497) **SUCCESS**, zero open mobile PRs before docs sync.
- Mobile [#63 strict SAMPLE HTTPS recovery](https://github.com/kemallaydn/fac-pos-mobile/pull/63), [#66 Android release guard](https://github.com/kemallaydn/fac-pos-mobile/pull/66), [#69 day-close review](https://github.com/kemallaydn/fac-pos-mobile/pull/69) and [#70 native SQLite instrumentation source](https://github.com/kemallaydn/fac-pos-mobile/pull/70) are **MERGED**. Old stacked #64/#65 closed **unmerged** after replacement content was verified. The local SAMPLE TLS case uses strict, ephemeral, exact-leaf pinning; **10/10 trusted and 1/1 untrusted negative** passed. Native Android debug build last verified at post-#70 main SHA `216b163f82a8d8d39b156232759eebbef175ec94`, [run 46148431897](https://github.com/kemallaydn/fac-pos-mobile/actions/runs/46148431897) SUCCESS.
- **NOT verified or activated:** live authenticated staging E2E, staging CA chain, manual Android emulator process-death instrumentation, physical vendor POS devices, banking/payment/fiscal certification or production release. Backend independent HOLD coordinator and financial decision/release privileges remain dormant and **not** approved by these CI results.

See the shared [POS-INT-007 checkpoint](docs/POS_INT_007_CROSS_REPO_CHECKPOINT.md), updated with the same text in both repos. Earlier dated paragraphs below preserve their **authoring-time context**, not a live open-PR/CI dashboard.

---

## POS-INT-007: Cross-repo status and release checkpoint (2026-11-28)
- Shared exact-head PR/CI gate matrix, backend verified 453-test code baseline, Mac runner and Maven DNS blockers, Android process-death/staging/physical hardware gates are documented in [docs/POS_INT_007_CROSS_REPO_CHECKPOINT.md](docs/POS_INT_007_CROSS_REPO_CHECKPOINT.md). Documentation-only; no runtime flags, endpoints, payment, banking, fiscal, settlement, production release or certification changed. Mobile #63–#66 remain open at snapshot; require successful head checks before merge. Backend #88 and #89 are merged; no backend open PR.


## POS-INT-006: Verified backend integration checkpoint (2026-11-26)

- [POS-BE-063 / PR #88](https://github.com/kemallaydn/fac-pos-backend/pull/88) merged on 2026-11-26 at 11:57:14 Europe/Istanbul (08:57:14 UTC). Feature head `e0ea05a5e508b18014369d2f3b82ddcb07d5a884` is integrated at main commit `02bdde23ac9588db4f9744fb5c833de6282e535b`.
- The exact-main push [FAC POS Backend Verify run 45787548525](https://github.com/kemallaydn/fac-pos-backend/actions/runs/45787548525) and [verify job 139798058021](https://github.com/kemallaydn/fac-pos-backend/actions/runs/45787548525/job/139798058021) completed **SUCCESS** at 12:07:25 / 12:07:24 Europe/Istanbul (09:07:25 / 09:07:24 UTC). Java 25 compilation, the pre-Docker unit group (**108 tests**) and the complete Maven/PostgreSQL Testcontainers suite (**453 tests**) passed with zero failures, errors or skipped tests. The full suite includes the unit tests; these counts must not be added together.
- This checkpoint supersedes the POS-BE-063 authoring-time CI-pending statement and completes its internal implementation/verification milestone. The coordinator remains dormant; public decision admission, fresh independent reauthentication policy, production privileges, trusted provider evidence and actual financial/case/device release remain **OPEN**. No staging, physical-device or live-provider execution is established by this run. This documentation follow-up changes no runtime source, route, flag, grant or migration.

## POS-BE-063: Atomic independent-session HOLD review orchestration (2026-11-26)

- Adds a dormant internal coordinator that independently verifies both bearer proofs and fixes the original identity/session bindings for one synchronous call. Removes the raw-identity-only decision journal entry point; the package-private journal now requires fresh proof callbacks before locks, after locks and after decision+audit writes. Any detected token/session/permission/scope change rolls back the transaction. Exact replay revalidates authority without a new audit; new writes recheck request expiry and observation freshness before completion.
- Six coordinator unit and four new PostgreSQL integration cases cover proof revalidation, rollback after both inserts and unchanged OPEN/RESERVED/HOLD state. PR #88 is merged at `02bdde23ac9588db4f9744fb5c833de6282e535b`; exact-main run 45787548525 passed. Its logs report all six coordinator tests and all 15 cases in `ProviderReferenceVaultIntegrationTest` passing, within the 453-test complete suite. Local Java25/Maven/PostgreSQL execution was NOT RUN in the authoring workspace; the verified execution evidence is the linked CI job above. Source base remains `f8b7175b9b76a3beba8c38b870289180890c71c6`.
- No endpoint, bean, migration, enabled flag, production grant, provider operation or financial release. Recent password reauthentication, externally serialized revocation policy, live provider evidence and reviewed public admission remain OPEN. See [orchestration contract](docs/RECONCILIATION_REVIEW_ORCHESTRATION_V1.md).

## POS-BE-062: Independent review session admission (2026-11-25)

- Internal non-bean `ReconciliationReviewSessionAdmission` accepts two independently authenticated library principals, requires distinct identities and session IDs, and rechecks active identity/session binding before and after scoped admission. Five unit tests staged. Read-only IdentityLoginReviewSessionVerifier implemented against verified identity-login v1.0.0 IdentityStore/LoginSessionStore API, requiring exact active identity/session binding, finite expiry and no revocation; four additional unit cases staged. Independent bearer token verifier now validates published TokenService claims and exact session binding, expiry and revocation; four token regression cases staged. No password reauthentication, public decision endpoint, credential storage or financial effect; CI NOT RUN. Backend #85 merged at `359870dc`, #86 CI pending. Prepared on POS-BE-060 branch.

- POS-BE-061 hardening: startup role guard also denies table/column INSERT privileges on V33–V35 dormant journals and column-level UPDATE on immutable tables. PostgreSQL grant/revoke regressions staged; CI not run. Guarded production cannot enable the proposed request writer without a separately approved rollout and privilege policy.

## POS-BE-061: Default-off OWNER HOLD review request submission (2026-11-25)

- Adds exact bearer-only POST `/api/v1/sale-recovery/review-requests/{requestId}/submit` (six scope/evidence query UUIDs), same durable request ID replay and 409 for duplicate evidence/requester. Both recovery-status and reconciliation-request flags required, both false in production. OWNER restriction enforced inside existing sale lock transaction and rechecked; no reviewer supplied by client. No provider call, case closure, approval or release. Extends runtime DB privilege preflight to all V33–V35 immutable tables. OpenAPI and authorization/integration tests staged; CI NOT RUN. Prepared on POS-BE-060 branch without new PR.

## POS-BE-060: Historical reconciliation review requests (2026-11-25)

- Prepared on a separate branch while existing CI queue drains; no new PR yet. Default-off OWNER scoped GET returns exact OPEN case request history, own-request flag, archived decision or pending/expired state, bounded pages and reauthorization. Also includes exact request status GET by requestId, independent of page position. No actor identities, decision authority, provider I/O or release. OpenAPI, security and PostgreSQL regression cases staged; CI NOT RUN. Backend #79–82 merged; #83–84 superseded by cumulative #85, #86 dependent. Mobile #41–42 merged; #43–49 superseded by cumulative #50; runner pending.

## POS-BE-059: Exclusive immutable HOLD review decision (2026-11-25)

- V35 stores exactly one APPROVE_HOLD or REJECT decision per exact request. Two independently authenticated actors are rechecked after sale/request lock; requester must match the original durable actor, reviewer must be a distinct OWNER with REFUND and VIEW_REPORTS. Decision must be inside request expiry; positive HOLD acknowledgment additionally requires observation age <= five minutes. Exact same reviewer/decision replay returns the original timestamp; conflicting decision or scope denied. Audit appended atomically. PostgreSQL regression cases (both outcomes, expiry, stale evidence, replay, self-review and immutability) and production migration boundary updated. Internal non-bean only; no actual resolution, HTTP write, provider call or release. Exact-head CI pending.

## POS-BE-058: Durable HOLD review request (2026-11-25)

- V34 introduces immutable review requests for an exact archived evidence row and OPEN case, with OWNER/MANAGER + REFUND and VIEW_REPORTS rechecks under sale reservation lock. Same request ID and actor/evidence scope replays original expiry; a second ID for the same evidence/requester is rejected. Five-minute decision window is proposed; no renewal of an expired request against the same evidence. First insert and audit are atomic. PostgreSQL replay/authorization/immutability and production migration tests staged. Internal non-bean only, no public mutation, approval, closure, release or provider calls. Exact-head CI pending.

## POS-BE-057: Scoped reconciliation evidence history (2026-11-25)

- Separate GET `/api/v1/sale-recovery/evidence` under existing default/production-off recovery flag; OWNER with VIEW_REPORTS + REFUND, exact merchant/store/terminal/client transaction/case, reauthorization after one SQL observation. Bounded pages, historical HOLD metadata only; no evidence hashes, actor IDs or provider references. Valid empty page differs from 404. Offset pages may shift. OpenAPI, security and PostgreSQL tests staged; exact-head CI and mobile integration pending. No provider I/O, closure or device release.

## POS-BE-056: Immutable reconciliation evidence review journal (2026-11-25)

- V33 adds a scoped, append-only provider observation journal with dual-control actor IDs, exact case/sale/provider-binding FKs, unique binding/evidence digest, provider-specific status constraints and HOLD-only disposition. Independent local verifier port must attest provenance and binding; no real implementation registered. Freshness limited to five minutes (proposed); recheck admission, binding and time under sale reservation lock before insert; exact replay is idempotent, first insert and audit atomic. Four unit tests, PostgreSQL replay/immutability test and production migration boundary updated. No actual resolution, release, payment, provider call or runtime grants. CI NOT RUN at authoring. See `docs/RECONCILIATION_EVIDENCE_JOURNAL_V1.md`.

## POS-BE-055: Proposed dual-control reconciliation review admission (2026-11-25)

- Internal-only `ReconciliationReviewAdmission` checks two independently authenticated identities, distinct POS user IDs, OWNER/MANAGER requester and distinct OWNER reviewer, both REFUND and VIEW_REPORTS, exact OPEN case and RESERVED sale scope including terminal/client transaction; rechecks both permissions after reading. Historical terminal review does not authorize selling. Eight unit cases staged. No reusable authorization token, actual decision, evidence validation, provider lookup, HTTP route or state change. RBAC policy, independent authenticated provider evidence, atomic decision/audit, retention and device release remain OPEN. Exact-head CI pending. See `docs/RECONCILIATION_REVIEW_ADMISSION_V1.md`.

## POS-BE-054: Scoped reconciliation handoff (2026-11-25)

- Adds separate read-only GET `/api/v1/sale-recovery/reconciliation` under existing default/production-off recovery flag; exact merchant/store/terminal/client transaction lookup returns only matching OPEN case UUID, reason and time. OWNER/MANAGER + VIEW_REPORTS rechecked after SQL; historical terminals remain readable. Missing case is 404/unknown, never a release or payment decision. OpenAPI, route denial and PostgreSQL scope/no-mutation regression tests staged. Backend #79 and #80 exact-head CI passed; new head CI and mobile integration OPEN.

## POS-BE-053: Scoped sale recovery metadata (2026-11-24)

- Separately default/production-off GET, OWNER/MANAGER + VIEW_REPORTS, exact four UUID scope, single SQL observation of local reservation/quote/tender/lifecycle/cancellation/open case metadata, reauthorization and no-store. No provider probe, evidence claim, amount, retry or journal release. Missing scope is 404/unknown, never no-charge. Tests staged, exact-head CI NOT RUN. Mobile must not send unbound legacy local IDs to arbitrary origins; trusted origin/actor binding remains open.

## POS-BE-052: Durable decision history discovery (2026-11-24)

- Default-off scoped OWNER/REFUND GET history; other requesters with preview only, bounded pages ordered by request time/UUID, local decision state including expired and pending. One SQL observation, fresh authorization, no-store. No amount, identity or provider reference exposed; no write or payment. Exact-head CI NOT RUN. Mobile history integration pending. Offset pages are not a snapshot; exact status GET remains the verification path.

## POS-BE-051: Local financial decision status (2026-11-24)

- Default-off OWNER/REFUND scoped GET for other requesters' archived request status, exact archived command validation, PENDING/EXPIRED/APPROVED/REJECTED from one DB observation, reauthorization and no-store. No provider status, approval action or payment movement. Integration, route and OpenAPI tests staged; exact-head CI NOT RUN. Mobile explicit status recovery pending.

## CI repair (2026-11-24)

- #69 run 45417701672: Java compile passed, four OpenAPI parser errors; item refund tests passed. Reconstruct schema section from CI-green #64 and explicit new DTO schemas, restore anchored decimal regex and remove duplicated fragments. Regression test added. New head CI NOT RUN. Intermediate old heads remain uncorrected until rebased/merged; do not merge their failed runs.


## POS-BE-050: Financial review detail and negative decision (2026-11-24)

- V32 immutable rejection and mutually exclusive approval/rejection; scoped owner detail decodes exact archived quote and canonical action; default-off separate rejection endpoint with same-transaction audit and no monetary effect. Approval remains internal; no public approve dispatch. Tests staged; exact-head CI NOT RUN. Staging authorization/identity and mobile decision flow OPEN.


## POS-BE-049: Pending financial review (2026-11-24)

- V31 immutable server-derived preview, exact recheck at approval. Default-off owner-only GET for other users’ unexpired unapproved requests, bounded pagination, no-store, exact decimal amounts. No approval mutation endpoint. Tests/docs staged; exact-head CI NOT RUN. Request details/decision UI and real authorized integration pending.


## POS-BE-048: Proposed two-person financial admission (2026-11-24)

- V30 immutable exact-command request and single-use approval; active terminal + REFUND permission, OWNER/MANAGER requester and distinct OWNER approver, 5-minute expiry. Recheck requester POS/terminal authority; approval executes internal local cancel or item refund START and audit atomically under shared reservation lock. No public endpoint, runtime grants or provider dispatch.
- PostgreSQL test staged with mocked authorization; exact-head CI NOT RUN. Final RBAC, shared identity/session revocation at approval, actual provider authority, and integration gate enforcement before activation OPEN.


## POS-BE-047: Local cancellation and VOID classification (2026-11-24)

- V29 immutable zero-funded unsealed cancellation under shared reservation lock. Blocks new tender and seal; exact cancellation replay. Conservative classification distinguishes local cancellation, candidate VOID review, completed-sale refund review and reconciliation. No actual provider reversal or public endpoint. Unit/PostgreSQL tests staged; exact-head CI NOT RUN. Report status projection and authorized admission OPEN.


## POS-BE-046: Refund-aware report API (2026-11-24)

- Separate GET `/api/v1/reports/day-sales-with-refunds`, same default-off flag and fresh VIEW_REPORTS checks, one shared snapshot, `{sales, refunds}` exact decimal contract. Original route unchanged. Missing/inconsistent refund projection fails closed. Unit/route/security tests staged; exact-head CI NOT RUN. Mobile and staging E2E pending.


## POS-BE-045: Refund-aware daily cohort projection (2026-11-24)

- Internal same-transaction refund replay and per-currency original gross/confirmed refund/cash-card refund/retained amount, outstanding requested amount and historical review count; refunds of excluded sales separate. Exact arithmetic and original scope/evidence checks. Existing strict V1 HTTP contract unchanged and gross-only.
- Unit/PostgreSQL tests staged; exact-head CI NOT RUN. Versioned public contract/mobile update, fiscal correction and payment-date settlement remain OPEN. See `docs/DAY_REFUND_SUMMARY_V1.md`.


## POS-BE-044: Refund followup obligations (2026-11-24)

- V28 immutable fiscal correction preparation and per-line stock inspection obligations linked to exact confirmed ITEM refund and original allocation. Explicit internal prepare/recovery under existing reservation lock; exact replay, no duplicate or implicit stock receipt. No stock mutation, fiscal issuance, provider call or activation.
- PostgreSQL tests staged; exact-head CI NOT RUN. Automatic scheduling/coverage, authorized inspection, fiscal authority and actual effect journal OPEN. See `docs/REFUND_FOLLOWUP_INTENT_V1.md`.


## POS-BE-043: Durable item allocation in refund journal (2026-11-24)

- V27 immutable original line quantities and net/tax/gross attached to exact monetary START. Unified reservation lock, derived amount and allocation insert in same transaction, exact selection replay and deterministic reconstruction; first history selects MONEY or ITEM and rejects mixing. Historical UNKNOWN review still blocks new starts.
- PostgreSQL tests staged; exact-head CI NOT RUN. No stock/fiscal/provider action, production grants or authorization. See `docs/ITEM_REFUND_JOURNAL_V1.md`.


## POS-BE-042: Proposed item-aware refund allocation (2026-11-24)

- Immutable original quote line ordinal/quantity selection; cumulative original rounded tax distribution, exact full-line conservation, quantity holds for in-flight/unknown, releases only verified zero decline; wraps monetary per-tender cap. No client-provided price or tax. Unit tests staged; exact-head CI NOT RUN.
- V26 monetary journal is not yet integrated with item allocation; never activate both independently. Multi-tender item refunds, zero-value returns, approved tax/fiscal/stock rules and durable allocation OPEN. See `docs/ITEM_REFUND_ALLOCATION_V1.md`.


## POS-BE-041: Dormant refund event journal (2026-11-24)

- V26 append-only scoped refund history references original confirmed tender event; reuses shared reservation lock, reconstructs original quote/funding/lifecycle, exact command replay and version checks. UNKNOWN atomically creates separate immutable refund review intent; historical review blocks new refunds even after observed resolution pending approved review policy.
- PostgreSQL integration tests staged; exact-head CI NOT RUN. No provider calls, runtime grants, authorization, review worker or fiscal/report adjustment. See `docs/REFUND_JOURNAL_V1.md`.


## POS-BE-040: Proposed monetary refund ledger (2026-11-24)

- Immutable original-sale/confirmed-tender linked partial refunds, exact currency and per-tender caps, outstanding hold, UNKNOWN blocks any subsequent refund, exact amount/zero decline, attempt/evidence reuse guard. Completed modeled sale without open case required at initial admission. No void, item return, credit note, provider or persistence.
- Pure unit tests staged; exact-head CI NOT RUN. Durable admission, refund authority, separate reconciliation, fiscal/stock policy and report treatment OPEN. See `docs/REFUND_LEDGER_V1.md`.


## POS-BE-039: Gated day report API (2026-11-24)

- GET `/api/v1/reports/day-sales`: default and production OFF; fresh VIEW_REPORTS before/after bounded cohort read; proposed Europe/Istanbul and 90-day lookback. Lossless decimal strings for all amounts, explicit reservation-day basis and unbound count, no-store. OpenAPI and route tests staged.
- Exact-head CI NOT RUN. Not fiscal closure or settlement. Staging enabled E2E, scalable nonlocking report projection and mobile integration OPEN. See `docs/DAY_SALES_REPORT_API_V1.md`.


## POS-BE-038: Canonical archive recovery and bounded report snapshot (2026-11-24)

- Strict V1 decode/recompute and exact bytes/digest check; scoped archive metadata comparison. Dormant bounded quote-bound cohort reader, dedicated repeatable-read transaction and existing reservation-locking journal reconstruction; explicit unbound count, rejects >200 instead of truncated totals. No endpoint, fiscal closure or settlement.
- Unit and PostgreSQL tests staged; exact-head CI NOT RUN. See `docs/DAY_SALES_SNAPSHOT_V1.md`.


## POS-BE-037: Reservation-day sales summary model (2026-11-24)

- PROPOSED pure scoped cohort calculation, explicit local day/zone and as-of instant, currency-separated completed net/tax/gross and cash/card; pending and reconciliation confirmed amounts separate from completed totals, unresolved requested amounts never counted as confirmed. Duplicate/scope/overflow rejection.
- Unit tests staged; exact-head CI NOT RUN. No DB snapshot reader, endpoint, fiscal closure or settlement. See `docs/DAY_SALES_SUMMARY_V1.md`.


## POS-BE-036: Dormant durable sale sync intent (2026-11-24)

- V25 immutable one-per-sale sync intent; exact quote and verified receipt prerequisite, atomic START_SYNC, direct-start guard and replay. Verified sync transition completes modeled lifecycle; UNKNOWN creates reconciliation/outbox, no resend. No real sync transport or authority.
- PostgreSQL complete/unknown/replay tests staged; exact-head CI NOT RUN. See `docs/SALE_SYNC_INTENT_V1.md`.


## POS-BE-035: Dormant fiscal receipt preparation (2026-11-24)

- V24 immutable one-per-sale receipt intent, requires recorded TMS sale and matching canonical funded quote; atomically persists intent/START_RECEIPT, blocks direct bypass, exact replay and UNKNOWN reconciliation. No actual printer, fiscal issuer or tax certification.
- PostgreSQL tests staged; exact-head CI NOT RUN. See `docs/FISCAL_RECEIPT_INTENT_V1.md`.


## POS-BE-034: Dormant TMS recording intent (2026-11-24)

- V23 single-use immutable TMS intent with funding-seal/quote scope FK; atomically stores intent and START_RECORDING, blocks quote-bound direct start without matching intent. Exact replay returns current phase only; unknown marks existing reconciliation/outbox, never resubmits. No provider transport, credentials, worker or actual TMS contract claimed.
- PostgreSQL handoff/replay/unknown tests staged; exact-head CI NOT RUN. See `docs/TMS_RECORDING_INTENT_V1.md`.


## POS-BE-033: Durable split funding handoff (2026-11-24)

- V22 immutable scoped seal after exact durable funding, expected tender version and no OPEN case; no synthetic payment events. Quote-bound lifecycle cannot bypass seal, only downstream recording/receipt/sync permitted after seal. Exact replays remain read-only; old unbound lifecycle preserved.
- PostgreSQL handoff, incomplete/unknown, replay, immutability and no-double-charge tests staged; exact-head CI NOT RUN. No active service or evidence authority; case resolution and provider adapters OPEN. See `docs/SPLIT_FUNDING_HANDOFF_V1.md`.


## POS-BE-032: Dormant durable split tender journal (2026-11-24)

- V21 append-only scoped tender events, canonical quote binding, reservation lock, exact event replay, version guard, unique attempt/evidence and UNKNOWN case/outbox/audit in same transaction. Mutually excludes old single-payment lifecycle writers. Recovery after expiry permitted; new attempts after expiry blocked pending policy approval.
- PostgreSQL integration tests staged, exact-head CI NOT RUN. No active bean, evidence verifier, provider dispatch or full-funding lifecycle bridge. See `docs/SPLIT_TENDER_JOURNAL_V1.md`.


## POS-BE-031: Proposed split tender model (2026-11-24)

- Immutable exact-amount CASH/CARD tender ledger; checked remaining amount, one outstanding attempt, UNKNOWN blocks new attempts, independently verified full amount/zero decline only, unique attempt/evidence IDs and explicit currency. No partial approval, cash change or automatic retry. No provider/API/DB/lifecycle wiring.
- Unit tests staged; exact-head CI NOT RUN. See `docs/SPLIT_TENDER_V1.md`. Approved tender evidence and integration remain OPEN.


## POS-BE-030: Dormant quote archive and reservation binding (2026-11-24)

- V20 immutable canonical document archive and one-to-one reservation binding, scoped actor/digest composite FKs; current draft/version row lock and exact ordered identity/quantity check, expiration, digest and replay checks. No public API or active bean, no provider or payment authority. Separate quote IDs remain independent; actual single-sale admission and evidence verification OPEN.
- PostgreSQL tests for expiry, draft changes, digest mismatch, immutability and two-writer race staged; exact-head CI NOT RUN. See `docs/SALE_QUOTE_ARCHIVE_V1.md`.


## POS-BE-029: Immutable canonical quote document (2026-11-24)

- PROPOSED immutable scoped quote binds actor, merchant/store/terminal, draft/version, validity, explicit arithmetic policy, ordered priced lines and evidence references into server-computed versioned SHA-256. Totals derived by POS-BE-028. Half-open expiry and evidence horizon checks; no authority claimed from digest or reference UUID.
- Unit tests for immutability, context/expiry, digest binding and amount rejection staged; exact-head CI NOT RUN. No issuer, DB, endpoint or checkout integration. See `docs/CANONICAL_SALE_QUOTE_V1.md`.


## POS-BE-028: Explicit minor-unit/tax calculation model (2026-11-24)

- PROPOSED pure integer minor-unit calculation with explicit currency/scale, tax included/excluded, basis points and per-line rounding. Checked arithmetic, mixed-currency rejection, no provider or API wiring. Whole-unit quantities only; discounts/weight, stock, authoritative fiscal policy, expiry and quote admission OPEN.
- JUnit fixed examples, rounding, bounds and invariant tests staged; exact-head CI NOT RUN. See `docs/QUOTE_AMOUNT_CALCULATOR_V1.md`. No price authority inferred from PMS catalog.


## POS-BE-027: Read-only reconciliation review (2026-11-24)

- Added default-off, production-off GET /api/v1/reconciliation/open-cases with independent review flag, verified JWT, current VIEW_REPORTS permission and bounded store-scoped OPEN metadata. No sale key/provider/actor identity, no mutation, no provider I/O. OpenAPI and actual route gate updated; default-deny JWT and unit tests staged.
- Exact-head CI NOT RUN; enabled staging end-to-end and independent review OPEN. Mobile companion POS-MOB-025. See `docs/RECONCILIATION_REVIEW_V1.md`.


## POS-BE-026: Lifecycle reconciliation/outbox transaction (2026-11-24)

- Dormant lifecycle journal now atomically creates/reuses the existing OPEN case, PENDING V9 outbox and opening audit on ambiguous or rejected downstream stages. V19 extends receipt/sync reason enum and DB constraint. First reason remains immutable; exact replays never enqueue twice. Missing historical case/outbox/audit fails closed and rolls back append.
- PostgreSQL tests staged for exact replay, downstream ambiguity, first reason retention and rollback. Exact-head CI NOT RUN at authoring. No new HTTP, active service, provider dispatch, automatic retry or resolution. Evidence admission and production role policy remain OPEN. See `docs/SALE_LIFECYCLE_RECONCILIATION_V1.md`.


## POS-BE-025: Dormant append-only sale lifecycle journal (2026-11-24)

- V18 scoped reservation-linked append-only event metadata with version, event UUID, actor, evidence placeholder and UTC timestamp. Non-bean journal serializes writers on the reservation, reconstructs POS-BE-024 state and rejects stale/conflicting transitions; exact event replays return current state without append. UPDATE/DELETE/TRUNCATE blocked.
- PostgreSQL integration cases for replay, scope, concurrency and immutability staged; exact-head CI NOT RUN. No provider verification/admission, HTTP, dispatch, active bean or new production grants. Evidence UUID does not establish authority. See `docs/SALE_LIFECYCLE_JOURNAL_V1.md`.


## POS-BE-024: Independent sale lifecycle domain transitions (2026-11-24)

- Added immutable acquiring/TMS/receipt/sync state machine with guarded stage ordering, UNKNOWN reconciliation, no duplicate starts and no false COMPLETE. Single fully funded payment design only; not wired to HTTP, DB or providers.
- JUnit regression and exhaustive state graph cases staged, included in pure unit CI. Exact-head CI NOT RUN at authoring. Next: durable versioned evidence-bound transition persistence. See `docs/SALE_LIFECYCLE_MODEL_V1.md`. Financial flags unchanged.


## POS-BE-023: Own draft history keyset pagination (2026-11-24)

- Existing GET history adds optional paired `beforeUpdatedAt`/`beforeDraftId`, exclusive descending timestamp+UUID SQL, full current terminal/author authorization and unchanged response schema. Older clients remain compatible. No payment, price or stock effect.
- Controller, service and real PostgreSQL integration cases staged. Exact-head CI NOT RUN at authoring; mobile companion POS-MOB-023 must wait for backend merge. Cursor is not a snapshot of mutable drafts; refresh for recent changes. See `docs/POS_IDENTITY_DRAFT_HISTORY_PAGINATION_V1.md`.


## POS-BE-022: OWNER read-only operational audit history (2026-11-23)

- Added `GET /api/v1/merchants/{merchantId}/audit-events` for server-verified active OWNER only, with exact merchant isolation, limit 1–50, descending immutable timestamp+UUID keyset and uncached JSON. Action allowlist includes only merchant membership, store assignment, operator provisioning and trusted terminal lifecycle events; provider/financial and unknown actions are excluded.
- Projection deliberately omits approval_reference, raw identity/email, credential material and all payment/provider metadata. Writes to the audit route are denied. Real-JWT PostgreSQL16 tests cover same-timestamp keyset, tenant exclusion, 401/403/400, denied POST, and no secret leakage; contract and route inventory updated.
- **Exact-head Java 25/PostgreSQL16 CI PENDING** due offline self-hosted runner. Stacked on POS-BE-021 PR #48 (OWNER roster). No production exposure, payment/stock/quote/financial flag changes. See `docs/POS_OWNER_AUDIT_HISTORY_V1.md`.


## POS-BE-021: Verified OWNER-only staff roster (2026-11-23)

- Implemented read-only `GET /api/v1/merchants/{merchantId}/operators` with server-verified JWT actor, rechecked active identity/merchant/POS user/OWNER membership, active member UUID-cursor pagination (default 20, maximum 50), active store assignments and `Cache-Control: no-store`.
- Response never exposes passwords, email, identity IDs, device credentials or merchant financial actions. Non-OWNER callers and other merchants receive 403. No registration, roles mutation, terminal activation or payment routes.
- Added Mockito controller/authorization/pagination tests, real PostgreSQL16 JWT/controller/tenant/cursor tests, OpenAPI and actual-route inventory checks. **Exact-head CI PENDING** due self-hosted runner queue. This branch is independent from PR #46/#47; on merge, recheck their branch bases. See `docs/POS_OPERATOR_ROSTER_V1.md`.



## POS-BE-020: Versioned owner-scoped saved draft delete (2026-11-22)

- Added `DELETE /api/v1/identity-drafts/{id}` with explicit merchant/store/terminal and expectedVersion, server-verified actor, fresh SELL/trusted terminal authorization and single SQL owner+scope+version CAS delete.
- Success 204; invalid input 400, no token 401, revoked/unauthorized context 403 and stale/missing/foreign revision uniform 409. No provider, sale, payment or fiscal effect.
- Added Java unit, strict route inventory, OpenAPI, unauthenticated HTTP and real PostgreSQL16 integration regression tests. Exact-head CI **PENDING**; no vendor/device validation. See `docs/POS_IDENTITY_DRAFT_DELETE_V1.md`.


## 2026-11-22 verified backend main checkpoint

- Backend `main` = `6c1ab9452ba8c11f1df6174ca912f533e5ef7f5d`. Post-merge Java25/PostgreSQL16 [CI #45016454838](https://github.com/kemallaydn/fac-pos-backend/actions/runs/45016454838) **SUCCESS**.
- POS-BE-014/015/016/017/018/019 all merged in PRs #40–#45. Historical `PENDING` and `PR OPEN` text below records the state *at authoring*, not current GitHub status.
- Actual new endpoints are only identity/terminal/catalog/draft functions. Price/stock authority, physical certification, payment, fiscal, TMS and production readiness still **OPEN**. See [current dependency and release gates](docs/CURRENT_CHECKPOINT_2026_11_22.md).

## POS-BE-019: Own draft history (2026-11-22)

- GET /api/v1/identity-drafts lists up to 20 author/merchant/store/terminal-scoped UNPRICED summaries with fresh SELL/trusted-key authorization, without exposing basket lines or financial fields.
- PostgreSQL scoped order/limit, controller authentication, negative authorization and exact OpenAPI/route tests added. Exact HEAD CI pending at author time.
- See docs/POS_IDENTITY_DRAFT_HISTORY_V1.md; this does not enable sale/receipt/price/stock.


## POS-BE-018: Persisted identity-only drafts (2026-11-21)

- V16 PostgreSQL JSONB and bounded non-monetary item lines; verified JWT + active trusted terminal + author/scope checks on POST, GET, PUT /api/v1/identity-drafts.
- POST accepts an optional draftId: server generates a secure UUID if absent. Stable provided IDs are idempotent at version 1 for same exact author/scope/lines. PUT uses expectedVersion optimistic compare-and-set, 409 on conflict. Draft GET never reveals another author's items. Strict input rejects unrecognized/nested money fields.
- No price, tax, inventory reservation, acquiring, TMS, receipt or actual sale. A saved draft has only status UNPRICED. No provider calls. Source CI PENDING at authoring time; see docs/POS_IDENTITY_DRAFT_V1.md.
- Previous POS-BE-017 main Java/PostgreSQL CI successful #44898017128.


## POS-BE-017: Barcode identity binding (2026-11-21)

- PMS FOUND result is accepted only when its barcode exactly equals the requested scanned barcode; mismatched or null provider results yield UNKNOWN, never a substituted basket product.
- No extra PMS call, provider retries or sale/payment routes; only pure service semantics changed. Added regression tests for mismatched/matched/null outcomes.
- Source CI pending at author time. Authorized PMS price/currency/tax authority and active certified terminal remain OPEN.


## POS-BE-016: Read-only verified terminal picker (2026-11-21)

- New GET /api/v1/terminals/eligible with independently scoped SELL authorization and bounded ACTIVE terminal selection; rechecks activation, key, revocation and expiry before adding each terminal.
- Only terminal ID and code are returned; no enrollment, activation, secret or payment authority. OpenAPI, security allowlist, controller/service and integration route checks added.
- Actual Java25/PostgreSQL16 CI PENDING on source branch at author time; producer/mobile dependency documented in docs/POS_TERMINAL_SELECTION_V1.md.


## POS-BE-015: Scoped read-only barcode catalog HTTP feature (2026-11-21)

- New authenticated GET /api/v1/catalog/items/lookup routes verified identity + merchant/store/terminal UUID selectors to existing tenant/terminal-attested PMS service. Client IDs are not authority; external store/POS numbers derive from persisted tenant-scoped records.
- Explicit FOUND/NOT_FOUND/UNKNOWN identity-only response. Never invent price, VAT, stock quantity or finance readiness. Existing PMS adapter is default OFF; no payment endpoints, terminal activation or migration.
- Security allowlist, OpenAPI, controller regression tests and real MVC route/anonymous denial tests updated. Exact-head Java25/PostgreSQL16 CI **PENDING at authoring time**; payment/physical POS/certified terminal remains NO-GO.
- See docs/POS_CATALOG_LOOKUP_V1.md.


## POS-BE-014: Internal verified operator + scoped-store provisioning (2026-11-19)

- New `OperatorProvisioningService` requires the explicit `fac.pos.provisioning.operator-provisioning-enabled` property and has **no HTTP, CLI, scheduler or public entrypoint**. Default and production profiles hard pin it OFF.
- A caller from a FUTURE independently reviewed trusted operator flow must provide the actor's **server-verified** identity ID (never a client-supplied ID). The existing `OwnerMembershipService.grant` locks the active merchant and enforces actor OWNER status. No new owner/manager grants through this flow, only CASHIER/AUDITOR.
- Target identity must already be ACTIVE in shared `identity-login`, have a verified EMAIL local method with a nonblank password hash, and be associated with an active existing POS user or a newly created one. No password/OTP/session is created; an inactive POS user is never reactivated.
- Provisioning of membership, up to 16 unique ACTIVE same-merchant stores, and tenant-scoped audit events is a single transaction. `STORE_ASSIGNED` and `OPERATOR_PROVISIONED` audit actions are recorded. Duplicate membership, cross-merchant/inactive/duplicate store and unauthorized OWNER cases fail closed.
- New Mockito and PostgreSQL16 Testcontainers tests cover active verified user, read-only scoped store access, denial of unassigned store/terminal, audit, duplicate-grant rejection and rollback for non-owner. Existing app route inventory must not change.
- Initial CI [#44513000930](https://github.com/kemallaydn/fac-pos-backend/actions/runs/44513000930) failed: 296 tests, 6 failures and 3 errors. Root cause verified from Java 25 stack traces: `List.of(...).contains(null)` in the store-ID preflight threw an unexpected NPE before denial checks. Fixed using a null-safe stream predicate (`c9082afb`) and added both-position null-element denial tests (`de54cc71`). New exact-head CI [#44542373051](https://github.com/kemallaydn/fac-pos-backend/actions/runs/44542373051) triggered; **result must be checked, not assumed**.
- Trusted operator approval/session adapter, provisioning actual shared identities, staging auth E2E, production authorization review and physical terminal/finance remain OPEN. See `docs/POS_OPERATOR_PROVISIONING_V1.md`.


## 2026-11-19: Authoritative POS-BE-013 main verification

- [x] [PR #38](https://github.com/kemallaydn/fac-pos-backend/pull/38) merged to `main` SHA `bb464a4489dddd49b978fa009c3b85c863d71e13`. Flyway V15 and PostgreSQL-atomic account/source login limits: 8/60s and 30/60s, HMAC-only pseudonyms, fail-closed key/DB gate.
- [x] Exact feature-HEAD Java25/PostgreSQL16 [CI #44509592159](https://github.com/kemallaydn/fac-pos-backend/actions/runs/44509592159): **286/286 tests PASS**.
- [x] Post-merge `main` [CI #44509990150](https://github.com/kemallaydn/fac-pos-backend/actions/runs/44509990150): **SUCCESS**.
- **Still OFF:** password login in production, broad identity-login web API, terminal activation and money-moving APIs. **OPEN:** ingress attack controls/source normalization, operator provisioning, independent security review and real-device authenticated staging E2E.
- Earlier PENDING sections are historical. Production release is NOT approved.


## 2026-11-19: POS-BE-013, database-backed staging password throttling (in PR)

- Feature branch `feat/pos-be-013-db-login-throttle-20261119` adds Flyway **V15**, `PosLoginAttemptLimiter` and targeted Spring scheduling for pruning old pseudonymous rows.
- Every enabled POS password-login call is gated BEFORE upstream password verification: max **8 attempts/60 seconds/account** and **30 attempts/60 seconds/socket source**, including correct passwords. PostgreSQL `INSERT ... ON CONFLICT DO UPDATE ... RETURNING` makes the counters atomic across application instances sharing a DB.
- The keys are HMAC-SHA256 digests of normalized email and the trusted servlet socket remote address. The same strong shared 32+ byte base64 `FAC_POS_AUTH_RATE_LIMIT_HMAC_KEY` must be present on all participating staging instances; empty/invalid key or DB outage returns **503**, over-limit returns **429**, without creating identity sessions. No raw email/IP/password is persisted in the rate-limit table.
- `application-production.yml` still hard-pins password login **OFF**, and no financial/terminal/registration endpoint is enabled.
- Unit + PostgreSQL16 Testcontainers tests check account/source exhaustion, shared counters, counter reset, generic HTTP 429 and no limiter bypass; OpenAPI v1 publishes 429/503.
- **Exact PR HEAD Java25/PostgreSQL16 CI PENDING** at author time; never report this as passed before inspecting run. Also still OPEN: perimeter ingress throttling/real client IP normalization, staging operator provisioning, independent human auth review, authenticated device E2E, payment/fiscal certification.
- Operational details: `docs/POS_LOGIN_THROTTLE_V1.md`. Historical sections below may predate this feature.


## 2026-11-19 authoritative main checkpoint: POS-BE-012 completed in source, production gate CLOSED

- [x] Backend PR [#36](https://github.com/kemallaydn/fac-pos-backend/pull/36) merged to main commit `02a7769e61a16d25df0a728d11a511cbf2fbaece` with staging-only `POST /api/v1/auth/password-login` and authenticated `POST /api/v1/auth/logout`, using unchanged identity-login 1.0.0.
- [x] Exact pre-merge [CI #44335937282](https://github.com/kemallaydn/fac-pos-backend/actions/runs/44335937282) SUCCESS: **275/275 tests**. Post-merge [main CI #44337816478](https://github.com/kemallaydn/fac-pos-backend/actions/runs/44337816478) SUCCESS: **275/275 tests** with Java 25 and PostgreSQL16 Testcontainers.
- [x] Read-only JWT-scoped `GET /api/v1/auth/context` remains in main (PR #34).
- `fac.pos.identity.password-login-enabled` remains OFF by default and pinned OFF in `application-production.yml`; broad identity-login registration/OTP/social/refresh web API stays unexposed. No production deployment/auth enablement claimed.
- Mobile PR [#11](https://github.com/kemallaydn/fac-pos-mobile/pull/11) merged on `58433e71`. Mobile main source tests [#44338111276](https://github.com/kemallaydn/fac-pos-mobile/actions/runs/44338111276) and JS/TypeScript/ESLint/Jest [#44338111528](https://github.com/kemallaydn/fac-pos-mobile/actions/runs/44338111528) were successful.
- **Still OPEN:** trusted operator provisioning, gateway rate-limit/attack protection, independently reviewed auth/financial security, full authenticated mobile-staging E2E and physical terminal proof. Sale, payment, refunds, receipts, fiscal interfaces and provider credentials remain CLOSED. Existing [Issue #32](https://github.com/kemallaydn/fac-pos-backend/issues/32) records independent review gaps.
- Older sections below are historical snapshots and may still read PENDING; this main checkpoint overrides them. Do not interpret automated test success as production release certification.


## POS-BE-012 / 2026-11-18

New staging-only password-login/logout source; the shared identity-login web API remains closed. Sign-in is OFF by default and hard OFF in production. Pre-provisioned POS user check and rejected-session revocation, OpenAPI, authentication/CSRF allowlist and JWT/PostgreSQL tests staged. Exact-head CI NOT YET VERIFIED. See docs/POS_PASSWORD_SESSION_V1.md.


## 2026-11-18: POS-BE-008 landed and main verified

- [x] Read-only `GET /api/v1/auth/context` merged as [PR #34](https://github.com/kemallaydn/fac-pos-backend/pull/34), main SHA `5cae46231cc9e4e5cc60f2ef33bb961bc3a94e7f`.
- [x] [Exact feature CI #44328974282](https://github.com/kemallaydn/fac-pos-backend/actions/runs/44328974282): **267/267 tests**, no failures/errors/skips; Java 25/PostgreSQL16 full Testcontainers verified.
- [x] [Post-merge main CI #44329578420](https://github.com/kemallaydn/fac-pos-backend/actions/runs/44329578420): **success** on same code SHA.
- Scope: verified JWT principal + active provisioned POS user only; only scoped active merchant memberships and active assigned stores (when required by role). No terminal selection/attestation, no token issuance, no payment, sale, refund, fiscal or provider endpoints.
- **Still blocked:** full identity-login entrypoint/session provisioning, independent authorization/security review before production release, operator owner/terminal provisioning and real-device attestation. Never infer SALE eligibility from successful context discovery.
- Mobile typed client PR #9 integrated to `fac-pos-mobile` main, but real user-device-to-backend authenticated end-to-end testing remains NOT RUN.


Updated: 2026-11-15
Repository: kemallaydn/fac-pos-backend
Production package + Maven group: `com.fac.pos` (DO NOT RENAME)
Baseline: Java 25, Spring Boot 4.1.2, PostgreSQL 16, Flyway.

## POS-BE-008: Verified identity merchant/store context (2026-11-18)

- Branch `feat/pos-be-008-readonly-merchant-context-20261118`: read-only `GET /api/v1/auth/context` returns merchant/store selections **only for the current verified Identity Login principal** and active, provisioned POS user.
- `CurrentPosContextService`: only active merchant memberships and active merchants; OWNER/MANAGER may see active stores of their merchant; CASHIER/AUDITOR only active same-tenant store assignments; staff users without an eligible store do not receive that merchant entry.
- No client-supplied merchant/store/user identifiers accepted. No terminal listing, credential issuance, registration/login, terminal activation or financial feature flag changes. Repository scoped read uses JPQL EXISTS to enforce active assignment and same-merchant at the SQL boundary.
- OpenAPI v1, Spring Security GET allowlist and runtime route inventory updated together. Unit tests plus real verified JWT/PostgreSQL16 integration tests cover tenant isolation, assigned-only cashier, unknown user 403 and anonymous 401.
- **Exact feature-branch CI: NOT YET VERIFIED** at time of authoring. Source is not production certified until successful full Java25/Docker/PostgreSQL run and independent security review.
- Mobile may consume this DTO **only after** backend PR merges and its exact `main` CI passes. POS hardware/cash register selection, actual login and payment remain blocked.

## Integration checkpoint — 2026-11-18 (authoritative over historical branch notes)

**Main merge checkpoint:** `66c66f856b48cb1e327d1109fc84c4d67a7ad797`.
The formerly stacked POS-BE-006 / POS-BE-007* backend PRs **#19 through #31
are all merged into `main`**, in dependency order, with merge commits and
the original code history retained. GitHub returned `merged=true` for all
13 PRs; there are no open backend PRs at this checkpoint.

**Testing:** Each PR's exact HEAD commit had a completed successful GitHub
Actions check before integration. The last stacked HEAD PR #31 had Java 25,
PostgreSQL 16, Flyway V1–V14 and **257/257 passing tests** (CI
[#43976894744](https://github.com/kemallaydn/fac-pos-backend/actions/runs/43976894744)).
The full combined `main` merge checkpoint is being independently checked by
[Actions #44294168794](https://github.com/kemallaydn/fac-pos-backend/actions/runs/44294168794);
the result was **PENDING at the time this section was written**.
Do not claim the resulting `main` is green until that run (or its
documentation-only successor on the final HEAD) actually succeeds.

**Review exception / residual risk:** Owner explicitly requested immediate
integration despite the documented requirement for independent human
financial/security review. GitHub had **zero submitted PR reviews** on
#19–31. This is **not** an independent security or payments sign-off.
Track the still-open review and release gaps in
[Issue #32](https://github.com/kemallaydn/fac-pos-backend/issues/32).
A successful automated suite cannot replace that review.

**Runtime posture:** All newly merged finance/provider/reference-vault
functions remain default OFF, including payment status probes, reconciliation,
vault rotation, global V2 integrity audit and sales reservation. There is no
new public sale/payment/capture/refund/financial HTTP API. In
`application-production.yml`, app Flyway remains disabled, requires a
restricted runtime DB account and separate migration-only job.
**No live database migration, production GRANT, credential rotation, bank
transaction, terminal activation, vendor-signed reference validation, or
fiscal certification was performed as part of merging.** A production
release remains NO-GO until authorized external/human review, staging proof
and deployment planning are complete.

All older sections below are historical development records as of their
respective dates; their statements about pending Draft PRs predate this
merge checkpoint.


## Merged and verified
- PR #1: Spring Boot application baseline and security.
- PR #4: tenant-scoped merchant/store/terminal/user JPA and foreign keys.
- PR #7: published identity-login-spring-boot-starter:1.0.0 and JWT/current POS user endpoint.
- PR #8: initial OWNER guard, last-owner protection, terminal PENDING/suspend/revoke and transactional audit (Flyway V3).
- PR #9: source-evidenced legacy status interpreter and endpoint inventory.
- PR #10: legacy PMS product response mapper (FOUND / synthetic NOT_FOUND / UNKNOWN), with no invented price.
- PR #11: current documentation and architecture status.
- PR #12: OpenAPI 3.1 contract for *actually published* GET ping and GET /auth/me; PROPOSED error/financial shapes are not deployed endpoints.
- PR #13: internal `PmsCatalogPort` + `PmsCatalogLookupService`, HTTPS-only bounded `getItem` transport, disabled-by-default connector and secure env configuration. No new public HTTP route.

## Verified CI evidence
- #43721325523: tenant/OWNER/terminal and PostgreSQL16/Flyway integration success.
- #43725815700: OpenAPI branch tests PASS (50/50).
- #43726271049: main after OpenAPI merge PASS.
- #43727108213: PMS adapter feature branch **64 tests, 0 failures, 0 errors, 0 skipped, BUILD SUCCESS**; PostgreSQL16 Flyway V1-V3 passed. No real provider requests or payment operations.
- #43727649236: PR #13 merge main CI; check actual workflow result before claiming green.
- This documentation branch requires its own GitHub Actions result if merged.

## Safety and deliberately closed gates
- `identity-login` shared implementation untouched. Legacy `mobile-sales-new` read-only.
- First owner bootstrap OFF by default; requires separately approved trusted operator process.
- No terminal attestation or activation endpoint: registered terminals remain PENDING and cannot sell/lookup through authorized service.
- PMS network integration is OFF by default (`FAC_POS_PMS_ENABLED=false`). Only a vetted HTTPS endpoint and secret can enable; old committed Basic credential must never be reused. No real PMS connectivity or vendor authorization verified.
- No public catalog, sales, payment/refund, fiscal/e-archive or receipt-printing APIs. Real amounts, taxes, stock authority, offline sync/reconciliation remain OPEN.
- PMS timeout and unknown vendor response remain UNKNOWN. No automatic financial retry, no fabricated product or zero price.
- OWNER/MANAGER/CASHIER/AUDITOR roles provisional pending business review.

## Next tasks
1. POS-INT-001: obtain sanitized *actual* PMS successful/not-found/error fixtures from authorized staging, validate providerId, paths and authentication contract.
2. POS-OPS-001: operator owner provisioning and signed hardware terminal enrollment/attestation, including remote credential revocation.
3. POS-BE-005: staging-only connector verification with provider-approved host/auth and store entitlement. Price/stock ownership remain excluded.
4. POS-INT-003: share OpenAPI with fac-pos-mobile and verify the two actually exposed endpoints; no fake routes.
5. POS-BE-006: amount-unit contract, idempotent sales state machine and reconciled payment lifecycle before any real transactions.

## POS-OPS-002 terminal proof foundation (2026-11-15)
- PR #14 PMS documentation was merged at commit `5f6c810ddbfa5f58b8b94946353d0ea4a85fb6ce`; doc-head CI #43727811123 PASS.
- Working branch `feat/pos-ops-002-terminal-proof` adds Flyway V4
  `pos_terminal_enrollment_challenges` with tenant/store/terminal composite
  FK, expiring nonce SHA-256 digest and one-time consumed_at.
- Pure `Ed25519TerminalProof` signs canonical v1 scope; internal
  `TerminalProofService` issues 120-second challenges only for PENDING
  authorized terminal, requires independently trusted Ed25519 key to
  redeem proof and writes audit records.
- Default `DisabledTrustedTerminalKeyResolver` returns no key. **Even valid
  signatures cannot unlock a production terminal**. No activation method or
  HTTP endpoint added, no device keys/credentials or real provider calls.
- Unit tests for valid proof/replay/scope/expiry/revoked/unauthorized and
  Testcontainers PostgreSQL V4 persistence test **PASSED** in CI #43729165256:
  **73 tests, 0 failures/errors/skips, BUILD SUCCESS**.
- Actual hardware issuer, device key registration, signed enrollment transport,
  activation, rate-limiting, credential revocation remain OPEN.

### CI verification for POS-OPS-002
- Feature commit `7c622408835b6b6fb5d5fffaec703fb41d89b926` verified on [Actions #43729165256](https://github.com/kemallaydn/fac-pos-backend/actions/runs/43729165256): Java25 Maven clean verify PASS, 73 tests, 0 failures/errors/skips, Flyway V1-V4 PASS on PostgreSQL16. This documentation update requires a new CI result before merging PR #15.

## POS-OPS-003 (2026-11-15): trust binding and revocation
- Last main run #43730101692 success after PR #15 merge.
- New `feat/pos-ops-003-device-key-trust` branch: Flyway V5
  `pos_terminal_trusted_device_keys` with tenant composite FK and UNIQUE
  partial index for a single unrevoked key per terminal.
- `DeviceAttestationAuthority` independent verification port and
  **DisabledDeviceAttestationAuthority**. Operator-submitted keys are never
  accepted as trust roots.
- `TerminalDeviceKeyService`: OWNER-only scoped internal approval with
  externally verified evidence, SHA-256 fingerprints, expiry, transactional
  audit, key revocation. No public HTTP method.
- `DatabaseTrustedTerminalKeyResolver` reads only valid, nonrevoked keys on
  PENDING terminals when BOTH `FAC_POS_DEVICE_TRUST_REGISTRY_ENABLED=true`
  and `FAC_POS_DEVICE_TRUST_AUTHORITY_ENABLED=true`. Both remain FALSE
  by default. Production test fixtures do not create a trusted issuer.
- Unit and Testcontainers PostgreSQL V5 tests **PASSED** on CI #43730977223:
  85 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS; Flyway V1–V5.
- Hardware certificate issuer/CA, validated device provenance, provider
  credential provisioning and terminal PENDING -> ACTIVE remain OPEN.

### Verified POS-OPS-003 CI
- Feature commit `af3a36c826bb53e3909cca1f9be9c6504639a705`,
  [Actions #43730977223](https://github.com/kemallaydn/fac-pos-backend/actions/runs/43730977223):
  Java 25 Maven `clean verify` PASS; 85 tests, 0 failures/errors/skips,
  PostgreSQL16 Flyway V1-V5 PASS. No provider or manufacturer calls.
- This documentation evidence commit requires its own successful Actions run
  before merging PR #16.

## POS-OPS-004: persistent remote credential cleanup (2026-11-15)
- Last merged main PR #16 at commit `c40039536cafa6fbf7e2806b33fd323304b20308`;
  Actions #43731613031 PASS, 85 tests and Flyway V1–V5 success.
- New V6 `pos_terminal_credential_revocations` with scoped FK,
  terminal-level uniqueness, initial status PENDING and null ack.
- `TerminalLifecycleService.revoke` now also revokes the local public key
  and persists a remote credential revocation obligation atomically with audit.
- Updated unit and real PostgreSQL integration tests. Feature branch CI #43732419864 PASS: 86 tests, zero failures/errors/skips.
  Final run #43732664403 PASS: 87 tests, zero failures/errors/skips,
  Java25 BUILD SUCCESS, PostgreSQL16 Flyway V1-V6. Test proves that local
  device key revocation and remote cleanup intent persist atomically.
  This documentation-only evidence commit requires a fresh CI before merge. Shared identity-login and legacy mobile repository untouched.
- External provider APIs, credentials, signed acknowledgment, retry worker,
  reconciliation and terminal activation remain OPEN. PENDING is not ACK.

## POS-OPS-005: terminal activation evidence (staged, 2026-11-15)
- PR #17 V6 durable credential-revocation intent merged into main at `e52b32d0`; main CI #43733058187 PASSED.
- Branch `feat/pos-ops-005-terminal-activation-gate` adds V7 scoped activation records with provider receipt DIGEST only, proof-key fingerprint binding, owner and terminal-state checks.
- `TerminalActivationService` has no endpoint; flag `FAC_POS_TERMINAL_ACTIVATION_ENABLED=false` and `DisabledProviderCredentialAuthority` deny every real activation.
- `PosAuthorizationService.requireActiveTerminalForSale` now needs matching activation record, nonrevoked key and unexpired credential. No public sale/payment API.
- Unit, Flyway V7 PostgreSQL and Spring default-deny integration tests PASSED on feature CI #43756071556 (commit `deeeab0ba0526c5867104da65350b23e4588830d`): **97 tests, 0 failures/errors/skips, Java25 BUILD SUCCESS, PostgreSQL16 Flyway V1–V7**. Real manufacturer/provider connection and certificate-chain/receipt verification remain unavailable.
- Initial feature CI #43755366710 exposed a malformed V7 DDL; subsequent #43755736557 correctly applied V7 and exposed a duplicate-vs-FK test assertion. Both errors were repaired before #43756071556 succeeded.
- This documentation-only commit requires its own successful CI before PR #18 merge.

## POS-BE-006: Internal durable idempotency reservations (2026-11-15)
- Branch `feat/pos-be-006-sale-idempotency` based on main `ebaf2fec066141f84adb31cd8e5c03974f920a40` (last main CI #43756973576 PASS).
- Flyway V8 `pos_sale_idempotency_keys`: merchant-wide unique (merchant_id, client_transaction_id), composite merchant/store/terminal FK, SHA-256 payload digest, immutable reservation scope and nonfinancial RESERVED state.
- Internal `SaleIdempotencyService` (default OFF via `FAC_POS_SALE_RESERVATION_ENABLED=false`) authorizes using existing `requireActiveTerminalForSale`; identical repeat returns original reservation, different content/store/terminal fails. PostgreSQL `INSERT ... ON CONFLICT DO NOTHING` prevents concurrent duplicate reservations.
- Unit, concurrency and JPA repository integration tests: feature commit `ebf0ee5852a8bf2cc70a0b64b94371d8bf0b13df` verified on [Actions #43761953330](https://github.com/kemallaydn/fac-pos-backend/actions/runs/43761953330): **109 tests, 0 failures, 0 errors, 0 skipped; Java25 BUILD SUCCESS; PostgreSQL16 Flyway V1-V8 PASS**. No controller, live payment, TMS submission, provider status API, or mobile integration. This documentation follow-up commit requires its own CI.
- Security: backend computes future canonical sale digest; client-supplied digest not trusted. Uncertain payment never retried. Identity Login and legacy `mobile-sales-new` unchanged.
- OPEN: verified money/currency units, product/pricing authority, stable client transaction generated prepayment, server canonical request, auditable state transitions, provider reconciliation, fiscal certification and mobile contract. See `docs/SALE_IDEMPOTENCY_V1.md`.

## POS-BE-007: Durable reconciliation intake and pending outbox (2026-11-16)
- Stacked branch `feat/pos-be-007-reconciliation-outbox` on POS-BE-006 feature commit `74f39b07d5bd31510302d018c633ac75889fef14`. Parent PR #19 head CI [#43762399069](https://github.com/kemallaydn/fac-pos-backend/actions/runs/43762399069) PASSED.
- V9 creates tenant/store/terminal/sale-key-scoped reconciliation cases, unique OPEN case per reserved sale key and unique PENDING `RECONCILIATION_REQUESTED` metadata event per case, with no customer/card payload.
- Internal-only `SaleReconciliationService` (default OFF via `FAC_POS_SALE_RECONCILIATION_ENABLED=false`) verifies principal/active terminal and original sale reservation, atomically creates case + pending event + audit. Duplicate intake returns same case without duplicate event/audit. Restricted `VIEW_REPORTS` read access for operators; **no payment, TMS/provider call, public HTTP route, worker or resolution method**.
- Feature code commit `3b889d948f900b4a5ae447366fae1a5110d6a783` verified on [Actions #43763284016](https://github.com/kemallaydn/fac-pos-backend/actions/runs/43763284016): **121 tests, 0 failures, 0 errors, 0 skipped, BUILD SUCCESS; Java25, PostgreSQL16 Flyway V1-V9**. Includes mocked service and real JPA/Testcontainers rollback tests. Documentation follow-up commit needs its own CI. See `docs/RECONCILIATION_OUTBOX_V1.md`.
- REMAINING: server-canonical money/price/tax, provider status contract, signed device admission, mobile journal integration, operator reconciliation and safe worker leasing. RESERVED does not equal paid/recorded; no automatic retry.

## POS-BE-007B: Read-only provider status probes and operator inventory (2026-11-16)
- Branch `feat/pos-be-007-operator-inquiry` stacked on POS-BE-007 PR #20 at `05640964300e880838bfcf987d09acb877718eb5`. Parent PR #20 head CI [#43763523943](https://github.com/kemallaydn/fac-pos-backend/actions/runs/43763523943) PASSED.
- New `SaleReconciliationInventoryService` returns bounded tenant/store-scoped OPEN case pages to verified `VIEW_REPORTS` users (default gated OFF). No public endpoint.
- Independent `AcquirerStatusProbe` and `TmsStatusProbe` read-only ports plus zero-network fallback implementations. `SaleStatusInquiryService` authorizes case and sale key before any probe; null/provider exception maps to UNKNOWN separately; `manualReviewRequired=true` always. `FAC_POS_SALE_STATUS_PROBE_ENABLED=false` by default.
- Mockito service tests and PostgreSQL16 scoped inventory integration tests added; **CI PENDING**. No provider transaction reference or real authenticated status endpoint has been verified; no payment retry/capture/refund, case resolution, outbox worker or HTTP financial endpoint. See `docs/RECONCILIATION_INQUIRY_V1.md`.

## POS-BE-007C: Verified provider reference correlation anchors (2026-11-16)
- Branch `feat/pos-be-007-provider-proof-binding` stacked on POS-BE-007B PR #21 at `688a1ae2b7f56534b12ef45223bb8b8fc9e2ade2`. The parent PR's latest CI #43764727790 remains in progress at branch creation; do not report it as passed.
- Flyway V10 creates immutable `pos_sale_provider_reference_bindings` with tenant/store/terminal/sale-key FK, ACQUIRER/TMS separation, unique reference reuse guard, issuer, keyed HMAC-SHA256 and evidence SHA-256; no raw provider reference or customer/card data.
- Default OFF `FAC_POS_PROVIDER_REFERENCE_BINDING_ENABLED=false` plus 32+ byte server-side HMAC secret requirement. `ProviderReferenceAttestation` is a separately verified local-cryptographic authority port; default implementation always DENIES.
- Internal service checks server-side actor/terminal permissions and original sale binding, then verifies evidence and records the anchor with an audit in one transaction. Same verified proof reuses stored binding; mismatch fails closed.
- Feature code commit `d9edebd0ff890d3e3897f966716c1073ac1b4ef9` verified on [Actions #43834857118](https://github.com/kemallaydn/fac-pos-backend/actions/runs/43834857118): **152 tests, 0 failures, 0 errors, 0 skipped; Java25 BUILD SUCCESS; PostgreSQL16 Flyway V1-V10 PASS**. Includes proof/HMAC unit tests, real database FK/uniqueness and audit rollback. Documentation head commit requires its own CI. No live vendor signer, authentic evidence, external status request, outbox delivery worker, payment authorization, or case resolution. See `docs/PROVIDER_REFERENCE_BINDING_V1.md`.

## POS-BE-007D: Provider reference encrypted escrow (2026-11-16)
- Branch `feat/pos-be-007d-reference-vault` stacked on POS-BE-007C PR #22 at `23d162383e521195a41610f16e2f667342a2b8c3` (parent head CI [#43835426984](https://github.com/kemallaydn/fac-pos-backend/actions/runs/43835426984) PASS). Parent PR #21 rerun [#43764727790](https://github.com/kemallaydn/fac-pos-backend/actions/runs/43764727790) PASS.
- V11 adds a scope-bound AES-256-GCM `bytea` escrow referencing immutable V10 verified bindings with composite FK. Random 96-bit nonce, 128-bit GCM tag, AAD includes merchant/store/terminal/sale/binding/provider/issuer/HMAC, independent v1 server secret; no raw reference persisted.
- `SaleProviderReferenceBindingService` writes escrow and audit in the same transaction when optionally enabled; verified HMAC-only records can be backfilled via fresh attestation; immutable duplicate and conflict checks. `ProviderReferenceResolver` permits only authenticated `VIEW_REPORTS` internal lookups tied to OPEN case and original sale key. No HTTP exposure.
- Flags `FAC_POS_PROVIDER_REFERENCE_VAULT_ENABLED=false`, `FAC_POS_PROVIDER_REFERENCE_RESOLUTION_ENABLED=false` by default, separate secret `FAC_POS_PROVIDER_REFERENCE_VAULT_KEY_V1`. No real vendor verifier, provider status I/O or case resolution. Unit, cryptography and PostgreSQL16/Testcontainers V11 rollback tests verified on code commit `8536e9a6660c30a427887b2f380b5f9887184a41`, [Actions #43837767459](https://github.com/kemallaydn/fac-pos-backend/actions/runs/43837767459): **173 tests, 0 failures/errors/skips, Java25 BUILD SUCCESS, Flyway V1–V11 PASS**. Documentation follow-up head CI pending. DB UPDATE/DELETE restrictions and key rotation remain production blockers. See `docs/PROVIDER_REFERENCE_VAULT_V1.md`.

## POS-BE-007E: Append-only provider vault V2 rewrap (2026-11-16)
- Branch `feat/pos-be-007e-vault-rotation` stacked on POS-BE-007D PR #23 at `1f01b8ecdcbe7dc3d5892b8371e400dd23daddf3`. Parent PR #23 code CI [#43837767459](https://github.com/kemallaydn/fac-pos-backend/actions/runs/43837767459) PASS (173 tests); latest documentation head CI #43838395601 pending at branch creation.
- Flyway V12 appends V2 escrow version rows with exact V10 binding composite FK, separated AES-GCM V2 domain/key, actor and timestamp; immutable UPDATE/DELETE blocker triggers for V10, V11 and V12 evidence tables.
- OWNER-authorized `ProviderReferenceRotationService` rewraps ONE V11 binding at a time into immutable V12 without modifying V1. Audit writes in same transaction, same V2 duplicate is idempotent, existing V2 takes read priority and integrity errors never downgrade to V1.
- `FAC_POS_PROVIDER_REFERENCE_ROTATION_ENABLED=false` by default. Distinct `FAC_POS_PROVIDER_REFERENCE_VAULT_KEY_V2`; no API, scheduler, production KMS or key-removal implementation. **New reference writes remain V1**, so rotation is staged and V1 secret retirement is NOT complete.
- V12 Java25/PostgreSQL16 immutability, scope FK, V1→V2 rotation, authorization and audit rollback tests verified at code SHA `61b6e4253ad8fa9e4f95516b7a6b4603361d8757` by [Actions #43840709787](https://github.com/kemallaydn/fac-pos-backend/actions/runs/43840709787): **190 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS; Flyway V1–V12 PASS**. Documentation HEAD CI pending. `docs/PROVIDER_REFERENCE_ROTATION_V2.md` covers key recovery, DB privileges and vendor trust gates.

## POS-BE-007F: V2 new-write cutover + scoped readiness (2026-11-16)
- Branch `feat/pos-be-007f-v2-write-cutover` stacked on POS-BE-007E PR #24 at `f71656b4aea2f1be127dbb7e1006c35ec4a6f99b`; parent exact-HEAD CI [#43841176362](https://github.com/kemallaydn/fac-pos-backend/actions/runs/43841176362) PASS.
- Config `FAC_POS_PROVIDER_REFERENCE_VAULT_WRITE_VERSION=1` remains default. Version 2 writes verified new provider refs directly to V12 AES-GCM, bound to trusted actor, no V1 copy; V1-only historical record must match verified reference before append. Existing V2 takes priority even after switching write mode to V1; no silent downgrade on corrupt/missing V2 keys.
- OWNER-only `ProviderReferenceVaultReadinessService`, default OFF `FAC_POS_PROVIDER_REFERENCE_READINESS_ENABLED=false`, reports store-scoped counts for V1-only, V2 and unattached verified reference bindings. **Never** authorizes V1 key deletion or global readiness.
- New unit and PostgreSQL16 integration tests for V2-only writes, V1/V2 mixed states, integrity rejection, missing actor/key, audit rollback and readiness verified on code SHA `7617fb772ae4ea55dca278f9cf28afcd12558b05`: [Actions #43845303029](https://github.com/kemallaydn/fac-pos-backend/actions/runs/43845303029), **206 tests, 0 failures, 0 errors, 0 skipped; Java25 BUILD SUCCESS; Flyway V1–V12 PASS**. Documentation HEAD CI pending. All provider attestation, financial endpoints, trusted payment status queries and automated TMS action remain OFF; `docs/PROVIDER_REFERENCE_V2_WRITE_CUTOVER.md`.

## POS-BE-007G: Global V1 write fence and optional startup guard (2026-11-16)
- Branch `feat/pos-be-007g-global-key-preflight` stacked on PR #25 at `91213cd0edb759fda32a2ff267d8c86d051c1adf`. Parent PR #25 code CI [#43845303029](https://github.com/kemallaydn/fac-pos-backend/actions/runs/43845303029) PASS (206 tests); documentation head CI #43846245946 was still in progress at branch creation.
- Flyway V13 global singleton `pos_provider_reference_write_policy` defaults `v1_writes_allowed=true`. V11 V1 INSERT acquires policy row SHARE lock; one-way manual closure rejects when any merchant/store has V1-only ciphertext, then prevents stale deployments from inserting V1. Reopening and deleting policy row are rejected by DB triggers; production DB grants still pending.
- Read-only `ProviderReferenceVaultRepository.globalCutoverSnapshot` provides one SQL snapshot across all merchants with V1-only, V2 and unattached verified binding totals. New `ProviderReferenceV1SafetyPreflight` is default OFF via `FAC_POS_PROVIDER_V1_SAFETY_PREFLIGHT_ENABLED=false`; when ON, requires enabled V2-only writer, V2 key, closed DB fence, zero V1-only records, otherwise startup fails.
- Mockito and isolated PostgreSQL16/Testcontainers V13 tests authored for default open, global counts, premature-close rejection, V2 writes after closure, stale V1 writer rejection, one-way policy and startup behavior. **CI PASS** on exact code commit `3ec03ac01e87e8056ef6d601b228130edf507ad9` via [Actions #43847530760](https://github.com/kemallaydn/fac-pos-backend/actions/runs/43847530760): **217 tests, 0 failures, 0 errors, 0 skipped; Java25 BUILD SUCCESS; PostgreSQL16 Flyway V1–V13 PASS**. Subsequent documentation commit CI pending. This is NOT V1 key-removal authorization; no provider signer, bank/TMS sync, payment or public API. See `docs/PROVIDER_V1_GLOBAL_FENCE.md`.

## POS-BE-007H: Independent privileged V2 vault integrity scan (2026-11-16)
- Branch `feat/pos-be-007h-v2-integrity-audit` stacked on PR #26 after its V13 CI [#43847530760](https://github.com/kemallaydn/fac-pos-backend/actions/runs/43847530760) PASS: **217 tests, 0 errors/failures/skips, Java25 BUILD SUCCESS, Flyway V1–V13 PASS**. Parent documentation-evidence commit head CI separate.
- New `ProviderReferenceAuditAuthority` has an always-DENY default implementation; merchant OWNER access is not fleet auditor authorization. `FAC_POS_PROVIDER_V2_INTEGRITY_AUDIT_ENABLED=false` default. No HTTP route.
- `ProviderReferenceV2IntegrityAuditService` scans up to 100 V2 rows/page with DB keyset pagination and REPEATABLE_READ per page; fetches immutable V10 binding scopes in batch, verifies each AES-GCM tag/AAD with V2 key, reports count/cursor/hasMore only. Never returns decrypted provider references or authorizes V1 key retirement.
- Mockito and real PostgreSQL16 wrong-key/valid-key/pagination tests verified at `934e1dc683c0b0593acaae87e4ed6d0f1bed9281`: [Actions #43851058084, attempt 2](https://github.com/kemallaydn/fac-pos-backend/actions/runs/43851058084), **229 tests, 0 failures/errors/skips, BUILD SUCCESS, Flyway V1–V13 PASS**. No global snapshot across pages, immutable access audit, KMS restoration, real officer issuer, bank/TMS status query or key removal. See `docs/PROVIDER_V2_INTEGRITY_AUDIT.md`.

## POS-BE-007I: Global V2 integrity scan access evidence (2026-11-16)
- Branch `feat/pos-be-007i-v2-audit-trail` stacked on POS-BE-007H PR #27 head `934e1dc683c0b0593acaae87e4ed6d0f1bed9281`. Parent CI #43851058084 in progress at branch creation; feature CI pending.
- Flyway V14 appends immutable (UPDATE/DELETE-denied) per-page event records with HMAC-pseudonymized actor and cursor, DENIED/STARTED/SUCCEEDED/FAILED outcome and verified-vs-claimed identity flag, never raw provider references/ciphertext/identity.
- `ProviderReferenceV2AuditTrail` uses dedicated Base64 HMAC secret, independent REQUIRES_NEW DB transactions. Enabled global scans fail closed if the audit key or journal write is unavailable. `STARTED` survives a read-only page rollback, and `ProviderReferenceV2IntegrityAuditService` records success, failures and authorization denials without PII in DTOs.
- Unit and PostgreSQL16/Testcontainers Flyway V14 append-only, pseudonymization, transaction survival, contradictory-terminal-outcome guard and invalid-key tests verified at code HEAD `b473215e0b99f354a1bc0f1fa11d890592977069`: [Actions #43855462265](https://github.com/kemallaydn/fac-pos-backend/actions/runs/43855462265), **239 tests, 0 failures/errors/skips, Java25 BUILD SUCCESS, Flyway V1–V14 PASS**. Documentation HEAD CI pending. Default global security authority still denies everyone, feature OFF, no public endpoint, real signed provider status adapter or key retirement. See `docs/PROVIDER_V2_INTEGRITY_AUDIT_TRAIL.md`.

## POS-OPS-006: PR #19–28 integration-readiness gate (2026-11-16)
- Added `src/test/java/com/fac/pos/system/FinancialSafetyDefaultsTest.java`: reads the packaged `application.yml` and asserts financial, reconciliation, provider, PMS, terminal trust and global audit features are default OFF, while new vault writes remain V1 by default. New test CI pending.
- Added `docs/PR_19_28_MERGE_READINESS.md`: exact ten-PR dependency graph, code/CI evidence, bottom-up merge procedure and distinct nonproduction vs production approval gates. Current chain comparison at review: 174 commits ahead of main, 0 behind, 76 changed files.
- No merge, live payment/provider API, V1 write fence closure or key retirement performed; all stacked PRs remain Draft pending review.

## POS-BE-007J: Runtime HTTP route release gate (2026-11-17)
- Branch `feat/pos-be-007j-http-attack-surface-gate` stacked on PR #28 after exact code HEAD `70b79053f9e7d566b88b9028d465687b0d19a8b9` passed [Actions #43858111083](https://github.com/kemallaydn/fac-pos-backend/actions/runs/43858111083): 241 tests, Java25, PostgreSQL16 Flyway V1–V14.
- Existing real Identity Login/Testcontainers integration test extended to inspect ACTUAL Spring MVC registered FAC POS application routes, enforcing exactly `GET /api/v1/system/ping` and `GET /api/v1/auth/me`; additionally uses active test JWT to assert 403 on six unimplemented financial/auditor mutations. No new endpoint added. **New branch CI pending.**
- See `docs/HTTP_ATTACK_SURFACE_GATE.md`. All provider queries/financial transactions and global secret retirement remain OFF; no merge.

## POS-BE-007K: Restricted evidence DB runtime role preflight (2026-11-17)
- Branch `feat/pos-be-007k-db-role-preflight` stacked on PR #29 at code SHA `d636dddba5f9efe808aa8c71435a069e9d409af9`, parent [CI #43969615066](https://github.com/kemallaydn/fac-pos-backend/actions/runs/43969615066) PASS (**243 tests, 0 failures/errors/skips, Java25, PostgreSQL16 Flyway V1–V14**).
- Added default OFF `FAC_POS_EVIDENCE_DB_ROLE_PREFLIGHT_ENABLED`: startup fails for privileged/superuser/DDL-capable app DB user and UPDATE/DELETE/TRUNCATE or owner privileges on five immutable provider evidence/policy tables, without exposing role information in errors.
- PostgreSQL16 Testcontainers test exercises actual migration owner and separate restricted login, effective UPDATE/CREATE/TRUNCATE grants. No production GRANT/REVOKE executed. **New branch CI pending**.
- Deployment still requires independently configured migration credentials, restricted runtime role and external audit/key management; see `docs/EVIDENCE_DB_ROLE_PREFLIGHT.md`. No live payments, provider status calls, global audit authority or V1 key retirement.

## POS-BE-007L: production Flyway job isolated from runtime (2026-11-17)
- Branch `feat/pos-be-007l-production-migration-boundary` stacked on PR #30 exact code SHA `83cfe9c40a0723e8fc469ebe34d84eafd8cd8523`, parent [Actions #43972768541](https://github.com/kemallaydn/fac-pos-backend/actions/runs/43972768541) PASS (**248 tests, 0 failures/errors/skips; Java25 + PostgreSQL16 Flyway V1–V14**).
- Added `application-production.yml`: runtime uses mandatory `DB_URL/DB_APP_USER/DB_APP_PASSWORD`, Flyway disabled, JPA schema validate, evidence DB role preflight ON. Migration secrets must NOT be present in application process.
- Added `scripts/run-production-flyway.sh`: independent Flyway CLI migration job invoked with secret environment variables (never command arguments), same-DB and distinct-role checks, release migrations only. NOT executed against any production DB.
- Added packaged profile and script gate tests plus real PostgreSQL16/Testcontainers production-profile Spring Boot startup with separate migration owner and restricted application connection. Code CI #43975751522 PASSED on commit `4a0ef9702738428695c5da9df10175f0978358d5` (**257 tests, no errors/failures/skips; Flyway V1–V14**), documentation HEAD CI pending. See `docs/PRODUCTION_DB_MIGRATION_BOUNDARY.md`.
- Still no actual deployment role grants, migration runner provisioning, real provider status/signed proof, independent security officer or live payments. All stacked PRs remain Draft; no main merge or key retirement.

## LEG-138 | Güvenli audit action / approvalRef kaydı (2026-11-29, source branch)

- [LEG-138 backend issue #143](https://github.com/kemallaydn/fac-pos-backend/issues/143) kapsamında `PosAuditService.record` artık yalnız sabit-format büyük harf action ve provizyon/ilk OWNER kurulumuna ait kısa, güvenli biçimli approval tracking ID kabul ediyor. Hatalı metin, e-posta, URL, ham JSON, Bearer/JWT gibi şüpheli içerik veritabanına yazılmadan reddediliyor; hata mesajı girdi değerini tekrarlamıyor. Önceden onaylı `APPROVAL-REF-001` ve mevcut UUID audit alanları değişmiyor; OWNER GET zaten ham onay referansı döndürmüyor.
- [Risk ve kabul sınırları](docs/LEG_138_AUDIT_INPUT_SAFETY.md): `PosAuditServiceTest` geçerli/ret kayıtlarını, yanlış action/secret/PII no-save, OWNER audit DTO alanlarını kontrol ediyor. `docs/legacy-parity/FEATURE_MATRIX.md` LEG-138 **P** (kısmi kaynak temeli), güvenlik incelemesi ve tüm logger/HTTP/SDK sink auditleri yapılmadı. Exact-head Java25/Maven/PostgreSQL CI bu kayıt sırasında **NOT RUN**, prod/gerçek para/harici PSP/fiscal **NOT ENABLED**.


## LEG-140 | Salt okunur PMS kaynak kapısı: oran/eşzamanlılık/iptal kontrolü (2026-11-29, source branch)

- [Backend issue #144](https://github.com/kemallaydn/fac-pos-backend/issues/144) legacy `src/network/ServiceBusApi.js` dinamik endpoint, raw body logging, eski Basic/HTTP değerleri ve explicit source limit/timeout/cancel eksikliği OBSERVED; yeni POS'a taşınmadı. `PmsReadOnlyRequestGate`: default OFF PMS connector'da yalnız `getItem` kimlik lookup için per-JVM/per-source 4 concurrent + 32 started/1s monotonic cap, fail-closed UNKNOWN, önceden interrupt olan thread'e hiç HTTP yok, uçuşta hata/interrupt olduğunda slot release, otomatik retry yok. Mevcut HTTPS origin, no-redirect, 2s connect, 5s request ve bounded JSON korunur.
- `PmsReadOnlyRequestGateTest` deterministik clock/rate/concurrency/interruption ve `LegacyHttpPmsCatalogPortTest` satürasyon, deliberate second call, IOException/timeouts/concurrent slot release, interrupted no-call testleri. [Kapsam ve kalıcı eksikler](docs/LEG_140_PMS_SOURCE_ADMISSION.md); `docs/legacy-parity/FEATURE_MATRIX.md` LEG-140 N→P **yalnız partial PMS getItem source**. Exact-head Java25 Maven/PostgreSQL16 CI henüz doğrulanmadı; gerçek provider/staging/PSP/TMS/fiscal, dağıtık rate/WAF ve response stream zorunlu iptal **NOT RUN**. Security-review ve issue açık. Finansal feature flag değiştirilmedi.


## LEG-141 | İlk kasiyere bağlı işlem UUID tekrarı (2026-11-29, source PR)

- [Backend issue #145](https://github.com/kemallaydn/fac-pos-backend/issues/145): frozen `TransactionService.js` `beginTransaction` POST başlık/satış/ödeme alanlarını gönderirken sabit UUID ve duplicate statüsünü kanıtlamıyor. Yeni POS'ta mevcut V8 `(merchant_id,client_transaction_id)` unique ve immutable ilk actor/digest/merchant/store/terminal, `ON CONFLICT DO NOTHING`, sunucu kaynaklı aktif terminal yetkisi zaten var. `SaleIdempotencyService.reserve` artık ilk `created_by_user_id` ile her replay'deki **yetkili userId** eşleşmesi ile tam stored tenant/UUID/actor/id/RESERVED kontrolü yapıyor; aynı işyerinde farklı yetkili kasiyer aynı UUID+belge özetiyle ilk kimliği sahiplenemez ve genel conflict görür. Ödeme veya TMS çağrısı yok, rezervasyon default OFF.
- `SaleIdempotencyServiceTest`: farklı kasiyer, hatalı stored actor/tenant/UUID/state/id, önceki doğru duplicate davranışı. `SaleIdempotencyRepositoryIntegrationTest`: PostgreSQL'de 2 farklı aktörün aynı UUID INSERT çatışmasında ilk aktörün ve digest'in değişmediği. [Kaynak, risk ve eksik onaylar](docs/LEG_141_ORIGINAL_ACTOR_IDEMPOTENCY.md); `docs/legacy-parity/FEATURE_MATRIX.md` LEG-141 N→P yalnız kaynak iç servis. Exact-head Java25 Maven/PostgreSQL16 CI **NOT RUN (source branch)**, Android cihaz gerçek UUID tekrar başlatma, authenticated staging, fiziksel terminal/PSP/TMS/fiscal sözleşmeleri, workflow handover, full güvenlik kabul **NOT RUN**. Issue #145 açık kalıyor.

## LEG-145 | Eski ödeme kodlarının güvenli fixture/edge-case temeli (2026-11-29, test-only PR)

- [Backend issue #147](https://github.com/kemallaydn/fac-pos-backend/issues/147): pinned `Payment/utils.js` kaynak kodu 0 kart, 1 nakit, 2 diğer, 3 puan, 5 Tompay, 7 Promni, 8 veresiye, 9 kredi, 10 Hopi, 13 HopiPay; type 4 paraüstü paid toplamına eklenmez. Eski `parseFloat(key)*100`, zero/NaN kalan ödeme fallback, float round, cash/other change ve type11/13 rotalama / type8||9 condition belirsizliği canlı POS'a kopyalanmadı. `leg-145-payment-types.csv` test kaynak envanteri ve `LegacyTenderGoldenFixtureTest` mevcut dormant `SplitTender` CASH/CARD-only mantığında 1 kuruş, 0.10+0.20 kuruş kesinliği, 30+70 split, Long.MAX_VALUE, para birimi/ölçek farklılığı, overpay/underpay, UNKNOWN sonrası ikinci ödeme kilidi ve tekrar yok testlerini kayda aldı. Yalnız test/docs, yeni production adapter/endpoint/SDK/DB/provider/gerçek tahsilat YOK.
- [Detaylı karakterizasyon ve açık güvenlik/provider kapıları](docs/LEG_145_TENDER_GOLDEN_FIXTURES.md); backend `docs/legacy-parity/FEATURE_MATRIX.md` LEG-145 N→P yalnız test-source. Java25/Postgres16 exact-head CI henüz doğrulanmadı, real PSP/TMS/fiscal/currency/receipt/terminal, sanitized provider fixture, staging, Android ve security review NOT RUN; backend LEG #147 açık. Paralel backend #171 merge gerektiren PostgreSQL CI #46266193201 hâlâ kontrol altında.


## POS-INT-009 | Mobile LEG-075 kısmi kaynak kanıtını Backend ana matrise eşitle (2026-11-29, docs-only)

- [Mobile issue LEG-075 #115](https://github.com/kemallaydn/fac-pos-mobile/issues/115): [Mobile PR #223](https://github.com/kemallaydn/fac-pos-mobile/pull/223) MERGED `main=ad0a2178b25f05a9a67a8cd1fcc1b02dbde04c12` after exact-head `42261cfba2c8e72e16cd5f6cdf564b4474a2d4ed`, [Mobile JS CI #46270366127](https://github.com/kemallaydn/fac-pos-mobile/actions/runs/46270366127) 55 suites/**377/377 Jest PASS**, TypeScript PASS, 0 ESLint errors, HTTPS source success and [Source Contracts #46270366200](https://github.com/kemallaydn/fac-pos-mobile/actions/runs/46270366200) SUCCESS. Frozen `Payment/utils.js` has UI HopiPay type13 vs modal case11 vs reducer/handler type13; Hopi points 10 separate. Mobile `legacyHopiPayCodeEvidence.ts` read-only/dormant `CONFLICT_BLOCKED` 11/13, `providerApproved:false/paymentAllowed:false`; no alias rewrite or provider call. Backend duplicate 145-item matrix LEG-075 N→P mirrors only source characterization; Backend LEG-145 P remains test-only after own [#172](https://github.com/kemallaydn/fac-pos-backend/pull/172) 511/511 PASS MERGED. No production backend code, payment API, SQL, PSP/TMS/fiscal or native route changes. Signed provider methods, real auth/merchant/terminal, refund/void/reconciliation, Android hardware/staging/security NOT RUN, Mobile #115 remains OPEN. This backend docs-only PR requires independent exact-head Backend Verify CI green.

## 2026-12-10 | LEG-138 #143 closed audit action vocabulary

- Inspected all 21 discovered `PosAuditService.record` production callers. Replaced syntax-only audit action admission with exact set of 34 existing producer codes, preserving event schema, historical data, approval tracking reference rules and OWNER history projection. Two regression tests authored. No DB migration, direct SQL guard, provider/financial activation or general PII compliance claim. Local tests NOT RUN; CI pending. #143 remains open.

## 2026-12-10 | LEG-018 #101 | barcode alias contract limit

- Backend alias append now checks merchant/product count against the existing mobile 200-barcode decoder bound. The 200th barcode remains valid; further appends return 409 without version/audit mutation. Shared list/search mapping rejects oversized historical identities instead of truncating. OpenAPI bound updated; four regression tests authored. No DB migration, provider change, product activation or financial authority. Local tests NOT RUN; full exact-head CI required. #101/#178 remain open.

## 2026-12-10 | LEG-018 #101 concurrent alias boundary

- #275 full Java25/PG16 CI #48569460267 SUCCESS, merged 1e618ee8829bcb5c17228fad3bfc31036780843e. Added two synchronized-start HTTP/JWT/PG16 tests for final available alias and duplicate barcode competition across products, checking exact outcome, version, ownership and audit rollback. No production source or DB migration; local tests NOT RUN; exact-head CI pending. Provider and device acceptance remain open.

## 2026-12-10 | LEG-018 #101 coherent internal catalog page snapshot

- Manager list and attested-terminal identity search now read each product slice and bounded alias batch in one read-only REPEATABLE_READ transaction, including existing initial authorization. No cross-request pagination consistency or financial authorization guarantee. Real PostgreSQL HTTP regression authored with a controlled concurrent atomic name/alias fixture change; in-flight page retains old snapshot and fresh read sees both edits. Local tests NOT RUN; exact-head Java25/PostgreSQL CI required. No schema, flags, price/stock/payment or production change. #101 remains open.


## 2026-12-12 | POS-CAT-006 #161 | Bounded unit-proposal continuation

- Preserve all returned unverified unit definition and conversion candidates at page 1000 while returning hasNext=false; earlier pages retain normal Slice continuation. Two service regressions (eight boundary cases) verify exact rows, permission, no mutation/audit and rejection beyond the bound. OpenAPI semantics clarified for both reads. Full Java/PostgreSQL CI required; local tests NOT RUN. Existing external measurement, hardware, pricing, stock, payment and rollout gates unchanged. [Session](docs/agent/sessions/2026-12-12-unit-proposal-final-page.md).

## 2026-12-12 | POS-BE-018 / POS-BE-002 | Fully scoped draft payload reads

- Exact draft GET and create/update response readback select by merchant/store/terminal/verified author/draft ID in SQL before materializing JSON. Retain service-level scope and exact-ID verification; existing 404/409 semantics and version CAS unchanged. Two unit regressions and extended PostgreSQL repository fixture cover scope mismatch and malformed foreign JSON nonmaterialization. Full local Java/PostgreSQL NOT RUN; require exact-head Verify before merge. No schema, API shape, financial/provider/device or production changes. [Session](docs/agent/sessions/2026-12-12-draft-owned-read-sql.md).

## 2026-12-12 | LEG-016 #100 / LEG-017 | Consistent category identity read admission

- Reuse bounded literal Unicode admission for persisted category display names and reverse category product descriptions. Malformed historical labels fail closed before publication; invalid category labels also block new assignment proposals. Valid Turkish/supplementary labels and exact links preserved. No automatic normalization, repair or deletion; historical data and audit remain unchanged. Two service tests and one actual PostgreSQL fixture regression authored, full local Java/PG NOT RUN, exact-head Verify required. No schema, API shape, flags, provider, price, inventory or financial changes. [Session](docs/agent/sessions/2026-12-12-category-read-label-integrity.md).

## 2026-12-25 | Combined LEG-008 #96, LEG-016 #100, LEG-018 #101

- Consolidates three reviewed source candidates: scoped user/merchant/store/terminal/key authorization; bounded unverified category/assignment/projection and product/alias identity read integrity. No API/schema changes, publication, stock, price or payment authority. Prior session checkpoints' not-pushed / PostgreSQL NOT RUN snapshots are historical: #101 remote 6f66153, #100 f350b054, #96 1b050bac; their scoped local PostgreSQL acceptance and the combined checks now passed.
- Java25/Maven3.9.11: 720/720 non-Docker tests; 25/25 catalog HTTP/JWT/RBAC and 16/16 category/review integration tests, real clean UTF8 PostgreSQL16.16, 63/63 Flyway migrations per database. Testcontainers connection harness only temporarily switched to localhost; exact assertions and app source preserved. No other Docker classes/CI/production/real hardware/provider was run. Branch only, no main merge. [Consolidated session](docs/agent/sessions/2026-12-25-catalog-auth-consolidated.md).

## 2026-12-25 | POS-CAT-006 #161 | Unverified unit candidate scope integrity

- Unit proposal and conversion candidate service boundaries enforce exact identity/tenant, valid stored unit semantics, reduced ratios and canonical UUID order. Fail closed for impossible/duplicate pages and malformed graph/lock before writing, retaining the existing forest rule. No authority change, published unit, monetary or provider path, API/DB changes.
- Local Java25 focused 20/20, full non-Docker 724/724, real PostgreSQL16.16 UTF8 unit/conversion service integration 13/13 and Flyway 63/63. Local-only temporary connection harness restored; no CI/production/device/provider. #161 stays OPEN. [Session](docs/agent/sessions/2026-12-25-pos-cat-006-unit-scope-integrity.md).

## 2026-12-25 | #101/#98 | Exact catalog point identity integrity

- Point lookup verifies exact merchant/barcode/requested product ID and active status; invalid persisted SKU and alias code cannot escape identity-only reads. Existing leading-zero string and NOT_FOUND semantics preserved. No provider, publication, monetary fields, stock or API/schema change.
- Java25 targeted 27/27, non-Docker 727/727, existing catalog HTTP/JWT/RBAC 25/25 against clean UTF8 PostgreSQL16.16 (63 migrations); test-local connection-only harness restored. No CI/production/device/provider. [Session](docs/agent/sessions/2026-12-25-leg-018-exact-point-identity.md).

## 2026-12-25 | POS-ARCH-003 B135/B137 | Correct stock contention evidence

- Existing mixed single/basket test wrongly counted single-item INSUFFICIENT replay receipt as held stock. Untouched main reproduces 2/24 original assertion failures, candidate 24/24; same runtime/test code on both and exclusive HELD/reserved-atom assertions passed. Correct only test expectations, assert HELD vs INSUFFICIENT, actual hold states, denied batch rollback, deterministic both winner orders and immutable replay; 24 race repetitions. No app, schema, authority or contract changes.
- Corrected class 44/44 and all 31 real PostgreSQL16.16 UTF8/SCRAM integration classes 305/305 PASS, temporary per-class local lifecycle adapter only, no Docker/CI/provider/device/production; prior runtime non-Docker 727/727. [Session](docs/agent/sessions/2026-12-25-stock-hold-contention-evidence.md).

## 2026-12-25 | LEG-102 #133 | Day report projection integrity

- Existing default-off reservation-day report rejects internally inconsistent aggregate counts/amounts and cross-currency cohort >200; preserves exact minor-unit decimals and separate unbound reservations. Validate net+tax and cash+card conservation using overflow-safe arithmetic. No reader, contract, flag, schema or provider/financial authority change. #133 stays OPEN.
- Java25/Maven: 729/729 non-Docker, 10/10 service unit tests and existing real PG16.16 UTF8/SCRAM synthetic split-tender integration 27/27 (reader-to-service pending/completed/reconciliation), temporary test lifecycle harness only. No CI, live financial/provider/device, staging/production acceptance. [Session](docs/agent/sessions/2026-12-25-leg-102-report-total-integrity.md).

## 2026-12-25 | Consolidated integrity candidate verification

- Exact combined source integrates catalog/auth/unit/point, stock contention test correction and #133 report boundary. Full local Java25/Maven 729/729 non-Docker + 305/305 PostgreSQL16.16 integration tests (31 classes), total 1034/1034, zero errors/skips, all disposable servers stopped; temporary lifecycle adapter only, no production/CI/device/provider acceptance or main merge. [Session](docs/agent/sessions/2026-12-25-fac-pos-integrity-verified.md).

## 2026-12-25 | LEG-033 #103 | Private price draft scope and revision integrity

- Existing default-OFF private draft paths verify exact merchant/store/product/draft/currency and valid unapproved amount, active scoped product, create/read/revise receipt including version before audit. Read final version, refuse overflowing revision with existing stale conflict. No price authority, response/permission/schema/provider/production change. #103/#207 remain OPEN.
- Local Java25/Maven 733/733 non-Docker; 11/11 service, 32/32 related real PG16.16 UTF8 integration tests (6 classes, 7/7 draft CAS/rollback incl final version), 63 migrations. Disposable temporary lifecycle adapter only, no CI/live/device/provider. [Session](docs/agent/sessions/2026-12-25-leg-033-draft-integrity.md).

## 2026-12-25 | LEG-005 #95 | Terminal activation proof scope

- Existing default-OFF owner-only internal activation validates exact actor, terminal, challenge and trusted-device key scope, consumed interval and revocation before any resolver/provider verification or audit. Reject inconsistent repository responses fail-closed; no new authorization, route, schema, flag or provider.
- Local 732/732 non-Docker; 11/11 synthetic activation unit tests and 8/8 real PG16.16 owner-terminal lifecycle tests. No real provider/hardware/staging/production/CI. #95 remains OPEN. [Session](docs/agent/sessions/2026-12-25-leg-005-terminal-activation-scope.md).

## 2026-12-25 | Consolidated draft/terminal integrity verification

- #103 and #95 staged slices integrated with prior catalog/auth/unit/point/report/stock evidence. Exact combined Java25/Maven 736/736 non-Docker + 306/306 real PG16.16 tests (31 classes), total 1042/1042, no error/failure/skip; all disposable clusters stopped. Pristine Maven package SUCCESS. No CI/main/provider/device/financial authority/production; external acceptance OPEN. [Session](docs/agent/sessions/2026-12-25-fac-pos-draft-activation-verified.md).

## 2026-12-25 | LEG-003 #94 | Historical rejection replay authorization

- Existing default-off financial review rejects inconsistent locked/loaded request identity and same requester; same-owner duplicate rejection revalidates archived command and current authorization after read before returning idempotent result. No financial eligibility, decision execution, record rewrite, flag, API or schema change. #94 remains OPEN.
- Local Java25 736/736 non-Docker, actual PG16.16 SplitTenderJournalIntegrationTest 27/27 incl revoked owner during replay, one rejection/audit, no local cancellation. Temporary local lifecycle harness only; no real financial/provider/production/device/CI. [Session](docs/agent/sessions/2026-12-25-leg-003-rejection-replay-scope.md).

## 2026-12-25 | LEG-018 #101 / LEG-012 #98 | Exact SKU page integrity

- Shared authenticated catalog page now rejects exact duplicate SKU on different product IDs before alias read, matching V36 merchant-wide exact unique SKU and companion mobile decoder. Preserve distinct case and leading zeros; no query, wire, schema, authority or device/provider changes.
- Local Java25 738/738 non-Docker; 59/59 targeted (29 service/list + 30 real PG16.16 catalog schema/HTTP JWT/RBAC), exact SKU variants and inactive uniqueness verified. No CI/main/provider/device/production. [Session](docs/agent/sessions/2026-12-25-leg-018-exact-sku-page.md).

## 2026-12-25 | Consolidated replay and exact SKU verification

- Exact combined #94 and #101/#98 staged hardening with prior candidate: full Java25/Maven 738/738 non-Docker +307/307 real PG16.16 tests (31 classes), total 1045/1045, pristine Maven package SUCCESS. No failure/error/skip; all disposable clusters stopped. No CI/main/production/provider/device or financial action. [Session](docs/agent/sessions/2026-12-25-fac-pos-replay-sku-verified.md).

## 2026-12-25 | POS-BE-023 | Own draft history tuple integrity

- Existing bounded own-terminal history validates returned rows, exact UUID uniqueness, version/count, microsecond date bounds and strict descending timestamp/unsigned PostgreSQL UUID order including exclusive cursor. Empty/short pages valid; existing mobile decoder already matches; no API, schema, query, stock, finance or provider change.
- Java25 full non-Docker 740/740, targeted 27/27 incl 19 service,6 controller,2 actual PG16.16 repository→service. No CI/main/device/provider/production. [Session](docs/agent/sessions/2026-12-25-pos-be-023-draft-history-integrity.md).

## 2026-12-25 | POS-BE-018 | Persisted display-only draft readback integrity

- Reuse existing nonfinancial line admission at persisted GET/latest/create/update response: bounded exact barcode identity, distinct barcode, quantity 1..999, bounded nonblank display fields, valid version and microsecond-compatible timestamp. Historical invalid JSON fails closed; no text normalization/API/query/schema/authority change. Mobile companion aligned.
- Java25 742/742 non-Docker; 29/29 targeted incl 21 service,6 controller,2 actual PG16.16 repository→service with synthetic invalid historical line. Prior exact history candidate 1047/1047 full and pristine package. No CI/main/device/provider/production. [Session](docs/agent/sessions/2026-12-25-pos-be-018-draft-readback-integrity.md).

## 2026-12-25 | LEG-011 #97 / LEG-140 #144 | Strict PMS response envelope

- Existing disabled-by-default read-only PMS transport rejects ambiguous JSON duplicate keys (nested too) and trailing root tokens using transport-local reader. Valid single object/size/deadline/no retry/UNKNOWN behavior preserved; no shared mapper, contract, config, credential, provider authority or financial/price/stock change.
- Local Java25 29/29 targeted transport/mapper/guard/service (synthetic loopback), 744/744 full non-Docker. No external provider, device/staging, CI or production. #97/#144 stay OPEN. [Session](docs/agent/sessions/2026-12-25-leg-011-pms-json-integrity.md).

## 2026-12-25 | LEG-138 #143 / POS-BE-022 | Owner audit scope and allowlist integrity

- Existing read-only nonfinancial OWNER history validates exact active identity, user, merchant and owner membership; validate full limit+1 witness batch against action allowlist, exact event/subject/time, unique UUID and strict unsigned PostgreSQL UUID keyset. Preserve nullable metadata, no extra field/security privilege/subsequent action.
- Java25 747/747 non-Docker and 39/39 targeted (7 service,2 controller,30 real PG16.16 JWT/identity integration). Prior exact PMS candidate 1051/1051 full and pristine package. No CI/main/production/device/provider; #143 OPEN. [Session](docs/agent/sessions/2026-12-25-leg-138-owner-audit-integrity.md).

## 2026-12-25 | LEG-033 #103 / B1.8 | Private review proposal snapshot integrity

- Existing default-OFF unapproved review proposal validates exact scoped draft/product, immutable save receipt equality before audit, exact historical proposal UUID/tenant/store and valid terms. Historical stale snapshots preserved without implying current approved price, unit/tax or publication. No API/schema/config/authority change.
- Local Java25 750/750 non-Docker, 41/41 target (9 service +32 actual PG16.16 pricing classes). Prior owner audit exact full 1054/1054, package PASS. No CI/main/device/provider/production, external #103/#207 OPEN. [Session](docs/agent/sessions/2026-12-25-leg-033-review-proposal-integrity.md).

## 2026-12-25 | LEG-005 #95 / POS-OPS-002 | Persisted proof expiry/signing precision

- Existing internal Ed25519 proof issuance now uses microsecond-safe persisted/returned expiry and consume time: prevents PostgreSQL rounding from changing epoch-millisecond signed payload. Exact 120s TTL/V1 signing bytes preserved; exact scoped locked terminal/challenge and canonical digest before resolver. No terminal activation or real trust authority/API/schema changes.
- Java25 752/752 non-Docker,29/29 targeted (8 proof +2 signature +11 activation +8 real PG16.16), deterministic near-boundary and real persisted expiry. Prior review candidate exact 1057/1057 and package PASS. No CI/main/provider/hardware/production. #95 OPEN. [Session](docs/agent/sessions/2026-12-25-leg-005-proof-expiry-integrity.md).

## 2026-12-25 | LEG-005 #95 | Trusted key admission/revocation scope

- Existing internal default-deny device-key service validates exact owner and locked terminal, immutable saved key receipt before audit, exact scoped nonrevoked key before revocation. No key authority, endpoint, flag, provider, schema or actual device activation change.
- Java25 755/755 non-Docker and 37/37 targeted (29 synthetic unit,8 actual PG16.16 lifecycle), no CI/main/real provider/hardware/production. Prior exact proof expiry full 1059/1059 and package PASS. #95 OPEN. [Session](docs/agent/sessions/2026-12-25-leg-005-key-admission-scope.md).

## 2026-12-25 | LEG-008 #96 / POS-BE-016 | Context and eligible terminal selection integrity

- Current POS user/merchant/membership/store exact active scope; global store UUID uniqueness and per-merchant exact code uniqueness; preserve equal names and same code across tenants. Eligible terminal exact top100 scoped active identities/codes and trust result snapshot; normal revoked/expired candidate excluded. No authority, wire/schema/flag or production change; mobile matching strict decoder.
- Java25 full 761/761 non-Docker,49/49 targeted (19 unit+30 real PG16.16 JWT context). Prior exact key scope full 1062/1062 and package PASS. No CI/main/provider/device/production; #96 OPEN. [Session](docs/agent/sessions/2026-12-25-leg-008-context-list-integrity.md).

## 2026-12-25 | Owner roster scoped page integrity

- Existing OWNER-only merchant roster verifies exact actor/tenant and active membership, bounded full limit+1 ascending PostgreSQL UUID page, exact selected user/assignment/referenced-store batch. Preserve inactive POS-user display, omit inactive stores, exact role behavior and no new identity/credential exposure. No query/schema/API/authority change.
- Java25 763/763 non-Docker,36/36 targeted (5 service+1 controller+30 actual PG16.16 JWT context). Prior exact context full 1068/1068 and package SUCCESS. No CI/main/provider/device/production. [Session](docs/agent/sessions/2026-12-25-operator-roster-page-integrity.md).

## 2026-12-25 | POS-BE-014 | Operator provisioning admission

- Owner admission/merchant lock precede target identity/store probes and POS user creation; exact active scoped readbacks are checked for owner, target, verified EMAIL, stores and memberships. Grant still independently authorizes, all writes remain transactional. Default OFF, no entrypoint, new privilege or real operator provisioning.
- 17/17 focused Java25 tests passed. Prior roster exact candidate 1070/1070 and pristine package SUCCESS. [Session](docs/agent/sessions/2026-12-25-pos-be-014-operator-provisioning-integrity.md).

## 2026-12-25 | LEG-002 #93 | Password session envelope and admission cleanup

- Existing default-OFF password adapter checks issued identity/session reference, bounded access token, future expiry and valid user response; rejects malformed envelope and revokes known issued sessions on denied or failed POS admission. No token or raw dependency details on cleanup failure. No shared library, endpoint, flag, schema or staging change. Mobile existing strict decoder bounds preserved.
- 11/11 focused source tests passed. Prior exact operator candidate 1075/1075 and pristine package SUCCESS. #93 release evidence OPEN. [Session](docs/agent/sessions/2026-12-25-leg-002-login-envelope-integrity.md).

## 2026-12-25 | LEG-141 #145 | Internal reservation contention evidence

- Internal default-OFF reservation validates actual authorized tenant/store/SELL actor and the exact new proposed ID on insert receipt. Twelve actual transactional PostgreSQL simultaneous same-UUID trials prove one stored reservation and original actor replay only, with changed digest, other cashier and auditor rejected. Synthetic test terminal evidence only, no real finance/provider or activation. No schema or public endpoint changes.
- 14/14 unit and 2/2 actual PostgreSQL focused tests PASS, prior exact login candidate 1080/1080 and pristine package SUCCESS. #145 external acceptance OPEN. [Session](docs/agent/sessions/2026-12-25-leg-141-reservation-service-contention.md).

## 2026-12-25 | LEG-002 #93 / LEG-140 #144 | Atomic login throttle rollover

- One DB time sample drives reset count, window start and update timestamp together; existing 60s, 8-account/30-source limits and HMAC-only persistence unchanged. Null key fails closed. Real two-node 16-attempt expired-window contention allows precisely 8, denies 8 and counts all 16 in both buckets; no credential/session/provider/device activity in this new test.
- 17/17 targeted unit,31/31 actual PostgreSQL JWT/context tests PASS. Prior exact reservation candidate 1083/1083 and package SUCCESS. No main/CI/live/flags/schema changes. [Session](docs/agent/sessions/2026-12-25-leg-002-throttle-window-integrity.md).

## 2026-12-25 | POS-BE-004 | Offline owner bootstrap integrity

- Exact active identity and existing POS user checked before merchant creation; exact saved merchant/user/store/membership receipt before audit, inactive users denied, existing global name preserved. Two simultaneous synthetic commands for same merchant code create exactly one owner/store/audit with no losing identity's orphan POS user. Default OFF, no entrypoint or provider activation.
- 24/24 targeted unit and9/9 actual PostgreSQL owner lifecycle tests PASS. Prior exact throttle candidate 1084/1084 and package SUCCESS. No schema/permission/CI/main/production changes. [Session](docs/agent/sessions/2026-12-25-pos-be-004-owner-bootstrap-integrity.md).

## 2026-12-25 | LEG-005 #95 / POS-OPS-004 | Local revocation/witness integrity

- Exact authorized MANAGE_TERMINALS scope, locked terminal identity and PENDING register receipt; exact scoped active trust key and PENDING remote-cleanup receipt before success. Real concurrent local revoke produces one winner, one already-revoked denial, one pending obligation and audit. No actual provider revocation ACK, device activation, endpoint/schema/permission change.
- 9/9 targeted service and10/10 actual PostgreSQL owner/terminal tests PASS. Prior exact offline bootstrap candidate 1088/1088 and package SUCCESS. #95 OPEN. [Session](docs/agent/sessions/2026-12-25-leg-005-terminal-revocation-integrity.md).

## 2026-12-25 | LEG-012 #98 / LEG-018 #101 | Deterministic product page order

- Existing SQL createdAt DESC + PostgreSQL UUID unsigned DESC verified for each returned page; wrong order fails before alias read. Unchanged page-number contract, exact SKU/alias case and leading zeros, no cross-request snapshot claim. Actual HTTP owner/attested synthetic fixed UUID tie crossing sign boundary on two pages.
- 30/30 focused source +26/26 actual PostgreSQL HTTP tests PASS. Prior exact local terminal candidate 1093/1093 and package SUCCESS. No wire/schema/CI/main/live/provider change, #98/#101 OPEN. [Session](docs/agent/sessions/2026-12-25-leg-012-catalog-order-integrity.md).

## 2026-12-25 | LEG-002 #93 | Current-user response integrity

- Current POS user response and password adapter share nonblank <=160 display-name contract, rejects non-visible whitespace-only historical names before token/DTO return, preserves valid raw Turkish and Unicode names. Actual JWT /me denies malformed historical row and preserves valid display name. No edit or identity/provider/role/schema change.
- 16/16 targeted unit +32/32 actual PostgreSQL JWT/context tests PASS. Prior exact catalog order candidate 1095/1095 and package SUCCESS. #93 release gates OPEN. [Session](docs/agent/sessions/2026-12-25-leg-002-current-user-response-integrity.md).

## 2026-12-25 | LEG-033 #103 | Readiness diagnostic snapshot

- Real baseline race reproduced: concurrent synthetic draft revision during readiness read yields impossible mixed snapshot. Fixed REPEATABLE_READ + exact authorized proposal/draft/product scope: in-flight BLOCKED matching diagnostic then next BLOCKED stale; all mandatory unverified blockers unchanged, no amount/tax/approval exposed.
- 10/10 targeted unit +5/5 actual PostgreSQL HTTP readiness tests PASS after exact baseline expected failure. Prior exact current-user candidate 1097/1097 and package SUCCESS. No main/CI/schema/flags/provider/live change. [Session](docs/agent/sessions/2026-12-25-leg-033-review-readiness-snapshot.md).

## 2026-12-25 | LEG-033 #103 / POS-ARCH-003 #207 | Integrity-only finding scope

- Exact independent OWNER, scoped claim/proposal/draft/product and immutable persisted integrity-only finding receipt checked; historical receipt validates scope and outcome/digest relation. Concurrent same-claim checks yield one MATCHED_UNVERIFIED/INTEGRITY_ONLY finding, one duplicate rejection, one audit; review remains BLOCKED.
- 11/11 targeted unit +9/9 actual PostgreSQL integrity tests PASS. Prior exact readiness candidate 1100/1100 and package SUCCESS. No provider/signature/legal approval, scope/flags/schema/CI/main/live change. [Session](docs/agent/sessions/2026-12-25-leg-033-integrity-finding-witness.md).

## 2026-12-25 | LEG-033 #103 / POS-ARCH-003 #207 | Unverified evidence claim scope

- Exact MANAGE_CATALOG actor and proposal/draft/product readbacks; exact immutable saved evidence claim receipt before audit; historical claim checks original proposal version and remains SUBMITTED_UNVERIFIED in consistent read. Concurrent identical fingerprint submissions yield one claim/audit, one duplicate rejection and BLOCKED readiness.
- 10/10 targeted source +6/6 actual PostgreSQL evidence tests PASS. Prior exact integrity finding candidate 1104/1104 and package SUCCESS. No source authority, price/approval, provider, schema/flags/CI/main/live changes. [Session](docs/agent/sessions/2026-12-25-leg-033-evidence-claim-witness.md).

## 2026-12-25 | LEG-033 #103 / POS-ARCH-003 #207 | Evidence vault plaintext snapshot

- Reproduced deterministic caller array mutation between digest and encryption, resulting decrypted bytes did not match claimed fingerprint. Fix private bounded snapshot used for both hashes and AES-GCM, wipe in finally; exact scoped actor/claim/review/draft/product and integrity-only receipt checks. No cipher/key/envelope format or external authority change.
- 11/11 targeted unit +7/7 actual PostgreSQL vault tests PASS, exact baseline expected red. Prior unverified claim candidate 1108/1108 and package SUCCESS. No real evidence/provider/CI/main/live. [Session](docs/agent/sessions/2026-12-25-leg-033-vault-snapshot-integrity.md).

## 2026-12-25 | POS-CAT-006 #161 / LEG-003 #94 | Conversion lock authority

- Reproduced prior stale manager authorization after merchant row lock wait/demotion. Fresh scoped current membership role scalar check after the same lock; validates exact active actor/store/merchant and existing MANAGE_CATALOG policy independent of cached JPA entity. Exact saved origin/ratio/actor witness, no conversion certification.
- 11/11 source +14/14 actual PostgreSQL graph tests pass after baseline expected failure; existing concurrent cycle guard maintained, denied stale writer leaves no candidate/audit. Prior exact vault candidate 1110/1110 and package SUCCESS. No flags/schema/CI/main/provider/live. [Session](docs/agent/sessions/2026-12-25-pos-cat-006-conversion-post-lock-admission.md).

## 2026-12-25 | LEG-003 #94 / LEG-016 #100 | Maker-checker review witness

- Exact authorized OWNER/category maker, saved immutable request/store/reviewer/version/decision before audit; original identity verified on replay. Review history rejects impossible bounds, repeated request or non-descending version; actual JWT second page returns original event without duplicate audit. REVIEW_ONLY_UNVERIFIED remains, no approval authority or DTO change.
- 17/17 source +16/16 actual PostgreSQL category/JWT tests PASS. Prior exact conversion candidate 1113/1113 and package SUCCESS. No schema/flags/CI/main/provider/live. [Session](docs/agent/sessions/2026-12-25-leg-003-category-review-witness.md).
