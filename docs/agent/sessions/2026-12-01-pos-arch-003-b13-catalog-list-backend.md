# POS-ARCH-003 B1.3 | INTERNAL product master tenant list

## STARTED 2026-12-01T14:57:34.034Z
- Agent GitHub connector; repo `kemallaydn/fac-pos-backend` branch `feat/pos-arch-003-b13-internal-catalog-list` from independently verified backend main `18b38efb154fe95ffce2217f6abe1dab18335076`, mobile main `fba1d51d15de90615f660eed585b0795cc4767d2`, no open backend/mobile PRs at START.
- [Scoped issue #183](https://github.com/kemallaydn/fac-pos-backend/issues/183), parent [backend epic #178](https://github.com/kemallaydn/fac-pos-backend/issues/178). B1.1/B1.2 merged, latest backend B1.2 exact-head Java25/PostgreSQL [CI #46670499722](https://github.com/kemallaydn/fac-pos-backend/actions/runs/46670499722) SUCCESS 535/535.
- Read AGENTS.md, AI_HANDOFF.md, SESSION_STATE.md, mandatory docs/agent/SESSION_PROTOCOL.md, canonical multi-source ADR, PROJECT_STATUS.md; studied B1.1 V36, InternalCatalogProduct/Barcode entities and repositories, B1.2 default-OFF controller and flag ON real JWT/PostgreSQL integration tests, PosAuthorizationService.
- B1.3 scope: new default-OFF OWNER/MANAGER `GET /api/v1/internal-catalog/products?merchantId=...&storeId=...&page=0&limit=20` with bounded tenant-scoped stable sort, complete exact barcodes, no-store. No provider fallback, no price/stock/unit/VAT/financial flow, no mobile changes yet.
- No local checked-out backend; source changes via GitHub connector, Java/Maven NOT RUN locally. Full exact HEAD Java25/PostgreSQL CI mandatory before SHA-locked merge; parent #178 and mobile #327 keep OPEN.
- Next: source service/repository, controller security/OpenAPI, real Postgres integration and negative tests, status docs, review diff, PR, CI.

## CHECKPOINTS
