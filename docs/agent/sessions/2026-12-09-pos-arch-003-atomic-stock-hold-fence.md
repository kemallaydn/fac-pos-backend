# POS-ARCH-003 | PostgreSQL atomic stock hold candidate fence

STARTED: 2026-12-09 UTC.
Repository: `kemallaydn/fac-pos-backend`.
Branch: `feat/pos-arch-003-atomic-stock-hold-fence-20261209`.
Initial main: `70c05594062cb9fbd0514b856283e95be4ae89c5`; latest main full Java25/PostgreSQL16 CI #48314677877 SUCCESS.
Sibling backend PR #262 (versioned barcode alias) in-progress Java25/PostgreSQL CI; unrelated.
Mobile companion PR #371 in-progress JS + Source Contracts CI; unrelated.
Project corrections: INDEPENDENT POS; NO external ERP/HYBRID.
Issue: https://github.com/kemallaydn/fac-pos-backend/issues/178 (user-confirmed LAST-UNIT concurrent two-cashier race, comment 7553439766).
Blocked official source/price/unit policy: https://github.com/kemallaydn/fac-pos-backend/issues/207.
Abandoned B1.34 pure in-memory hold branch was not merged and is NOT authoritative.

## User-approved invariant and scoped task

Two authorized cashier transactions racing for the last unit MUST NEVER both reserve it. Java `synchronized`, mobile disable buttons, Redis-only locks and aggregate in-memory `StockMovementReplay` do not protect multi-instance POS.
Implement isolated **dormant UNVERIFIED candidate** PostgreSQL atomic reserve admission, not live inventory. New V56 tables remain empty outside explicit test fixtures; no Spring bean, controller, checkout, financial permission, opening stock import or unit certification.
- Balance candidate table in merchant/store/product/unit scope and CHECK 0 <= reserved <= onHand <= 10^12.
- Conditional single-row PostgreSQL UPDATE SET reserved=reserved+qty WHERE onHand-reserved >= qty; exactly one successful row means HELD, zero means denied.
- Unique requestId and unique holdId, immutable eventual outcome after transaction. Same request+same exact scope/hold/quantity must return original outcome, changed payload must fail; duplicate writes cannot increment twice.
- All balance/receipt mutations in one JDBC transaction, rollback on any failure.
- Actual 2+ concurrent separate PostgreSQL connections, same last item => only one HELD, no negative availability; duplicate keys, changed payload, exhausted capacity, blocked invalid scope and SQL CHECK cases.
- Test-only fixture may seed hypothetical inventory; no implementation path for an app to create an approved opening balance.

## Non-goals
No release/fulfill/payment, no durable live authorizing stock, legal unit normalization, TTL, digital signature, PSP/TMS/fiscal, sale finalization, barcode register change or activation flag. Any future server checkout must additionally implement secure per-hold RELEASE/FULFILL and UNKNOWN provider reconciliation; NEVER release on UNKNOWN or auto-charge twice.
No local Java25/PostgreSQL tests (GitHub connector); require exact PR-head full FAC POS Backend Verify before squash. Keep epic #178 open, blocker #207 OPEN.

NEXT: 1) V56 + pure JDBC admission kernel, 2) actual Postgres concurrency regression tests and docs, 3) exact-head CI SUCCESS before merge; otherwise PAUSED_CI.
