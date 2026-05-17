#!/usr/bin/env bash
set -euo pipefail

POSTGRES_CONTAINER="${POSTGRES_CONTAINER:-yasno-postgres}"
POSTGRES_USER="${POSTGRES_USER:-yasno}"
POSTGRES_DB="${POSTGRES_DB:-yasno}"
KEEP_TABLES="${KEEP_TABLES:-flyway_schema_history}"

if [[ "${CONFIRM_CLEAR_DB:-}" != "yes" ]]; then
  echo "This deletes all data from database '$POSTGRES_DB' in container '$POSTGRES_CONTAINER'." >&2
  echo "Run with CONFIRM_CLEAR_DB=yes to continue." >&2
  exit 1
fi

if ! docker inspect "$POSTGRES_CONTAINER" >/dev/null 2>&1; then
  echo "Postgres container not found: $POSTGRES_CONTAINER" >&2
  exit 1
fi

echo "[clear-db] waiting for postgres readiness"
for _ in $(seq 1 30); do
  if docker exec "$POSTGRES_CONTAINER" pg_isready -U "$POSTGRES_USER" -d "$POSTGRES_DB" >/dev/null 2>&1; then
    break
  fi
  sleep 2
done

if ! docker exec "$POSTGRES_CONTAINER" pg_isready -U "$POSTGRES_USER" -d "$POSTGRES_DB" >/dev/null 2>&1; then
  echo "Postgres is not ready in container: $POSTGRES_CONTAINER" >&2
  exit 1
fi

echo "[clear-db] truncating public tables except: $KEEP_TABLES"
docker exec -i "$POSTGRES_CONTAINER" psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB" <<SQL
DO \$\$
DECLARE
    tables_to_keep text[] := string_to_array('${KEEP_TABLES}', ',');
    tables_to_truncate text;
BEGIN
    SELECT string_agg(format('%I.%I', schemaname, tablename), ', ')
    INTO tables_to_truncate
    FROM pg_tables
    WHERE schemaname = 'public'
      AND NOT (tablename = ANY (tables_to_keep));

    IF tables_to_truncate IS NULL THEN
        RAISE NOTICE 'No tables to truncate.';
    ELSE
        EXECUTE 'TRUNCATE TABLE ' || tables_to_truncate || ' RESTART IDENTITY CASCADE';
    END IF;
END \$\$;
SQL

echo "[clear-db] done"
