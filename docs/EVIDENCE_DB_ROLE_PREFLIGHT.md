# POS-BE-007K | Least-privilege PostgreSQL evidence role preflight

**DRAFT / opt-in check / no GRANT or REVOKE executed by the application.**
Stacked on PR #29. No financial endpoint, vault operation or key retirement.

## Problem

Flyway V12/V14 reject UPDATE and DELETE on evidence rows through triggers.
But an application connecting as PostgreSQL schema owner, superuser or
another highly privileged role may disable those triggers, drop tables,
or truncate audit evidence. Therefore the safety property is weaker if
the normal runtime uses the migration owner's JDBC credentials.

## Startup guard

Set `FAC_POS_EVIDENCE_DB_ROLE_PREFLIGHT_ENABLED=true` to enable.
It defaults to **false**, and does not query the DB when off.

`ProviderEvidenceDbRolePreflight` uses the **actual active JDBC user**:
- Denies a superuser or a role with CREATEROLE, BYPASSRLS or REPLICATION.
- Denies CREATE on database/public schema, including access inherited
  through role grants.
- Requires all FIVE expected immutable/security-policy tables in
  schema `public` to exist: V10 verified bindings, V11 original vault,
  V12 versioned vault, V13 write policy and V14 audit journal.
- Denies effective ownership privileges and even **NOINHERIT owner-role
  memberships** that permit `SET ROLE` into a table owner, or effective
  `UPDATE`, `DELETE`, `TRUNCATE` on ANY of those tables.
- Denies connections whose `session_user` differs from `current_user`:
  a privileged login that merely switches into a restricted role is not
  an acceptable separate runtime identity.
- Returns generic errors without role name, connection string, secret,
  provider ID, or tenant data. No privilege changes or API routes.

This is intentionally a **fail-fast startup check**, not a runtime admin
operation or production policy writer. Its result describes the current
DB/role snapshot; DBA privileges can change after startup.

## Deployment requirement

**Use two different accounts:**

- Migration account owns schema/migrations, runs Flyway V1–V14 at
  deployment time with controlled credentials and explicit approval.
- Application account is a non-owner with only required database access
  to business tables and narrowly scoped SELECT/INSERT for evidence
  tables. Never grant UPDATE/DELETE/TRUNCATE on those evidence tables,
  schema CREATE, or owner/superuser membership.

The repo currently has `spring.flyway.enabled=true` and no separately
configured Flyway user in the checked-in YAML. The production deployment
must run Flyway as a separately controlled job or configure secure
Flyway-specific credentials and restrict the application datasource.
**Simply turning the guard on while using the migration owner is
expected to stop application startup.**

Privileges in this check are restricted to the evidence/security-policy
tables; other application tables require a separate full-permission
inventory and least-privilege rollout review.

## Verification

- `ProviderEvidenceDbRolePreflightTest`: disabled default makes no
  database call; privileged credentials, schema CREATE and DB outages
  fail closed.
- `ProviderEvidenceDbRolePreflightIntegrationTest`: actual PostgreSQL16
  Testcontainers Flyway V1–V14 with two JDBC logins. DB owner is denied;
  restricted SELECT/INSERT-only app login passes. GRANT UPDATE on one
  evidence table, CREATE on public schema, or TRUNCATE on V14 audit
  journal individually causes preflight failure.

Full Java25 CI is REQUIRED at the final code SHA before merge.
No production database credentials or grants are changed by this PR.

## Remaining blockers

- Identity Login production activation and independently signed global
  security-officer authorization
- Security-reviewed deployment manifests, migration separation, real
  PostgreSQL grants/revocation rollout and tests using production-equivalent
  roles and backups
- Off-DB immutable audit export and KMS/HSM key recovery
- Verified provider-signed TMS/acquirer evidence, settlement and fiscal
  contracts, authorized charge/refund operations and mobile end-to-end tests

**No live payment, automatic money retry or V1 key deletion.**

## V33–V35 reconciliation extension (PROPOSED)

The guarded runtime must not possess INSERT (including column grants) on reconciliation review evidence, requests or decisions. Column-level UPDATE is forbidden on all eight protected relations as well. The default-off request writer remains a staging proposal; a guarded deployment cannot receive those write grants without a separately approved rollout and policy change. Integration tests cover grant and revoke boundaries; CI pending.
