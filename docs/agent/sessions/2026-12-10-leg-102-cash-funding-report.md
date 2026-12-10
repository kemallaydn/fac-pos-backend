# LEG-102 #133 | cash funding cohort evidence

STARTED 2026-12-10 UTC. Agent ChatGPT connected GitHub editor; no local checkout. Backend main b19e13d4a1fba5ea4a393959bdb519fae2f6c04c after #271 CI #48552741244 SUCCESS; main #48555601264 IN_PROGRESS. Mobile main a36da50e19efaedbacf4b676f2bb96c99de3dec1 both CI SUCCESS. No other open PRs.

Frozen Logging.js:2370–2410 maps payment type and payment amount; Payment/utils.js:444–472 and 1184–1204 records excess change; Reports/index.js calls remote X/Z closure. Internal V61 cash detail can augment existing quote-bound reservation-day report without claiming fiscal closure or physical drawer balance. Track recorded and missing detail, separate pending/completed/reconciliation buckets, preserve existing public V1/V2 responses. No new financial API or migration. Local tests NOT RUN; exact-head CI required. #133 remains open.

PAUSED_CI: DaySalesSnapshotReader adds immutable recorded-only cash funding totals, missing applied/count, status/currency buckets and integrity checks; two PG16 regressions for mixed historical/recorded details, lifecycle classification, foreign scope, and UNKNOWN. Existing public reports unchanged. No local tests, real payment, cash drawer assertion or fiscal close. Next: verify exact-head CI, merge only after success, design authorized versioned report response and mobile rendering as separate work. #133 open.
