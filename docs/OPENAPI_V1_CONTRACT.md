# POS-INT-002: OpenAPI v1 contract and lifecycle

## Authoritative contract
`src/main/resources/contracts/openapi/fac-pos-v1.yaml` is the OpenAPI 3.1.0
source for **implemented public HTTP routes**. The file intentionally only
documents `GET /api/v1/system/ping` (anonymous), `GET /api/v1/auth/me`
and `GET /api/v1/auth/context` (verified bearer with active POS user),
`POST /api/v1/auth/password-login` (staging-only gated password login)
and `POST /api/v1/auth/logout` (verified session revocation).
The optional staging password login remains hard OFF in production.
POS-BE-013 adds 429 for atomic per-account/per-source throttle exhaustion
and 503 for missing HMAC key/DB outage or disabled admission.

Endpoint paths are compared with controller `@RequestMapping`/`@GetMapping`/`@PostMapping` declarations and OpenAPI YAML syntax, security and future lifecycle assertions inside `OpenApiV1ContractTest`. Existing independent `IdentityLoginStarterContextTest` still verifies real authenticated HTTP behavior. These tests run in Java 25 CI.

## POS-BE-008 discovery response (read-only)

`GET /api/v1/auth/context` is a selection-only scope response with
`userId` and `merchants[{id,name,role,stores[{id,code,name}]}]`.
Unknown/inactive POS user => 403; anonymous/invalid JWT => 401.
Stores are filtered by active merchant membership, active merchant and active store.
CASHIER/AUDITOR are restricted to live store assignments in the same merchant.
OWNER/MANAGER see their own active merchant stores according to existing RBAC.
No activation, permission to transact, terminal enrollment, or login/registration
endpoint is implied.

## Proposed, not implemented
Schemas `ApiError`, `ExternalOutcome` and `FinancialOperationState`
have `x-fac-lifecycle: PROPOSED`; no endpoint consumes or produces them yet.
In particular current HTTP 401/403 responses do **not** promise a structured
JSON body. No financial, refund, terminal or PMS HTTP paths are declared.

The `UNKNOWN` provider outcome is not a decline and must never be used to
authorize repeating a charge. `RECONCILIATION_REQUIRED` is a future workflow
state, not an HTTP endpoint that exists today.

## Versioning policy
- Public API paths use `/api/v1`; compatibility-breaking response/parameter
  changes require `/api/v2` or formal compatible migration.
- Do not silently add `x-fac-lifecycle: PROPOSED` paths to deployed OpenAPI
  client builds. Proposed future schemas exist for planning only.
- Generate mobile types only from shipped paths and implemented schemas; do not
  infer price, currency scale, tax ownership, terminal privileges or payment
  retries from legacy JSON examples.
- Any new endpoint needs service-level tenant/terminal authorization,
  idempotency/reconciliation (for financial flows), executable contract tests
  and CI passing before inclusion in this contract.
- The contract is kept in source control, not served anonymously by a new HTTP
  endpoint. A documentation portal can be considered after security review.

## Next
Safe explicit error response format with RFC7807/structured code and verified
401/403 tests, then a read-only catalog endpoint only after trusted PMS
connection, amount/stock authority and store entitlement are established.
