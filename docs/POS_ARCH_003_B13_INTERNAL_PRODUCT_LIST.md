# POS-ARCH-003 B1.3 | Default-OFF merchant product identity list

Scoped [#183](https://github.com/kemallaydn/fac-pos-backend/issues/183) under [backend epic #178](https://github.com/kemallaydn/fac-pos-backend/issues/178), follows scoped B1.1 #179 and B1.2 #181 merged after full Java25/PostgreSQL success. The multi-source architecture is documented by [canonical ADR](POS_ARCH_003_MULTI_SOURCE_CATALOG_PRICING_INVENTORY.md). Mobile epic #327 remains OPEN.

## Exact backend contract and security

- Optional feature gate **`FAC_POS_INTERNAL_CATALOG_MASTER_ENABLED=false`** (property `fac.pos.catalog.internal-master-enabled`). When false, both service and controller are absent. No deployment activation in this PR.
- Authenticated **`GET /api/v1/internal-catalog/products?merchantId=UUID&storeId=UUID&page=0&limit=20`**. `page`: integer 0–1000 (default 0); `limit`: integer 1–50 (default 20). Invalid params return 400; absent JWT 401; foreign merchant/store or CASHIER/AUDITOR denial 403; flag OFF returns 404 for authenticated GET.
- Backend `CurrentPosIdentity.requireIdentityId(Authentication)` uses the signed login principal only, never `X-Identity-Id`, visible names or user-supplied role. `PosAuthorizationService.requireStorePermission(..., MANAGE_CATALOG)` is **called before** catalog lookup and re-checks active merchant/store/membership/role. Only OWNER/MANAGER can see the administrative list.
- Response **200** with `Cache-Control: no-store`: exact typed `{merchantId,storeId,page,limit,hasNext,products:[{id,sku,description,barcodes:[string]}]}`. Only *active* products in requested merchant; barcode aliases fetched as exact strings and sorted ASC, with leading zero preservation. No empty barcode list is returned as trustworthy if database identity is inconsistent.
- A database-bounded Spring Data `Slice` with stable `createdAt DESC,id DESC` ordering and at most 50 products per response, plus **one separate batched merchant-scoped barcode query** (not N+1). Offset pagination is deterministic for fixed data, not a cross-request snapshot under concurrent writes. Clients should refresh after additions/changes and not rely on page cursors for financial authorization.

## Tests and exclusions

- Unit: invalid page/limit before DB/auth, denied actor never queries a product, batched alias extraction and inconsistent barcode rejection.
- Enabled real signed JWT, `MockMvc` and PostgreSQL16 Testcontainers: OWNER list+alias/leading zeros, multiple pages/deterministic SQL order, two merchant isolation, CASHIER/AUDITOR denial, MANAGER scoped empty view, anonymous/forged-header rejection, invalid params, inactive product hiding. Default-OFF Spring context no route. OpenAPI v1 `GET`+`POST` annotation reflection and feature flag checks.
- **No** product update/disable UI, pricebooks, units, stock, VAT, signed quote, provider adapter/source switch, external PMS or HYBRID logic, payment/PSP/fiscal, hardware/device or production rollout. Internal listing cannot grant sales.
- **Verification at authoring:** local Maven/JUnit NOT RUN, exact PR HEAD Java25+Postgres/Testcontainers workflow and clean squash merge required. Scope issue #183 closes only when full CI success and merge. Parent #178 and mobile #327 continue OPEN.

## 2026-12-10 | Single-request snapshot consistency (LEG-018)

The manager list (including optional literal search) and attested-terminal identity search run under read-only PostgreSQL REPEATABLE_READ. Initial authorization, selected product slice and bounded batched aliases are read in the same transaction snapshot on the HTTP entry points. A concurrent catalog update cannot combine an older product description with aliases committed only after that slice. This is request-start snapshot semantics, not a new guarantee of immediate revocation mid-request, cross-request cursor consistency, current price, availability or sale authorization. Existing tenant/permission and per-product/aggregate alias limit guards remain. The PG16 HTTP regression deliberately blocks the alias query using a separate synthetic writer's table lock, then commits a name+alias change atomically, and checks old coherent vs fresh coherent results. The test-only lock and fixture SQL are not part of the application. Local tests NOT RUN; exact-head CI pending.
