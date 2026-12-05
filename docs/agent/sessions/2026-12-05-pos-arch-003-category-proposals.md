# POS-ARCH-003 B1.11 | Merchant product category proposals

Date: 2026-12-05 | State: STARTED
Repo: kemallaydn/fac-pos-backend
Branch: feat/pos-arch-003-internal-product-categories-20261205
Start backend main: 1f6ee305df0fd156401a32bec5f0224ef6cbd5c4
Partner mobile main: d39ecaa2237d8aa92550a54e3e55f35bd533886f
Issue: https://github.com/kemallaydn/fac-pos-backend/issues/178 (PARTIAL; keep OPEN)

## Source finding and scope
B1 requires merchant-owned product/barcode/category identity. Products/barcodes (V36) and source-only stock observations (V47) exist; category master and mappings do not. Add merchant-global, append-only *PROPOSED_UNVERIFIED* category identities and product-category mapping proposals, with tenant-safe PostgreSQL composite FKs, immutable entities, exact record authorization, bounded listing and same-transaction audit. New service default OFF; no controller. No approved taxonomy, price/stock/unit/quote/payment/fiscal or fallback authority.

## START acceptance
- GitHub main/PR state inspected: no open backend or mobile PR at start; backend main CI #47521679479 still in progress at start, prior #222 exact-head CI success. No local repo assumed.
- Planned V48 migration + entities/repos, category service, Mockito and PostgreSQL Testcontainers integration tests, production V48 boundary checks, source status notes.
- Local tests NOT RUN. Require Java25 and full PostgreSQL CI success at exact PR head before merge. Keep backend #178 and mobile #327 OPEN; no release without source/device/provider signoff.

## CHECKPOINT | Implementation pushed, PAUSED_CI

- Added V48 category + assignment proposal tables; PostgreSQL enforces same-merchant FKs, canonical codes, distinct mapping and immutable unverified statuses.
- Added immutable entities, merchant-scoped repositories, default-OFF service for manager-proposed categories and active-product mappings, plus read-only bounded lists and audit in one transaction. No HTTP or financial/provider capability.
- Added Mockito and PostgreSQL 16 Testcontainers tests, production-specific OFF/DB INSERT rejection and Flyway V48 expectation.
- Updated project status and POS-ARCH-003 canonical architecture record.
- Local tests NOT RUN. Require exact-head PR Java25/PostgreSQL CI before merge. Keep backend epic #178 and mobile epic #327 OPEN.
