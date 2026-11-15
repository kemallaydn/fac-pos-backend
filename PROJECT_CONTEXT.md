# Project context

## Goal
Independently operated FAC POS platform with a Java backend and React Native CLI app. Existing Mobile Sales code is evidence and a migration baseline, not an upstream to rewrite.

Repositories:
- Legacy READ ONLY: kemallaydn/mobile-sales-new, inspected main @ 6e58d67e28e2383cfb5152a43b7ae5d874d92718.
- Backend: kemallaydn/fac-pos-backend.
- Mobile: kemallaydn/fac-pos-mobile.
- Shared library, UNMODIFIED: kemallaydn/identity-login.

## Approved decisions (2026-11-15)
- **Do not change `com.fac.pos` package or Maven groupId.** The proposed `com.aes.facpos` package was rejected.
- Keep Java 25, Spring Boot 4.1.2, PostgreSQL 16, Maven, Spring Security, one deployable modular monolith.
- Prefer FAC ERP / Porsuk feature-first modules: controller, dto request/response, entity, repository, service, mapper as useful. For payment/integration boundaries, add ports/adapters when needed.
- `identity-login-spring-boot-starter` is a shared published dependency, **never a repository to be modified as part of POS**. Check compatibility first, add to POS dependencies and use POS-local identity/terminal adapter.
- Bootstrap uses Flyway; do not quietly switch migration strategies. `application.yml` is currently present; configuration format can be decided separately.
- Contract-first migration to normalized `/api/v1` while preserving existing legacy provider contracts via adapters. Native bank/payment SDKs stay within authorized device/PSP pathways.

## Observed in legacy code
React Native 0.67.5 with Android vendor POS SDK bridges. Network code includes Login, Auth, NetworkProxy, ProductsApi, OffersApi, Logging, PosPayApi, TransactionService, EArchiveService and EasyboService. Service response shapes differ and some paths use offline vendor libraries. Source observations do not establish complete backend or legal requirements.

## Not implemented
No integrated identity-login dependency, backend authentication, domain feature modules, payment provider, certified terminal or fiscal/e-document flow. Build/CI have not been verified. No secrets or live external credentials copied.

## Open decisions
Identity starter exact integration and version compatibility, tenancy rules, amount/currency units, provider settlement and reconciliation, offline stock truth, fiscal compliance, device vendor support and configuration file format.
