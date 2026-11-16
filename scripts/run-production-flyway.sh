#!/usr/bin/env bash
# Controlled, one-shot migration job. NEVER run from the app process.
# Must execute with an approved, pinned Flyway CLI in an isolated runner.
set -euo pipefail
set +x
umask 077

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
MIGRATIONS="${ROOT}/src/main/resources/db/migration"

: "${DB_URL:?Set the expected application database JDBC URL for target matching}"
: "${FLYWAY_URL:?Set the migration JDBC URL only in the isolated job}"
: "${FLYWAY_USER:?Set the separate migration account only in the isolated job}"
: "${FLYWAY_PASSWORD:?Set the migration password only in the isolated job}"

if [[ "${FLYWAY_URL}" != jdbc:postgresql://* ]]; then
  echo "Flyway URL must use JDBC PostgreSQL" >&2
  exit 2
fi
if [[ "${FLYWAY_URL}" != "${DB_URL}" ]]; then
  echo "Flyway and runtime database URLs must match" >&2
  exit 2
fi
if [[ -n "${DB_APP_USER:-}" && "${FLYWAY_USER}" == "${DB_APP_USER}" ]]; then
  echo "Migration and runtime database roles must differ" >&2
  exit 2
fi
if [[ ! -d "${MIGRATIONS}" ]]; then
  echo "Versioned migrations missing from checked-out release" >&2
  exit 2
fi
if ! command -v flyway >/dev/null 2>&1; then
  echo "An approved pinned Flyway CLI must be provided by the migration runner" >&2
  exit 2
fi

# Flyway reads FLYWAY_URL / FLYWAY_USER / FLYWAY_PASSWORD from the environment.
# Credentials must never be placed on the command line or persisted in files.
exec flyway "-locations=filesystem:${MIGRATIONS}" migrate
