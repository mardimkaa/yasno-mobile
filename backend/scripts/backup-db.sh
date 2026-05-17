#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
BACKEND_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
COMPOSE_FILE="${COMPOSE_FILE:-$BACKEND_DIR/docker-compose.server.yml}"
ENV_FILE="${ENV_FILE:-$BACKEND_DIR/.env.server}"
BACKUP_ROOT="${BACKUP_ROOT:-$BACKEND_DIR/backups}"
TIMESTAMP="${TIMESTAMP:-$(date +%Y%m%d-%H%M%S)}"
BACKUP_DIR="$BACKUP_ROOT/$TIMESTAMP"

if [[ ! -f "$ENV_FILE" ]]; then
  echo "Missing env file: $ENV_FILE" >&2
  exit 1
fi

mkdir -p "$BACKUP_DIR"

echo "[backup] using compose file: $COMPOSE_FILE"
echo "[backup] using env file: $ENV_FILE"

docker compose --env-file "$ENV_FILE" -f "$COMPOSE_FILE" up -d postgres >/dev/null

POSTGRES_CONTAINER="$(
  docker compose --env-file "$ENV_FILE" -f "$COMPOSE_FILE" ps -q postgres
)"

if [[ -z "$POSTGRES_CONTAINER" ]]; then
  echo "postgres container is not running" >&2
  exit 1
fi

echo "[backup] waiting for postgres health"
for _ in $(seq 1 30); do
  if docker inspect --format='{{json .State.Health.Status}}' "$POSTGRES_CONTAINER" 2>/dev/null | grep -q '"healthy"'; then
    break
  fi
  sleep 2
done

set -a
source "$ENV_FILE"
set +a

echo "[backup] dumping database to $BACKUP_DIR/postgres.dump"
docker compose --env-file "$ENV_FILE" -f "$COMPOSE_FILE" exec -T postgres \
  pg_dump -Fc -U "$POSTGRES_USER" "$POSTGRES_DB" > "$BACKUP_DIR/postgres.dump"

UPLOADS_VOLUME="${UPLOADS_VOLUME:-yasno_server_uploads}"
echo "[backup] archiving uploads volume $UPLOADS_VOLUME"
docker run --rm \
  -v "${UPLOADS_VOLUME}:/from:ro" \
  -v "$BACKUP_DIR:/to" \
  alpine:3.20 \
  sh -lc 'cd /from && tar -czf /to/uploads.tar.gz .'

cat > "$BACKUP_DIR/manifest.txt" <<EOF
timestamp=$TIMESTAMP
compose_file=$COMPOSE_FILE
env_file=$ENV_FILE
postgres_db=$POSTGRES_DB
postgres_user=$POSTGRES_USER
uploads_volume=$UPLOADS_VOLUME
EOF

echo "[backup] ready: $BACKUP_DIR"
