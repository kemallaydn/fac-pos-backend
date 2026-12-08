# POS-ARCH-003 B1.33 | Two-connection PostgreSQL candidate revision race

State: PAUSED_CI
Date: 2026-12-08 UTC
Repo: kemallaydn/fac-pos-backend
Branch: test/pos-arch-003-b133-candidate-concurrency-20261208
Base: #257 head a59b8bd30c6fbd2d572d4d785bdf8527098d33c0 (stacked); #257 currently QUEUED. Refs backend #178, mobile #327, policy #207.

## Source delivered
Added a PostgreSQL16 Testcontainers integration race using two *independent JDBC connections*, both competing for candidate_version=1 for the same merchant/store/product/proposed unit. Two executor workers coordinate their start by a latch; exactly one event is accepted, the other must fail with PostgreSQL unique/constraint error (23505/23514). The resulting evidence count is exactly one; unverified physical counts stay separate. Timeout and execution errors fail the test, not silently ignored.

## Exclusions
Does not test real sellable balance, actual stock reservation, transaction rollback from a crash, merchant-approved units, price, quote or payment. Does not change runtime API, schema, grants, Spring services or production flags.

## Verification
Local Maven, Android, staging, physical devices NOT RUN. Open stacked PR against #257 branch to run exact-head Java25/PostgreSQL16 full CI. After #257 PASS and merge, rebase on latest main and rerun full CI; only merge on exact-head SUCCESS. No source-only delivery authorizes real stock.
