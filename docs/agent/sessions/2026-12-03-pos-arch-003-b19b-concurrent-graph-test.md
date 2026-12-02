# POS-ARCH-003 B1.9b | Concurrent PostgreSQL forest-writer evidence

State: STARTED | 2026-12-03 UTC
Repo: kemallaydn/fac-pos-backend
Branch: test/pos-arch-003-b19b-concurrent-graph-inserts
Base: d7cc0373ac166536490e35ca81c57978525c88ee; main CI 46968181983 SUCCESS.
Issue: #214 (partial, official metrology/issuer/legal #207 remains blocked).
Objective: independently exercise two concurrent, individually valid but collectively cyclic candidate writes under PostgreSQL 16 with separate transactions; ensure exactly one rejects and forest remains safe. Test-only slice. No production policy, feature switch, HTTP, Kasa, stock, price or fiscal changes.
Before source: no open backend PR. Tests: NOT RUN locally, CI exact PR HEAD required.
Next: commit integration tests, create PR, verify full Java25/PostgreSQL16 CI, merge only on green.
