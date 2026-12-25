# 2026-12-25 | LEG-002 #93 and LEG-140 #144 | Atomic throttle rollover

- Existing V15 database-atomic account/source HMAC counters, 8/30 per 60s, default login OFF. Current SQL calls volatile clock_timestamp separately for reset count and window start; a tick across the threshold can create a reset window with an old count. Make the same locked-row DB time sample drive both decisions and update timestamp, preserving all limits and counting denied attempts.
- Real PostgreSQL integration: initial and exact rollover count/time invariant; two independent limiter instances concurrently contend on same synthetic email and source. Exactly 8 of 16 admitted, 8 denied, both counters 16; no credential/provider/session or live actions.
- No new schema, login route, identity authority, flags, rate thresholds, provider, external acceptance. Tests in isolated disposable DB; no CI.
