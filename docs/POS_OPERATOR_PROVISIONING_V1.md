# POS-BE-014: Internal OWNER-approved operator and store provisioning

Status: source and tests staged on `feat/pos-be-014-internal-operator-provisioning-20261119`; CI to be verified. Not a deployment or a self-service API.

## Admitted authority and boundaries
- No HTTP endpoint, app route, startup runner, CLI or OAuth/OTP/registration API is introduced. The `OperatorProvisioningService` Spring bean exists only when `fac.pos.provisioning.operator-provisioning-enabled=true`; checked-in default is OFF and `application-production.yml` explicitly pins it OFF.
- A future trusted operator adapter must derive `actorIdentityId` exclusively from a server-verified identity-login JWT. This internal Java method must NOT be directly bound to arbitrary client parameters or to a background/unattested caller. The current branch does not provide such an adapter.
- Existing active OWNER permission checks and the pessimistic merchant lock are reused via `OwnerMembershipService.grant`; a CASHIER, MANAGER, AUDITOR, nonmember, suspended identity or wrong-merchant actor cannot provision through that service. The new provisioning operation permits ONLY CASHIER or AUDITOR targets, preventing OWNER/MANAGER bootstrap privilege escalation.
- The target identity MUST already be ACTIVE in the independent released shared identity-login library. A verified EMAIL local method with nonblank password hash must exist. The service does NOT register an account, create a password, trigger or bypass e-mail verification or issue a session.
- Target may have an existing active POS user (their global display name is **not changed**) or no POS user (one is created). Inactive existing POS users are never silently reactivated; duplicate memberships fail, preventing silent role changes.

## Tenant and transaction integrity
- Must supply 1–16 unique store UUIDs, all ACTIVE and scoped to the same ACTIVE merchant. Store assignment is restricted to CASHIER/AUDITOR membership, with no terminal trust or sales permission inferred.
- POS user creation, membership grant, multi-store assignments and `MEMBERSHIP_GRANTED` / `STORE_ASSIGNED` / `OPERATOR_PROVISIONED` audit rows commit together in one Spring transaction. An unauthorized actor, DB unique/FK violation or audit failure rolls everything back.
- PostgreSQL V1 composite FKs continue to bind store and membership to the same merchant; no new migration or database table is needed.
- `approvalReference` (1–128 chars) is an audit tracking reference ONLY, not a cryptographic approval or identity proof. Never place secrets/PII in it.
- No suspended store, cross-merchant assignment, automatic reuse of an inactive membership or permission to activate a terminal.

## Verification
- Mockito tests: verified/unverified identity; active/inactive reused POS user; OWNER/MANAGER target rejection; no self provisioning; duplicate/foreign stores; non-OWNER denial and audit expectations.
- Real Java25 PostgreSQL16 Testcontainers: bootstrap owner, pre-verified email target, scoped CASHIER assignment, tenant and unassigned store denial, all audit actions, duplicate membership and non-OWNER rollback of user/assignments.
- Default Spring context verifies the operator service bean is missing. `FinancialSafetyDefaultsTest` pins explicit default OFF; production config pins OFF.
- **Exact-head CI and post-merge main CI pending**, no production/hardware validation.

## Open release decisions
1. Approved external operator workflow: authenticate OWNER from server-verified principal, require independent approval/evidence, enforce CSRF/rate-limiting and secure resource authorization before ANY endpoint/CLI is exposed.
2. Operator identity provisioning is **not implemented** in POS: current flow requires an existing active, verified identity-login EMAIL method.
3. Need real staging TLS login on an Android device with an operator-created identity and authorized store; existing mobile UI only supports read-only choice.
4. Independent security review required for RBAC, tenant audit immutability, operator onboarding and terminal attestation; production login remains hard OFF. Financial, device vendor, payment/refund/fiscal flows remain CLOSED.
