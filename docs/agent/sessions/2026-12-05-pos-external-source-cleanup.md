# FAC POS | Remove earlier external ERP/source B3 code
Date: 2026-12-05 UTC | State: PAUSED_CI | GitHub connector
Backend baseline main: 2925cef9ffad0020d8519e0bdc887686df406580
Mobile main: d39ecaa2237d8aa92550a54e3e55f35bd533886f
Branch: revert/pos-external-source-b3-20261205
User explicitly rejected ERP work from accidentally pasted conversation and requested that no ERP development remain.
PR #235 merged, restoring pre-#230 source. Remaining external source experimental work: backend #224-229.

## Scope
- Remove remaining B3 source proposal/review/outage/external evidence runtime Java, tests and six feature flags.
- Preserve unrelated internal POS catalog, stock count, pricing, sales and payments, existing optional PMS connector unless independently confirmed irrelevant to POS.
- Never delete/rewrite applied Flyway V49/V50/V51: historical schema is required for Flyway checksum and deployed database upgrades; keep as inert historical tables with no application writers. Runtime production DB remains read-only.
- Remove B3 bean/flag assertions from migration test while preserving DB role and immutability safety assertions.
- Record historical ADR correction without rewriting unrelated product decisions.
- Exact-head Java25/PostgreSQL16 tests required before merge; no force push.

## START
- Removed B3 sourcing Java entities/repositories/services/ports/models, integration/unit tests and six source flags. Preserved historical V49–V51 Flyway migrations and their read-only/trigger protections in production migration test.
- Removed retired B3 bean/flag expectations from safety and migration tests. Withdrew external ERP/HYBRID source architecture in ADR/AGENTS/AI_HANDOFF/ARCHITECTURE and documented surviving optional legacy PMS read-only identity connection.
- All work on isolated branch. No local Maven/PostgreSQL run. Exact PR HEAD CI mandatory; do not merge without completed SUCCESS.
- State PAUSED_CI. Next inspect CI, repair failures, squash merge if passing, then audit companion mobile historical source plan separately.

## 2026-12-05 follow-up checkpoint
- Updated IMPLEMENTATION_PLAN: withdrawn B3/B4/B5 ERP and HYBRID source roadmap; internal POS stock, catalog, quote, payment/device staging remain.
- Explicitly preserved Flyway V49/V50/V51 migration history and production table role protections. No destructive migration or data removal. The separately implemented optional, disabled legacy PMS read-only product identity connector is not B3 ERP sourcing.
- CI on prior branch head becomes stale after this documentation commit. Verify current exact-head GitHub Actions SUCCESS, not an older run. No merge before exact-head success.
