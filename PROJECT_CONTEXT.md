# Project context

## Goal
Build an independently operated, multi-merchant FAC POS platform: a Java backend paired with a React Native CLI POS application, using the existing Mobile Sales application only as an evidence source and migration baseline.

Repositories:
- Legacy, READ ONLY: kemallaydn/mobile-sales-new; inspected main at 6e58d67e28e2383cfb5152a43b7ae5d874d92718.
- Backend: kemallaydn/fac-pos-backend.
- Mobile: kemallaydn/fac-pos-mobile.

## Confirmed from legacy code
React Native 0.67.5 app with Android native POS bridges and SDKs. Network modules include Login, Auth, NetworkProxy, ProductsApi, OffersApi, Logging, PosPayApi, TransactionService, EArchiveService and EasyboService. Different APIs use different response conventions. Transaction flow calls beginTransaction and may use offline vendor libraries. This is source observation, not proof of production behavior.

## Target decisions
Java 25, Spring Boot 4.1.2, PostgreSQL 16, Flyway, Maven, Spring Security; modular monolith. Contract-first migration with a legacy compatibility layer, then normalized versioned REST API. Device-based payment processing stays within authorized native SDKs/PSPs.

## Explicit exclusions until confirmed
No real bank, fiscal, e-invoice, or merchant credentials; no test payments; no assumption that legacy examples define all business rules; no claim that new frontend can run on a POS device before vendor SDK compatibility tests.

## Assumptions to validate
Tenancy/store hierarchy, legal fiscal obligations per supported terminal, provider statuses, inventory ownership, offline business rules, number formatting, amount units, idempotency keys, refund policy and settlement/reconciliation protocols.
