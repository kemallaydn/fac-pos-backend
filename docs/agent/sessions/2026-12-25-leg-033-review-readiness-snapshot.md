# 2026-12-25 | LEG-033 #103 | Unapproved review diagnostic snapshot

- Current B1.8b readiness is always BLOCKED and never price authority. Verify exact authorized MANAGE_CATALOG actor, proposal/draft/product scope, expected state and well-formed persisted window before diagnostic. Use one repeatable-read snapshot so concurrent draft revision cannot mix witnesses during assessment. Existing stale and all 5 mandatory unverified blockers unchanged.
- Actual HTTP/JWT/PostgreSQL synthetic table-lock fixture: proposal has been read when draft read waits; concurrent draft revision commits; first read returns initial BLOCKED matching snapshot, next BLOCKED stale. No price, amount or tax output beyond existing diagnostic; no real financial/provider or external signoff.
- No route, schema, flags, sale/approval, mobile contract or production change. #103 externally gated.
- Baseline reproduction: predecessor source without repeatable-read, same new synthetic PostgreSQL lock test, 1 expected red (snapshotMatchesCurrentDraft expected true but false). Candidate 5/5 actual readiness HTTP/JWT PG +10/10 source tests green. Both DBs stopped; no provider/price approval.
