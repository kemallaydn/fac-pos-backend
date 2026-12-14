## POS-ARCH-003 | Filtered stock observation history contract marker

Successful scoped GET /api/v1/internal-stock-count-proposals with both exact productId and unitProposalId returns `X-POS-Stock-History-Filter: exact-product-unit-v1` (also for empty pages). Unfiltered GET and denied/malformed requests do not emit it. JSON and Cache-Control no-store unchanged; old clients remain compatible. A companion client can reject missing/unrecognized markers for filtered requests after matched backend deployment. The marker is not proof of historical completeness, live stock or financial authority.

## LEG-017 | Independent OWNER category review readiness (preflight)

`GET /api/v1/internal-category-proposals/{categoryId}/reviews/readiness?merchantId&storeId` is a read-only preflight under the same two default-OFF category proposal/review flags. The current verified actor must have OWNER + MANAGE_CATALOG in the exact active store and must differ from the immutable proposal author, using the same authorization helper as POST and original receipt recovery. HTTP 200/no-store returns exactly `{merchantId,storeId,categoryId,expectedVersion,status}`, where expectedVersion is the latest merchant-wide review version (canonical decimal string 0..999999999999) and status is REVIEW_ONLY_UNVERIFIED. Denied/self-review/non-OWNER is 403, missing proposal/disabled is 404, exhausted version is 409, malformed identifiers are 400 and missing verified identity is 401. No proposer/reviewer identity, UUID generation, review/audit write, reservation, approval or production authority. Successful preflight is a point-in-time observation only: POST independently checks current authorization and version CAS. Mobile must compare the preflight version and exact scope immediately before durable preparation; any denial, mismatch or unavailable result must stop before persisting or dispatching a new intent. Uncertain existing intents still require exact receipt recovery, not this endpoint.

## LEG-017 | Original OWNER exact review receipt recovery

`GET /api/v1/internal-category-proposals/{categoryId}/reviews/{requestId}?merchantId&storeId` is read-only and available only when both internal category proposal/review flags are enabled (default OFF). Verified current independent OWNER with MANAGE_CATALOG on the exact store is required; the recorded original reviewer, merchant, store, category and request must all match. Returns 200/no-store with the existing InternalCategoryReviewEvidence shape (requestId, merchantId, storeId, categoryId, version, decision, status, recordedAt), never reviewer identity, approval, price or stock. Another authorized OWNER's receipt and unknown ID return generic 404; missing identity or permission returns 401/403. No write, audit duplication, retry, reset or publication. Absence is not evidence of failure; the mobile durable journal must remain unresolved until a trusted exact receipt matches the original version+1 and decision. Mobile #392/#393 are related source foundations, not a completed end-to-end submission. Local tests NOT RUN; exact-head full backend CI required.

## LEG-102 | Recorded cash funding in the existing gated day report

`GET /api/v1/reports/day-sales-with-refunds-and-cash?merchantId&storeId&day` uses the existing default/production-OFF `fac.pos.sales.day-report-enabled` gate, verified identity and `VIEW_REPORTS` authorization before and after one scoped snapshot. Same 90-day Istanbul reservation cohort and max 200 sales. Cache-Control: no-store. Returns `{sales,refunds,cashFunding}`; each cashFunding row contains `{currency,minorDigits,bucket,recordedCount,missingCount,recordedAppliedMinor,missingAppliedMinor,recordedReceivedMinor,recordedChangeMinor,detailComplete}`. Bucket COMPLETED/PENDING/RECONCILIATION. Minor values canonical nonnegative int64 strings. Rows for confirmed cash only, with recorded vs missing evidence distinguished. Completed cash must reconcile exactly; pending and reconciliation applied cash bounded by confirmed funding. Not physical cash, net refunds or fiscal close. Existing endpoints unchanged. Mobile must verify this contract before adopting.

## POS-ARCH-003 B1.28 | Independent OWNER category REVIEW EVIDENCE, not published taxonomy

The existing V48 category and product-category records stay `PROPOSED_UNVERIFIED`. Separately default-OFF `fac.pos.catalog.internal-category-review-enabled` requires the existing category-proposal flag also ON, production both OFF. Versioned immutable V53 reviews are only OWNER review **recommendations**, never signed/legally approved categories, unit/price/tax/stock, sellable product tree, cashier access or financial approval.

`POST /api/v1/internal-category-proposals/{categoryId}/reviews`: required exact JSON `{merchantId,storeId,requestId,expectedVersion,decision}`, all UUID text except **canonical decimal-string** expectedVersion `0..999999999999`; decision only `READY_FOR_FURTHER_VERIFICATION` or `NEEDS_REVISION`. Trusted JWT + active same-merchant/store **OWNER** with `MANAGE_CATALOG` and a reviewer distinct from the original category proposer required before any evidence repository read/write; DB enforces active OWNER and no self-review even under direct SQL. The unique `requestId` is the caller's stable idempotency key; initial CAS version 0 -> review version "1", next expected 1 -> "2"; stale expected or mismatched exact key/scope/decision/version 409, identical replay 200 `replayed=true` with no audit mutation; first insert 201 `replayed=false`. No implicit retry on timeout. Response `{replayed,review:{requestId,merchantId,storeId,categoryId,version,decision,status:"REVIEW_ONLY_UNVERIFIED",recordedAt}}`, `Cache-Control:no-store`.

`GET /api/v1/internal-category-proposals/{categoryId}/reviews?merchantId&storeId&page=0&limit=20`: JWT OWNER or MANAGER/MANAGE_CATALOG, bounded pages 0..1000 and limit 1..50, newest review-version first. `{merchantId,storeId,categoryId,categoryStatus:"PROPOSED_UNVERIFIED",page,limit,hasNext,reviews:[review]}`. No read/write on cashier or audit-only roles; no external issuer/source. Responses never include approving actor ID, signed issuer, price/tax/unit, inventory balance or business approval. Unknown/foreign categories generic 404, bad input 400, role/store 403, missing bearer 401. Backend production and live cashier remain closed pending separately verified merchant/legal/issuer #207, staging and physical device/operator approvals.

## POS-ARCH-003 B1.27 | Unverified category -> active product IDs, privileged no-store GET (2026-12-08)

Backend strict source contract `GET /api/v1/internal-category-proposals/{categoryId}/products?merchantId&storeId&page=0&limit=20` (page 0..1000, limit 1..50). Existing `fac.pos.catalog.internal-category-proposal-enabled` default OFF and production OFF. Authentication is required, then service-level `MANAGE_CATALOG` authorization on exact merchant/store before category and product repo reads. Category ID must identify a `PROPOSED_UNVERIFIED` same-merchant proposal or 404. Result no-store and fields exactly:
`{merchantId,storeId,categoryId,status:"PROPOSED_UNVERIFIED",page,limit,hasNext,products:[{proposalId,originStoreId,productId,sku,description,status:"PROPOSED_UNVERIFIED"}]}`. Entries are only **currently active** same-merchant identity records, filtered before offset pagination and ordered by proposal createdAt DESC / ID DESC. Other-merchant role/store 403, missing bearer 401, bad UUID/page 400, missing/foreign category/disabled route 404; GET only (mutation route denied). V52 adds merchant/category paged history index; no approval, price, KDV, stock, inventory reservations, provider, checkout, quote, PSP or fiscal response fields. Pages are live, not snapshots; never treat as retail category product feed. Java25/PostgreSQL16 signed JWT + JUnit + OpenAPI tests required, device/merchant/staging NOT RUN; mobile LEG-017 #81 and backend #178/#207 remain open.

# Legacy API contract inventory (source-derived draft)

## POS-BE-061 (PROPOSED, default-off)

POST `/api/v1/sale-recovery/review-requests/{requestId}/submit` with merchantId/storeId/terminalId/clientTransactionId/caseId/evidenceId query UUIDs. No body, actor/decision parameter or provider operation. OWNER with REFUND and VIEW_REPORTS; both recovery-status-enabled and reconciliation-request-enabled must be true. Returns echoed IDs, original expiresAt and duplicate boolean; 409 for another request ID against the same evidence/requester; 403 for unauthorized or inconsistent scope. Exact replay may return an expired receipt; never renew or imply an approval. No-store; no automatic retry. Production false, no runtime grants supplied.

## POS-BE-060 (PROPOSED, default-off)

GET `/api/v1/sale-recovery/review-requests` with merchantId/storeId/terminalId/clientTransactionId/caseId/page/limit. OWNER + VIEW_REPORTS + REFUND, exact OPEN case. Returns requestId, evidenceId, ownRequest, requestedAt, expiresAt, state (PENDING/EXPIRED/HOLD_APPROVED/REJECTED), nullable decidedAt. Live offset pages; local review decisions only, never financial outcomes or release authority. No actor identifiers. GET `/api/v1/sale-recovery/review-requests/{requestId}` requires the same five scope UUIDs without paging and returns echoed scope plus one `entry` with identical fields; 404 on absent or foreign request, not financial outcome.

## POS-BE-057 (PROPOSED, default-off)

GET `/api/v1/sale-recovery/evidence` with merchantId/storeId/terminalId/clientTransactionId/caseId, page 0–1000 (default 0), limit 1–50 (default 20). OWNER + VIEW_REPORTS + REFUND; exact OPEN case. Echoed scope plus page, hasNext, entries of evidenceId/providerKind/observation/observedAt/recordedAt/disposition HOLD. Live offset pages, newest recordedAt/id first. No raw evidence, hash, actor or reference. 404 means scope unavailable; empty page is not proof of no charge. Historical observation, never live provider status or release.

## POS-BE-054 (PROPOSED, default-off)

GET `/api/v1/sale-recovery/reconciliation` with merchantId/storeId/terminalId/clientTransactionId, OWNER or MANAGER + VIEW_REPORTS. Exact four IDs plus caseId, reason, OPEN status and openedAt; no provider or actor data, no resolution, retry or release. No matching case returns 404 (unknown). Existing status contract unchanged.

## POS-BE-053 (PROPOSED, default-off)

GET `/api/v1/sale-recovery/status` merchantId/storeId/terminalId/clientTransactionId, OWNER or MANAGER + VIEW_REPORTS. Local journal presence flags only; no payment, retry or release authority. 404 is unknown.

## POS-BE-052 (PROPOSED, default-off)

GET `/api/v1/financial-actions/history` merchantId/storeId/page/limit, verified OWNER + REFUND. Exact scope plus bounded history metadata, requestId/kind/requestedAt/state only. Other requesters with previews; live pages, not a snapshot. No mutation or payment.

## POS-BE-051 (PROPOSED, default-off)

GET `/api/v1/financial-actions/pending/{requestId}/status` with merchantId/storeId, verified JWT and OWNER + REFUND. Returns exact merchantId/storeId/requestId and state PENDING, EXPIRED, APPROVED or REJECTED. Only other requesters. Local decision evidence, never payment/refund completion. No mutation. See docs/FINANCIAL_DECISION_STATUS_V1.md.

Source: kemallaydn/mobile-sales-new main @ 6e58d67e28e2383cfb5152a43b7ae5d874d92718. See [line-grounded inventory](contracts/legacy/OBSERVED_ENDPOINTS.md) and `com.fac.pos.integration.legacy.LegacyStatusInterpreter` for strict response status interpretation. Treat endpoint names and field checks as OBSERVED, not a complete or authorized server-side specification. Base URLs and embedded secrets intentionally excluded.

| Client file | Method/path observed | Selected request data | Selected response check |
|---|---|---|---|
| Login.js | POST getUser (base URL contains path) | requestHeader(storeNo,posNo,channelType=MOBILE), code, password | responseHeader.status.successful |
| Login.js / Auth.js | POST oauth/token | form grant_type; credentials OMITTED | access_token |
| NetworkProxy.js | POST getItem | requestHeader, barcode | data.item.stock; missing item special response |
| ProductsApi.js | POST getItemsByProductDescription | requestHeader, productDescription, parameters | sample not definitive |
| ConfigService.js | POST getStoresMobile | requestHeader | responseHeader.errorCode=SUCCESSFUL |
| OffersApi.js | POST GetTransactionOffers | posHeader, transactionInfo and rowInfo | updatedTransactionInfo, totalCampaigns, rowInfo |
| OffersApi.js | POST GetPaymentOffers | payment/campaign context | contract OPEN |
| OffersApi.js | POST GetInLineOffers | product/campaign context | contract OPEN |
| OffersApi.js | POST GetCampaignPoints | basket and points context | contract OPEN |
| TransactionService.js | POST beginTransaction | paymentStatus, requestHeader, transaction(header,sale,payment,discount) | TMS schema OPEN |
| Logging.js | TMS transaction submit | requestHeader, transactionHeader and nested details | responseHeader.status.code=TMS_0000 |
| TransactionService.js | POST getDailyClosureReport | requestHeader, report range, parameters | dailyClosureReports, receipts (code sample) |
| PosPayApi.js | POST startPayment | params with posHeader | responseHeader.responseStatus.successful |
| PosPayApi.js | POST getPaymentStatus | params with posHeader | processStatus=SUCCESSFUL / FAILED |
| PosPayApi.js | POST cancelPayment | payment transaction identifiers | contract OPEN |
| PosPayApi.js | POST endPayment | payment payload | contract OPEN |
| PosPayApi.js | POST endOfDay | POS terminal context | contract OPEN |
| EasyboService.js | POST flexibleOperationCall | operationName and operation data | nested data; OPEN |
| EArchiveService.js | POST provider-configured / | invoice number/cancel number params | InvoiceNo/EttnNo/IsSuccessfull seen in fallback |
| ServiceBusApi.js | POST dynamic apikey | requestHeader and provider-specific payload | responseHeader.isSuccessful |

## Compatibility strategy
Implement `integration.legacy` adapters for external contracts. New internal API uses `/api/v1`, OpenAPI 3 and stable result/error schema. Never assume a route exists because it is listed in the proposed normalized API. Keep legacy provider codes intact in adapter tests.

## Investigation gaps
1. Collect sanitized real successful/error responses for product, login, basket, payment, TMS and refund.
2. Confirm units for money (minor units vs decimal), currency, quantity, timezone and tax.
3. Identify provider-controlled fields vs server-owned fields; never trust client-controlled totals.
4. Identify third-party permissions and SDK requirements.
5. Capture timeout/duplicate/pending cases; an HTTP timeout is not proof of failure.

## POS-INT-001 source-checked findings (2026-11-15)
- `getPaymentStatus` in `PosPayApi.js:91-130` uses recursive retry up to 100 times with 3000ms sleep; no server charge retry should ever be inferred from transport-level ambiguity.
- `cancelPayment` in `PosPayApi.js:134-147` converts `items.amount / 100`; currency and amount unit must be verified per endpoint before backend implementation.
- Legacy success envelopes differ: `responseHeader.status.successful`, `responseHeader.errorCode`, `responseHeader.status.code`, `responseHeader.responseStatus.successful`, `processStatus`. Never normalize by simple truthiness.
- `LegacyOutcome.UNKNOWN` is the safe result for missing/unrecognized fields and must never authorize an automatic new charge.
- This is **partial** contract discovery; real successful provider payloads and authority for backend emulation are still OPEN.

## POS-BE-005 PMS getItem connector (server-side, closed by default)
- Implemented internal `PmsCatalogPort` and `PmsCatalogLookupService` for read-only metadata. No HTTP catalog endpoint is exposed.
- Legacy `POST getItem` body uses `requestHeader.storeNo/posNo/cashierCode/securityInfo/providerId` and `barcode`. Numeric `providerId` configured by server; storeNo/posNo are read from tenant-scoped active store/terminal, NEVER client input.
- Legacy `securityInfo` uses literal sentinel strings `"null"` for `userId` and `password`; these are not login secrets. Provider Authorization header must be supplied from secure environment configuration, NOT copied from committed legacy source.
- Only an explicitly configured HTTPS URL is permitted, with redirects disabled, bounded timeout and 256 KiB maximum successful JSON response. One `getItem` attempt per lookup; timeout or malformed status -> `UNKNOWN`.
- Product `FOUND`, synthetic `NOT_FOUND` and `UNKNOWN` still follow the strict `LegacyPmsCatalogMapper`. No currency, unit price, tax or stock authority claimed.
- External deployment requires verified PMS host/credentials/contract and active attested POS terminal. Production provider connectivity has NOT been tested.


## POS-BE-015 read-only barcode identity lookup (2026-11-21)

`GET /api/v1/catalog/items/lookup` accepts merchantId/storeId/terminalId (UUID) and barcode. Requires a verified identity-login bearer, active tenant/store assignment and trusted activated terminal. Returns {status: FOUND|NOT_FOUND|UNKNOWN, item: {barcode, stockCode, description}|null}. UNKNOWN is never NOT_FOUND or a zero-price offer. No price, tax or inventory authority; no sale/checkout action. PMS disabled by default. See `docs/POS_CATALOG_LOOKUP_V1.md`.
