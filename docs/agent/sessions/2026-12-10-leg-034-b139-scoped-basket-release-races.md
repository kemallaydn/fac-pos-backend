# LEG-034 B1.39 | Scoped whole-basket release and concurrent regressions

State: STARTED
Date: 2026-12-10 UTC
Agent: ChatGPT connected GitHub, no local checkout
Branch: feat/leg-034-b139-scoped-basket-release-races-20261210
Observed backend main: 4e8331fc211a3e89cbd834146730a7685a2b30f7
Observed mobile main: 99f4bc128756dbb970031649f115b2af1e83f6db
Previous PR #266 exact-head CI #48518954384 SUCCESS; squash merged. Post-merge CI #48522336665 IN_PROGRESS at start.
Source: V58/V59 candidate-only admission/release and V57 per-hold settlement.
Goal: require explicit exact merchant/store on release and replay, and prove duplicate release versus competing single-line fulfillment on real PG16.
Not authorized: live stock, payment/UNKNOWN release, checkout, public API, Spring bean, production DML, merchant/legal approval. No production migration changes needed.
External #207 and mobile #327 remain unresolved; LEG-034 #104 historical CLOSED is not real stock acceptance.
Local Java/Postgres/Android/provider NOT RUN; exact-head full Java25/PostgreSQL16 CI required before merge.
Next: update dormant release helper, integration regressions and docs; open PR with full CI.

## CHECKPOINT / PAUSED_CI
- Scoped Java helper commit 6bb883dced4151f9a754ee2a3ccfe9e38c30871a; PG16 tests commit 86b530afc00105c16460eb6f1bf6c570efed0112. Four added test methods; existing release test calls adapted to explicit scope.
- Prior #266 was merged after exact-head SUCCESS. New main #48522336665 still running full integration tests at checkpoint.
- Local Java/PostgreSQL, Android and certified provider tests NOT RUN. Next open PR, verify full exact-head CI and merge only on SUCCESS. No API/runtime enablement or schema changes.
