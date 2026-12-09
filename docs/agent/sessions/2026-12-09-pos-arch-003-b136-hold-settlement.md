# POS-ARCH-003 B1.36 | Candidate PostgreSQL hold settlement fence

State: STARTED
UTC start: 2026-12-09T14:43:45.816Z
Agent: ChatGPT / connected GitHub tools; no local clone.
Repo: kemallaydn/fac-pos-backend
Branch: feat/pos-arch-003-b136-candidate-hold-settlement-20261209
Live base main: 00b261e56d70e02b02ea54f4801ea88211d45a8b
Latest stock PR #263 merged source-only with full PR-head CI #48321847228 SUCCESS. Its **main push CI #48324407709 FAILED** due two identical request+hold requests racing against PostgreSQL's hold_id unique index. A fix and 24-pair stress test are in backend open PR #262 at head 3cbf3830baaa2d31622fee4a6b373d22a29cd585; full exact-head backend run #48326671547 IN PROGRESS as of start. Mobile PR #371 exact-head JS+Source Contracts SUCCESS but still OPEN awaiting backend #262. Do not claim fix merged.
Primary issue #178 https://github.com/kemallaydn/fac-pos-backend/issues/178. External legal price/stock/unit/issuer blocker #207 OPEN; mobile #327 OPEN.

## Source and narrow objective
- V56 has only candidate `SIMULATION_ONLY_UNVERIFIED` scoped balance rows and uniquely indexed immutable admission receipts. A provisional hold can be created under PostgreSQL row locking, but **no durable per-hold partial RELEASE/FULFILL state** exists.
- Implement a **dormant** PostgreSQL-only candidate settlement fence, not a production sale. V57 schema adds per-hold immutable original + remaining/released/fulfilled accounting, append-only settlement event receipts with unique request IDs. An SQL trigger creates exactly one hold row in the same transaction as an admission HELD finalization, without modifying the V56 Java admission class (to remain independently reviewable from #262's race fix).
- A pure, unregistered JDBC helper should enforce exact merchant/store/product/unit, hold ID, positive atoms, expected version CAS, repeated request fingerprint and atomic stock balance + hold counters + event commit. Distinct concurrent release/fulfill attempts for the same last atom cannot both debit. Invalid/foreign/expired/UNKNOWN provider requests NEVER change inventory. This model has no payment-provider state and therefore cannot be used to authorize live release.
- Real PostgreSQL16 independent-connection JUnit tests: successful partial release and fulfillment, same event replay across processes, overconsume, cross-hold forgery, version race, wrong scope, malformed and transaction rollback, invariants.

## Limits and gates
No approved opening stock, database privilege grant to the production app, registered Spring bean/controller, API, quote/payment provider, actor permission, fiscal integration, automatic timeout release, stock source trust, auto-charge, production flag or actual sale.
Full exact PR HEAD FAC POS Backend Verify Java25/PostgreSQL16/Testcontainers SUCCESS before SHA-locked squash; local Java/DB/Android tests NOT RUN. Risk: base main CI has known same-request unique index bug; PR #262 must merge its fix and this branch must reconcile/revalidate before merge. Avoid stacking PRs with missing proof.
NEXT: 1) V57 + JDBC class + concurrent JUnit. 2) docs and PR. 3) reconcile with #262 when green, full new-head tests, merge only successful.
