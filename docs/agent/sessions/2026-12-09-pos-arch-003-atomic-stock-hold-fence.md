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

## CHECKPOINT | 2026-12-09T14:05:02.816Z | PAUSED_CI

- V56 source-only empty `SIMULATION_ONLY_UNVERIFIED` balance/receipt tables with per-merchant/store/product/unit identity and DB CHECK reserved<=onHand, durable unique request and hold UUID. No application-specific Flyway seeding or runtime writer.
- `InternalStockHoldCandidateAdmission` uses DataSource transaction + unique PENDING receipt + conditional PostgreSQL UPDATE under row lock + finalized receipt; exact-key replay stable, changed fingerprint/cross-scope/hold reuse rejected, denied outcome persisted. NOT a Spring bean or a real stock ledger.
- `InternalStockHoldCandidateAdmissionIntegrationTest` with real PG16/Testcontainers independent transactions, 1 atom/2 simultaneous cashiers, 5 atoms/20 concurrent, 2 simultaneous same key, denied/restart/changed payload, forged scope and DB CHECK. Synthetic fixture stock never implies approved opening stock.
- Documentation `POS_ARCH_003_B135_ATOMIC_HOLD_POSTGRES.md`, project status and implementation plan committed. No local Java/PostgreSQL/Android/provider tests executed; exact PR-head full Backend Verify required.
- Most urgent missing production tasks: actual validated opening stock/units, merchant/store/terminal authority, durable release/fulfill/cancel and payment UNKNOWN non-release, multi-item sorted lock order, signed price quote, fiscal/PSP staging; KEEP issues #178/#327/#207 OPEN.
- Next 1) open PR. Next 2) inspect current HEAD complete Java25/PostgreSQL16 CI, fix verified test failures. Next 3) SHA-locked squash only on SUCCESS, no production activation.
