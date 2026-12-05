# POS-ARCH-003 B3.3 | Source policy review claim CAS (non-activating)
Date: 2026-12-05 UTC | State: STARTED | Agent: ChatGPT via GitHub connector
Backend repo: kemallaydn/fac-pos-backend
Branch: feat/pos-arch-003-b33-review-claim-cas-20261205
Backend base main: e1017ff6dc9abab59097d1be71a31810ed52af5b
Mobile main: d39ecaa2237d8aa92550a54e3e55f35bd533886f
Tracking: backend #178, mobile #327 (KEEP OPEN)

## Baseline
PR #225 merged to backend main; merge-side CI #47523956135 in_progress at start; exact-head PR CI #47523698015 SUCCESS (739 tests). No open PR in either repo. Existing B3.1 proposals and B3.2 diagnostics never approve, certify or activate a source.

## Scope
V50 immutable **UNVERIFIED_REVIEW_CLAIM** records with exact merchant/store/capability/V49 candidate/version FK and a separate store-capability **review-only revision counter**. An authenticated, different OWNER from the original proposer may record a syntactically restricted external review-case *tracking reference*, but NOT a verified approval. Atomic PostgreSQL compare-and-swap on the review counter rejects duplicate/stale expected revision. Audit in same transaction. Separate default-OFF internal service, production hard-OFF and runtime DML denial. No HTTP, no active policy, no provider readiness attestation, no sale/stock/quote/payment/fiscal authority or source switch.

## Required evidence
- Add V50 constraints, JPA claim + scoped repository, JDBC CAS repository and service.
- Unit and real PostgreSQL16 tests for dual control, revision race/replay/staleness, tenant store, candidate mismatch, reference validation and audit.
- Update production max Flyway version to V50 and check default-OFF service and no runtime INSERT/UPDATE on new tables.
- CI: local NOT RUN; exact-head Java25 and PostgreSQL16 Testcontainers SUCCESS before merge. Provider/device staging NOT RUN. If blocked, leave PR OPEN and documented.
