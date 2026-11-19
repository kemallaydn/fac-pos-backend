# POS-BE-013: PostgreSQL-backed password login attempt admission

## What this implementation guarantees
- Only admitted endpoint: `POST /api/v1/auth/password-login`, which remains gated OFF by default and hard-OFF by `application-production.yml`. No registration, recovery, payment, PSP, terminal or store privilege route is added.
- Before the released `identity-login` password library receives any attempt, the POS service atomically increments two independent PostgreSQL16 buckets per **60-second fixed window**: 8 normalized e-mail attempts and 30 servlet remote-source attempts. Successful passwords count too.
- Both counters use a single PostgreSQL `INSERT ... ON CONFLICT ... DO UPDATE ... RETURNING attempts` operation per scope, so concurrent workers in multiple JVMs using the *same database and HMAC key* share the admission gate.
- More than 8 or 30 attempts respectively returns generic **HTTP 429**. A missing/invalid HMAC key, unavailable database, unknown source or internal crypto failure returns **HTTP 503**, never bypassing the gate. Existing expired/invalid session handling and library lockout remain unchanged.
- Database table `pos_auth_login_attempt_windows` stores ONLY `scope`, 64-hex HMAC-SHA256 `subject_hmac`, counts, and timestamps. No raw e-mail, raw IP, access token, password or merchant/terminal information.
- Fixed-window counters can allow a burst across a window boundary. This control is an extra protection, **NOT** a complete internet-facing credential attack defense.

## Staging activation checklist
1. Apply **Flyway V15** using the migration account. This migration creates only the pseudonymous throttle table and its cleanup index. Runtime user needs scoped SELECT/INSERT/UPDATE/DELETE on the table; production migrator and app user must stay separate.
2. Generate one shared secret out of band: `openssl rand -base64 32`. Supply the result securely to all staging backend instances as `FAC_POS_AUTH_RATE_LIMIT_HMAC_KEY`. Do not commit it or put it in mobile apps, logs, Docker images, PR bodies or CI test outputs. Rotation changes all fingerprints and resets effective counters; coordinate rotation.
3. Only after trusted operator POS provisioning, TLS and ingress security checks, set `FAC_POS_PASSWORD_LOGIN_ENABLED=true` in a nonproduction environment. Ensure `identity.login.web.enabled=false` remains false.
4. Make sure a trusted reverse proxy forwards client connections safely and the *servlet socket IP* policy is understood. FAC POS intentionally **ignores user-supplied X-Forwarded-For**. If all requests share one ingress IP, the 30/min SOURCE bucket is shared between users and may cause false positives. Configure **separate trusted ingress/WAF rate limits** and independent security review before any real staging traffic.
5. Verify response patterns: 200 for pre-provisioned active POS user, 401 for generic bad credentials/nonprovisioned identity, 429 for exhausted account/source window, 503 for missing key/DB outage/disabled login. Never log raw password, token or user IP/e-mail to diagnose the limiter.

## Retention and operations
- Optional staging-only scheduler, enabled with the password-login feature, prunes rows unused for 48 hours once per hour. Rows with current attempts remain untouched. Cleanup is safe across nodes.
- Monitor HTTP 429/503 **counts without labels containing email, IP, user, token or HMAC digest**. Alert on persistent 503, high 429 or growth of row counts. The DB alone cannot prevent globally distributed attacks; perimeter throttling and independent security review are required.
- Safe failure: database outage or HMAC key absence means NO new password sessions. Existing JWT-authenticated GET /auth/me/context and POST /auth/logout continue under their existing policies.
- Credentials must remain memory-only on mobile; a successful merchant/store context response does not permit activation or payment.

## Tests and release state
- Unit tests: no-key or weak-key denial, DB failure, hashed non-PII subjects, independent account/source thresholds, limiter-before-upstream admission.
- PostgreSQL16 Testcontainers: two independent limiter instances share a bucket, exact ninth / thirty-first attempt rejection, 60s window reset, HTTP 429 and HMAC-only database values.
- Full Java25 CI required for exact PR SHA and post-merge main SHA. **PENDING at document author time.**
- Production login explicitly OFF. No Android/iOS or physical POS hardware test and no security review signoff.

Source of truth: `src/main/java/com/fac/pos/identity/service/PosLoginAttemptLimiter.java` and `V15__pos_login_attempt_throttle.sql`.
