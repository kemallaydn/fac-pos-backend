# LEG-034 B1.38 | Atomic explicit candidate basket release
State: STARTED
Started UTC: 2026-12-10T09:40:00Z
Agent: ChatGPT connected GitHub (no local checkout)
Repo: kemallaydn/fac-pos-backend
Branch: feat/leg-034-b138-atomic-explicit-basket-release-20261210
Observed backend main: b085c3caa411ddf2ce4dfb64e694ebe6be853c2c
Observed mobile main: 99f4bc128756dbb970031649f115b2af1e83f6db
Open PRs at start: zero both repos.
Backend #265 post-merge CI #48368223262 SUCCESS.
Source: V56/V57/V58 candidate-only stock holds. Legacy mobile-sales-new pinned NetworkProxy.js stockBarcode.quantity is not authoritative inventory.
Relevant tracking: backend LEG-034 #104 GitHub CLOSED (source-only changes did not establish live acceptance), external trust #207 OPEN, mobile #327 OPEN.
Goal: atomic explicit all-line RELEASE of a held simulated basket, durable exact-key replay, stale/partial failure rollback; PostgreSQL16 source-only tests.
Hard fence: no real stock, no automatic release on payment UNKNOWN, no exposed HTTP/Spring bean, no production DML grants, no real price/tax/unit authority.
Local JVM/Postgres/Android/provider: NOT RUN. Exact-HEAD full Java25/PostgreSQL16 CI mandatory before merge.
Working tree: no local checkout; GitHub new branch from verified main.
Next: implement additive V59 migration/helper/tests and production boundary assertion; open PR and verify CI.

## CHECKPOINT | SOURCE READY / PAUSED_CI
- V59 new immutable candidate release header and line evidence; trigger exact matching V57 APPLIED RELEASE for every V58 basket line.
- New unregistered `InternalStockHoldCandidateBasketRelease` releases entire untouched basket on one JDBC connection/transaction. Durable successful replay and fail-closed stale/partial/racing hold rollback. No production APIs.
- Tests added to `InternalStockHoldCandidateBasketAdmissionIntegrationTest`; production migration boundary expects version 59, denied runtime DML and no release bean.
- Scope/documentation updated: `docs/POS_ARCH_003_B138_ATOMIC_BASKET_RELEASE_POSTGRES.md`, PROJECT_STATUS, IMPLEMENTATION_PLAN.
- Local Java25/PostgreSQL16/Android/provider: NOT RUN. Exact PR-head CI REQUIRED; no merge until SUCCESS.
- Remaining: verify actual GitHub CI and repair if needed; real stock/payment/merchant approvals blocked by #207 and mobile #327.
