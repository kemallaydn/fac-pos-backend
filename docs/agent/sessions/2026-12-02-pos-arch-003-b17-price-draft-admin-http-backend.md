# POS-ARCH-003 B1.7 | Strict DRAFT pricebook admin HTTP

## STARTED 2026-12-02T11:54:32.558Z
- Connected GitHub editor, backend `kemallaydn/fac-pos-backend` branch `feat/pos-arch-003-b17-price-draft-admin-http`, verified backend main `c5d27ab9258f222bfca0289a6ea70727435d5bc6`, mobile main `42805d1ee64b8194f50b9c89991fe89a18aa1fdd`, zero open PR at START. Scoped backend [issue #191](https://github.com/kemallaydn/fac-pos-backend/issues/191) under backend epic #178; mobile #327 remains OPEN.
- B1.6 [PR #190](https://github.com/kemallaydn/fac-pos-backend/pull/190) full Java25/PostgreSQL [CI #46875229610](https://github.com/kemallaydn/fac-pos-backend/actions/runs/46875229610) SUCCESS 576/576, SHA-locked merged main `c5d27ab9258f222bfca0289a6ea70727435d5bc6`, scoped #189 closed. Read AGENTS, handoff, SESSION_STATE, session protocol, latest B1.6 session, pricing V37 entity/service/repo and real integration, Spring Security config, controller patterns, versioned OpenAPI and contract tests.
- B1.7 scope: **default-OFF** administrative create/read/revise DRAFT only using B1.6 source service, verified JWT owner/manager `MANAGE_CATALOG`, scoped product/store/tenant. HTTP exact allowed JSON, no-store, safe canonical positive decimal **string** amount so JavaScript cannot lose integer precision, explicit version CAS and 409 stale, duplicate 409, 404 missing, no automatic retry. OpenAPI, signed JWT + PostgreSQL tests and default-OFF route/mapping test.
- No public price lookup/quote issuer, VAT/rounding/approved currency/units, stock/EXTERNAL/HYBRID, PSP/fiscal, mobile client or production activation. No local Maven/Java execution; exact PR HEAD full Java25/PostgreSQL CI required before SHA-locked merge. Epic #178/#327 remain OPEN.

## CHECKPOINTS
