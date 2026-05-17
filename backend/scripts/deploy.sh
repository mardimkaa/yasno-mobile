#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
BACKEND_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
COMPOSE_FILE="${COMPOSE_FILE:-$BACKEND_DIR/docker-compose.server.yml}"
ENV_FILE="${ENV_FILE:-$BACKEND_DIR/.env.server}"
HEALTH_URL="${HEALTH_URL:-http://127.0.0.1/health}"
UPLOADS_VOLUME="${UPLOADS_VOLUME:-yasno_server_uploads}"
YASNO_API_UID="${YASNO_API_UID:-10001}"
YASNO_API_GID="${YASNO_API_GID:-10001}"

if [[ ! -f "$ENV_FILE" ]]; then
  echo "Missing env file: $ENV_FILE" >&2
  exit 1
fi

echo "[deploy] creating pre-deploy backup"
"$SCRIPT_DIR/backup-db.sh"

echo "[deploy] validating compose config"
docker compose --env-file "$ENV_FILE" -f "$COMPOSE_FILE" config >/dev/null

echo "[deploy] checking prebuilt api image"
if ! docker image inspect yasno-api:server >/dev/null 2>&1; then
  echo "Missing Docker image yasno-api:server. Load it before deploying: docker load -i api-image.tar" >&2
  exit 1
fi

echo "[deploy] pulling lightweight base images"
docker compose --env-file "$ENV_FILE" -f "$COMPOSE_FILE" pull postgres nginx

echo "[deploy] starting postgres"
docker compose --env-file "$ENV_FILE" -f "$COMPOSE_FILE" up -d --no-build postgres

POSTGRES_CONTAINER="$(
  docker compose --env-file "$ENV_FILE" -f "$COMPOSE_FILE" ps -q postgres
)"
for _ in $(seq 1 30); do
  if docker inspect --format='{{json .State.Health.Status}}' "$POSTGRES_CONTAINER" 2>/dev/null | grep -q '"healthy"'; then
    break
  fi
  sleep 2
done

echo "[deploy] preparing uploads volume $UPLOADS_VOLUME"
docker volume create "$UPLOADS_VOLUME" >/dev/null
docker run --rm \
  -e YASNO_API_UID="$YASNO_API_UID" \
  -e YASNO_API_GID="$YASNO_API_GID" \
  -v "${UPLOADS_VOLUME}:/uploads" \
  alpine:3.20 \
  sh -lc 'mkdir -p /uploads/images && chown -R "$YASNO_API_UID:$YASNO_API_GID" /uploads && chmod -R u+rwX,go+rX /uploads'

echo "[deploy] starting api and nginx"
docker compose --env-file "$ENV_FILE" -f "$COMPOSE_FILE" up -d --no-build api nginx

echo "[deploy] waiting for health endpoint $HEALTH_URL"
for _ in $(seq 1 30); do
  if curl -fsS "$HEALTH_URL" >/dev/null; then
    break
  fi
  sleep 2
done

curl -fsS "$HEALTH_URL"
echo
echo "[deploy] done"
