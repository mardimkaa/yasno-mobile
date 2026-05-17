#!/usr/bin/env bash
set -euo pipefail

if [[ $# -lt 1 ]]; then
  echo "Usage: $0 <path-to-postgres.dump> [path-to-uploads.tar.gz]" >&2
  exit 1
fi

DUMP_PATH="$(realpath "$1")"
UPLOADS_ARCHIVE="${2:-}"

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
BACKEND_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
COMPOSE_FILE="${COMPOSE_FILE:-$BACKEND_DIR/docker-compose.server.yml}"
ENV_FILE="${ENV_FILE:-$BACKEND_DIR/.env.server}"
YASNO_API_UID="${YASNO_API_UID:-10001}"
YASNO_API_GID="${YASNO_API_GID:-10001}"

if [[ ! -f "$ENV_FILE" ]]; then
  echo "Missing env file: $ENV_FILE" >&2
  exit 1
fi

if [[ ! -f "$DUMP_PATH" ]]; then
  echo "Dump file not found: $DUMP_PATH" >&2
  exit 1
fi

set -a
source "$ENV_FILE"
set +a

docker compose --env-file "$ENV_FILE" -f "$COMPOSE_FILE" up -d postgres >/dev/null

POSTGRES_CONTAINER="$(
  docker compose --env-file "$ENV_FILE" -f "$COMPOSE_FILE" ps -q postgres
)"

if [[ -z "$POSTGRES_CONTAINER" ]]; then
  echo "postgres container is not running" >&2
  exit 1
fi

echo "[restore] waiting for postgres health"
for _ in $(seq 1 30); do
  if docker inspect --format='{{json .State.Health.Status}}' "$POSTGRES_CONTAINER" 2>/dev/null | grep -q '"healthy"'; then
    break
  fi
  sleep 2
done

echo "[restore] restoring database from $DUMP_PATH"
cat "$DUMP_PATH" | docker compose --env-file "$ENV_FILE" -f "$COMPOSE_FILE" exec -T postgres \
  pg_restore --clean --if-exists --no-owner --no-privileges -U "$POSTGRES_USER" -d "$POSTGRES_DB"

if [[ -n "$UPLOADS_ARCHIVE" ]]; then
  UPLOADS_ARCHIVE="$(realpath "$UPLOADS_ARCHIVE")"
  if [[ ! -f "$UPLOADS_ARCHIVE" ]]; then
    echo "Uploads archive not found: $UPLOADS_ARCHIVE" >&2
    exit 1
  fi
  UPLOADS_VOLUME="${UPLOADS_VOLUME:-yasno_server_uploads}"
  echo "[restore] restoring uploads archive to volume $UPLOADS_VOLUME"
  docker run --rm \
    -e YASNO_API_UID="$YASNO_API_UID" \
    -e YASNO_API_GID="$YASNO_API_GID" \
    -v "${UPLOADS_VOLUME}:/to" \
    -v "$(dirname "$UPLOADS_ARCHIVE"):/backup:ro" \
    alpine:3.20 \
    sh -lc 'cd /to && rm -rf ./* && tar -xzf "/backup/'"$(basename "$UPLOADS_ARCHIVE")"'" -C /to && mkdir -p /to/images && chown -R "$YASNO_API_UID:$YASNO_API_GID" /to && chmod -R u+rwX,go+rX /to'
fi

echo "[restore] done"
