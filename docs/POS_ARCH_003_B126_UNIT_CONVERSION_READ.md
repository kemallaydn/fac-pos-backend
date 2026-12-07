# POS-ARCH-003 B1.26 | Manager-only unverified rational candidate reads

## Scope
This code only publishes previously stored V45/V46 merchant-owned `PROPOSED_UNVERIFIED` unit conversion candidate metadata. Read-only GET endpoints under `/api/v1/internal-unit-conversion-proposals`, default OFF via the existing `fac.pos.catalog.internal-unit-conversion-proposal-enabled` flag. Production continues OFF. No new migration, proposal creation endpoint, approvals, conversions, stock calculations, basket, price, VAT, reservations, quote, sale or payment.

## Routes
- `GET /api/v1/internal-unit-conversion-proposals?merchantId=<uuid>&storeId=<uuid>&page=0&limit=20`: paged up to 50, merchant-wide history, no-store. Response exact `merchantId,storeId,page,limit,hasNext,candidates`.
- `GET /api/v1/internal-unit-conversion-proposals/{id}?merchantId=<uuid>&storeId=<uuid>`: one historical record, no-store. Missing/foreign ID generic 404.
- Candidate read fields exact `id,merchantId,originStoreId,lowerUnitId,upperUnitId,numerator,denominator,status`. `numerator` and `denominator` are **decimal strings**, positive reduced rational parts 1..1e12. `status=PROPOSED_UNVERIFIED` ONLY. Lower/upper UUIDs follow PostgreSQL canonical byte ordering and are not a consumer-facing directed conversion or certified measurement. No extra money/approval fields.

## Authorization and errors
Verified JWT bearer -> current identity -> live OWNER/MANAGER with store `MANAGE_CATALOG` BEFORE any DB access. CASHIER/AUDITOR/foreign tenant denied; only tenant filtered rows returned; origin stores can differ within same merchant. Bad page 400; unauthenticated 401; unauthorized 403; missing/foreign/flag disabled 404. Only GET admitted in SecurityConfiguration; no CSRF exemption/POST mapping. No automatic external provider fallback.

## Testing/remaining gates
New controller JUnit covers no-store, exact strings, pagination, missing IDs, scope/role, malformed stored ratio, no implicit approval. OpenAPI route+DTO reflection and strict schema/flag checks. Existing `InternalUnitDefinitionProposalIntegrationTest` covers PostgreSQL V44–V46 tenant FKs, proposal privileges, canonical gcd/rational and concurrency graph invariants for underlying service. Full exact PR-head Java25+PostgreSQL16 Testcontainers Verify required. Local/Mac actual build, authenticated staging, real terminal or merchant-approved measurement NOT RUN. Further signed approval/version/policy authorities and device scale calibration are prerequisites for effective conversion.
