# POS-BE-012 | Staging-only password session admission

Date: 2026-11-18. Shared identity-login v1.0.0 is consumed unchanged.

POST /api/v1/auth/password-login accepts email/password for **pre-provisioned** verified EMAIL identities only.
Only a pre-provisioned active POS user receives a short-lived access token and POS user DTO.
Upstream refresh token, session ID and identity ID are NOT included in the response; Cache-Control: no-store.
Invalid upstream credentials and identities without active POS provisioning return generic 401. If the upstream creates a session but POS user lookup denies it, logout immediately revokes that session and refresh family.
POST /api/v1/auth/logout uses only the verified server-side bearer session ID to revoke session + refresh family; no client-provided IDs are accepted.

## Safety and deployment

- Password login flag is OFF by default; application-production.yml pins it FALSE regardless of environment variables.
- The broad identity-login.web.enabled stays FALSE. No public registration, OTP, social, password reset or refresh endpoint is introduced.
- Production deployment is NOT approved. Staging enablement needs trusted operator provisioning, TLS, ingress rate limiting and independent security review.
- Mobile must hold any access token in volatile memory only. Expired JWT means re-login, not a silent refresh.
- This does NOT grant terminal/device trust, financial permissions or payment/receipt capabilities.
- Server uses the trusted servlet remote address, not an unverified X-Forwarded-For header.

## Validation

- Java25 + PostgreSQL16 integration tests cover seeded verified email/password + active POS user, JWT-authenticated read-only scope, logout revocation, unknown POS user rejection, and disabled broad upstream routes.
- Source contract and safety defaults assert exact shipped routes and default-off password login.
- Exact-head CI status: PENDING until GitHub Actions result is checked. No production, provider, device or staging E2E was run.

Next: pass exact PR HEAD tests, merge, then connect mobile login and read-only store picker.

## POS-BE-013 additions (2026-11-19)

Read `docs/POS_LOGIN_THROTTLE_V1.md` before enabling staging. The POS password service requires the shared `FAC_POS_AUTH_RATE_LIMIT_HMAC_KEY` base64 secret (32+ bytes), and V15 PostgreSQL schema. Login attempts are atomically capped at 8/60s per normalized email and 30/60s per actual servlet socket source. Counts include successes, failed passwords and non-POS identities. A limiter failure or missing key returns 503 before the upstream password verifier; exhausted buckets return generic 429 without creating a session. The broad shared identity-login web controller and production password gate remain OFF. Automated tests do not certify perimeter/gateway brute-force controls or real-device login.
