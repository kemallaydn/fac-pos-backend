# POS-BE-007L: Separate production Flyway job from runtime DB credentials

**DRAFT / no production deployment performed / no live payments.**
Stacked on POS-BE-007K PR #30, then PRs #29–#19.

## Security decision

A different `spring.flyway.user` value inside the **same application
process** would still expose migration-owner credentials to a compromised
application container/JVM. This branch deliberately does NOT do that.

Instead, use two completely separate environments:

| Scope | Runtime application | One-shot migration job |
|---|---|---|
| Spring profile | `production` | **Never** starts the application |
| Credentials | `DB_URL`, `DB_APP_USER`, `DB_APP_PASSWORD` | `FLYWAY_URL`, `FLYWAY_USER`, `FLYWAY_PASSWORD` |
| Database user | Non-owner, least privilege | V1–V14 migration owner |
| Flyway | **Disabled** in `application-production.yml` | Standalone approved Flyway CLI |
| SQL schema | Hibernate `ddl-auto=validate` | Versioned SQL files from this exact release |
| Evidence privilege guard | **Enabled** in production profile | Not applicable |
| Payment/provider gates | Inherit default OFF | Not applicable |

A migration password **must not** exist in the app pod, its env, secrets,
volumes, process arguments, or logging. Never put migration credentials
inside `application.yml`, `application-production.yml`, application
container images, shell command args, or GitHub Actions outputs.

## Production application startup

Set `SPRING_PROFILES_ACTIVE=production` on the **application only**.
The profile requires `DB_URL`, `DB_APP_USER`, `DB_APP_PASSWORD` without
unsafe local defaults. It sets:

- `spring.flyway.enabled=false`: runtime cannot attempt migration
- `spring.jpa.hibernate.ddl-auto=validate`: incompatible/missing schema
  causes application startup failure; NO auto schema writes
- `fac.pos.security.evidence-db-role-preflight-enabled=true`: current
  app DB login must have no DDL, evidence owner or UPDATE/DELETE/TRUNCATE
  privilege (V10–V14 tables)

The existing production authentication and financial controls are NOT
implicitly enabled. All finance and TMS/PMS flags remain OFF.

## One-shot migration

An authorized deployment pipeline or security officer provisions a
**separate** Flyway migration login with PostgreSQL schema ownership.
Migration job injects ONLY `FLYWAY_URL`, `FLYWAY_USER`,
`FLYWAY_PASSWORD` and the **required** expected target `DB_URL` plus optional app
username for role comparison. An approved pinned Flyway CLI with PostgreSQL
support must be preinstalled. The script performs no installation.

Use the release's checked-out source with the exact Flyway SQL files:

```sh
# Run in isolated migration job, never in the application deployment.
# All FLYWAY_* secrets are injected securely by the job's secret store.
bash scripts/run-production-flyway.sh
```

The script requires a PostgreSQL JDBC URL, migration password, nonempty
migration username, requires `DB_URL` and validates exact `FLYWAY_URL` target equality,
rejects the same username as `DB_APP_USER` when provided, checks
availability of the preinstalled Flyway CLI, and invokes `flyway` with
`-locations=filesystem:<checkout>/src/main/resources/db/migration migrate`.

Flyway reads its username/password through `FLYWAY_*` environment
variables, NOT CLI arguments. The script disables `xtrace`. The
migration job itself must also prevent env dumps and publish no secret
logs. Pin the CLI/database driver version and scan the migration diff
before running in an approved release pipeline.

**No migration job is installed or run in the current conversation.**
No production DB credentials or live schemas were read or modified.

## DB account/grant preparation

An authorized DBA provisions migration-owner and runtime roles with
different credentials and no role-inheritance route into the owner.
Migration owner receives schema DDL rights, runtime app does not.

After V1–V14 migration, the DBA applies only the operations-approved
privileges needed by business tables and:

- V10 verified reference bindings: permitted SELECT and INSERT only
- V11 original reference vault: SELECT and INSERT only
- V12 versioned reference vault: SELECT and INSERT only
- V13 one-way reference policy: SELECT only
- V14 global integrity audit journal: permitted SELECT and INSERT only

**Never grant** UPDATE, DELETE or TRUNCATE on these tables to the
application user. No CREATE on schema/database; no superuser,
CREATEROLE, BYPASSRLS, REPLICATION, schema ownership or membership
capable of `SET ROLE` into an owner.

The application preflight is an additional guard; DB-managed grants,
separate deployment environments, backups, external immutable audit and
monitoring are still mandatory.

## Deployment order

1. Backup and migration review, exact release SHA approval and change
   ticket. Capture current V1 write fence state; V13 must remain OPEN
   unless a separately authorized V1 cutover is completed.
2. Provision migration owner and restricted app role separately.
3. Run **only** the isolated migration job (Flyway V1–V14). Inspect
   migration history and apply controlled application grants.
4. Remove migration credentials from the job's lifetime; ensure app
   container has ONLY its own DB account.
5. Start app with `SPRING_PROFILES_ACTIVE=production`.
   Schema validation, DB-role guard and all default-OFF provider gates
   must pass. On failure, STOP; do not grant the app owner credentials.
6. Test read-only identity/ping and observe DB privilege denials. Verify
   external audit retention and require an independent security review.

Rollback is NOT simply reversing Flyway or dropping evidence tables.
Use a pre-approved database restore/redeploy strategy while preserving
immutable events and audit history.

## CI verification

- `ProductionDatabaseProfileTest`: the packaged YAML has required app
  secrets, Flyway disabled, schema validation and mandatory privilege guard.
- `ProductionMigrationScriptTest`: no credentials, missing expected DB URL, same user, wrong URL
  cause nonzero exit; valid isolated credentials invoke only the migrations
  directory and never place the password on the command line.
- `ProductionMigrationBoundaryIntegrationTest`: actual PostgreSQL16:
  the test migrates using a distinct non-superuser owner, provisions
  a read-only app principal and then starts **real Spring Boot using only
  the production profile**. Confirms no Flyway bean, real runtime JDBC
  login, 14 existing migrations, role preflight success, disabled finance
  features, and rejection of immutable evidence TRUNCATE/DELETE.
- Parent PR #30 exact HEAD `83cfe9c40a0723e8fc469ebe34d84eafd8cd8523`
  passed [Actions #43972768541](https://github.com/kemallaydn/fac-pos-backend/actions/runs/43972768541):
  **248 tests, 0 failures/errors/skips, Java25, PostgreSQL16 Flyway V1–V14**.

A real production environment deployment, full business-table grant
matrix, pinned Flyway CLI binary verification and disaster-recovery test
still require independent operational approval.

**NO V1 key retirement, no bank/TMS IO, no financial endpoint, no merge.**
