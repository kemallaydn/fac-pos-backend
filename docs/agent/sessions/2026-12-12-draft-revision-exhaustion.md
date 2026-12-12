# POS-BE-018 | Draft revision exhaustion and exact write readback

## STARTED | 2026-12-12 UTC

Connected GitHub editor; no local checkout. Backend main `825432d10a1b5e15da768f73b91ab8cc76761873`, #295/#296 exact-head Verify 966/966 each, post-merge Verify 48994014805 in progress. No open backend PRs. Mobile main `8449e9a719228e70c7e1d1bb9b0b29a0d6f17e1a` JS 2024/2024/source SUCCESS; #420 new merged-head CI in progress/queued, #421 queued. V16 stores draft revision as PostgreSQL integer with version>=1; repository update adds one without an exhaustion predicate. At Integer.MAX_VALUE, a legitimate expected version currently produces a database integer overflow instead of the existing conflict. Make the SQL CAS bounded, preserve final-revision GET/history/versioned DELETE, and verify the returned version and ordered items equal the successful update inside the existing transaction. No new endpoint/schema/flag or financial/provider semantics. Unit and PostgreSQL fixture regressions; full local Java/PG/device/staging NOT RUN. Exact-head Verify required before squash.

## PAUSED_CI

Repository efe28ae6, service 8f192866, two unit regressions 5faad00f and actual PG fixture ed4d293a committed. Update CAS cannot overflow, readback checks exact version and item list; final revision can still be read, listed and deleted. No full local Java/PG run. Next: PR, require exact-head Verify SUCCESS before squash and check post-merge main CI. Device/staging/financial acceptance unchanged.
