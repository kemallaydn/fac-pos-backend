# POS-ARCH-003 B3.4 | Fail-closed source candidate outage assessment

Date: 2026-12-05 UTC | state: STARTED | Agent: ChatGPT via GitHub connector

Backend repository: kemallaydn/fac-pos-backend
Branch: feat/pos-arch-003-b34-source-outage-hold-20261205
Baseline main: 133afb46d7193b1537867b94b400a99d199e8d13
Mobile main: d39ecaa2237d8aa92550a54e3e55f35bd533886f
Backend #178 / mobile #327: OPEN.

## Observed baseline
PR #226 squash merged and final PR-head CI #47524651133 SUCCESS (749/749). Merge-side main run #47525090794 still IN_PROGRESS at starting check. Neither repo has open PR. Existing V49/V50 proposal/review claims are unverified and cannot authorize source switch, price, inventory or checkout. Canonical backend ADR prohibits EXTERNAL -> INTERNAL silent fallback and fabricated price/availability. Mobile M1/M5 explicitly distinguish UNKNOWN/HOLD/SOURCE_UNAVAILABLE.

## Safe scope (B3.4a)
Pure server-side domain contract for **unverified** provider-observation failures and a separately default-OFF OWNER-only read-only assessment service for exactly one store-scoped V49 candidate. Explicit statuses UNKNOWN, HOLD or SOURCE_UNAVAILABLE for timeout, auth, TLS, stale/foreign/invalid response, missing configuration, unverified success. No usable price, stock commitment, payment, fallback, automatic command retry or active source policy result, ever. Never trust a client signal as provider verification; no provider network SDK or attestor. Unit tests + real PostgreSQL tenant/store/role regressions; production hard-OFF, default-off safety tests and no new migration.

## Verification gate
Local tests NOT RUN. Require exact PR head Java25 compilation/unit and full PostgreSQL16 Testcontainers SUCCESS before squash. No real provider staging/security, PSP/TMS, fiscal or hardware acceptance. Backend #178 and mobile #327 stay OPEN.

## Implementation checkpoint | PAUSED_CI pending exact-head verification

- Pure `SourceCandidateFailureAssessment` with exhaustive 2×4×10 matrix. Only UNKNOWN/HOLD/SOURCE_UNAVAILABLE; never any authorized quote, stock reservation/commit, payment, automatic command retry or fallback.
- Separate OWNER/MANAGE_CATALOG exact-store V49 read-only `SourceCandidateOutageAssessmentService`, feature flag independently default OFF and production hard OFF. Observation values are untrusted hints, never certified provider evidence.
- Mockito role/forged-repository/invalid-input checks and PostgreSQL16 Testcontainers integration tenant/store isolation and no extra claims/audit from inspection. No Flyway migration; V49/V50 untouched.
- Static default-off financial safety test expanded to all source proposal/readiness/review/outage flags, production integration verifies new service bean absent.
- Docs and status updated. Local Java/Postgres tests NOT RUN. Await exact PR-head CI and merge gate; backend #178/mobile #327 remain OPEN, no release authorization.
