#!/usr/bin/env bash

set -Eeuo pipefail

readonly DEFAULT_TARGET_DIR="/opt/yasno-backend"
readonly REQUIRED_BUNDLE_FILES=(
  "api-image.tar"
  "postgres.dump"
  "uploads.tar.gz"
  "manifest.json"
  "SHA256SUMS.txt"
  "docker-compose.server.yml"
  "Caddyfile"
  ".env.server.example"
  "import-yasno-backend-bundle.sh"
  "DOCKER_SERVER_MIGRATION.md"
)
readonly UPLOADS_VOLUME_NAME="yasno_server_uploads"
readonly YASNO_API_UID="${YASNO_API_UID:-10001}"
readonly YASNO_API_GID="${YASNO_API_GID:-10001}"

TMP_DIR=""

cleanup() {
  if [[ -n "${TMP_DIR}" && -d "${TMP_DIR}" ]]; then
    rm -rf "${TMP_DIR}"
  fi
}
trap cleanup EXIT

die() {
  printf 'ERROR: %s\n' "$*" >&2
  exit 1
}

log() {
  printf '==> %s\n' "$*"
}

require_cmd() {
  command -v "$1" >/dev/null 2>&1 || die "Required command not found: $1"
}

resolve_bundle_dir() {
  local candidate="$1"
  if [[ -f "${candidate}/manifest.json" ]]; then
    printf '%s\n' "${candidate}"
    return 0
  fi

  local nested
  nested="$(find "${candidate}" -mindepth 2 -maxdepth 2 -type f -name manifest.json | head -n 1 || true)"
  if [[ -n "${nested}" ]]; then
    dirname "${nested}"
    return 0
  fi

  die "Could not find manifest.json inside ${candidate}"
}

ensure_bundle_files() {
  local bundle_dir="$1"
  local path
  for path in "${REQUIRED_BUNDLE_FILES[@]}"; do
    [[ -f "${bundle_dir}/${path}" ]] || die "Bundle is missing required file: ${path}"
  done
}

install_runtime_files() {
  local bundle_dir="$1"
  local target_dir="$2"

  install -d "${target_dir}"
  install -m 0644 "${bundle_dir}/docker-compose.server.yml" "${target_dir}/docker-compose.server.yml"
  install -m 0644 "${bundle_dir}/Caddyfile" "${target_dir}/Caddyfile"
  install -m 0644 "${bundle_dir}/.env.server.example" "${target_dir}/.env.server.example"
  install -m 0644 "${bundle_dir}/DOCKER_SERVER_MIGRATION.md" "${target_dir}/DOCKER_SERVER_MIGRATION.md"
  install -m 0755 "${bundle_dir}/import-yasno-backend-bundle.sh" "${target_dir}/import-yasno-backend-bundle.sh"
}

require_env_file() {
  local env_file="$1"

  [[ -f "${env_file}" ]] || die ".env.server is missing in target dir. Fill ${env_file}.example and rerun."
  grep -Eq '^POSTGRES_DB=.+' "${env_file}" || die "POSTGRES_DB is missing in ${env_file}"
  grep -Eq '^POSTGRES_USER=.+' "${env_file}" || die "POSTGRES_USER is missing in ${env_file}"
  grep -Eq '^POSTGRES_PASSWORD=.+' "${env_file}" || die "POSTGRES_PASSWORD is missing in ${env_file}"
  grep -Eq '^DATABASE_URL=.+' "${env_file}" || die "DATABASE_URL is missing in ${env_file}"
  grep -Eq '^DATABASE_USER=.+' "${env_file}" || die "DATABASE_USER is missing in ${env_file}"
  grep -Eq '^DATABASE_PASSWORD=.+' "${env_file}" || die "DATABASE_PASSWORD is missing in ${env_file}"
  grep -Eq '^JWT_SECRET=.+' "${env_file}" || die "JWT_SECRET is missing in ${env_file}"
  grep -Eq '^PUBLIC_API_HOST=.+' "${env_file}" || die "PUBLIC_API_HOST is missing in ${env_file}"
  grep -Eq '^RESET_PASSWORD_BASE_URL=.+' "${env_file}" || die "RESET_PASSWORD_BASE_URL is missing in ${env_file}"
  grep -Eq '^CORS_ALLOWED_HOSTS=.+' "${env_file}" || die "CORS_ALLOWED_HOSTS is missing in ${env_file}"

  if grep -Eqi 'change-me|fill-from-secure-storage|<fill|todo' "${env_file}"; then
    die "${env_file} still contains placeholder values. Replace them with real server values and rerun."
  fi
}

compose() {
  docker compose --env-file "${ENV_FILE}" -f "${COMPOSE_FILE}" "$@"
}

wait_for_service_health() {
  local service_name="$1"
  local timeout_seconds="$2"
  local started_at
  local container_id
  local status

  started_at="$(date +%s)"
  while true; do
    container_id="$(compose ps -q "${service_name}")"
    [[ -n "${container_id}" ]] || die "Could not resolve container id for service ${service_name}"

    status="$(docker inspect -f '{{if .State.Health}}{{.State.Health.Status}}{{else}}{{.State.Status}}{{end}}' "${container_id}")"
    if [[ "${status}" == "healthy" || "${status}" == "running" ]]; then
      return 0
    fi
    if [[ "${status}" == "unhealthy" || "${status}" == "exited" || "${status}" == "dead" ]]; then
      die "Service ${service_name} is not healthy: ${status}"
    fi
    if (( $(date +%s) - started_at >= timeout_seconds )); then
      die "Timed out waiting for service ${service_name} to become healthy"
    fi
    sleep 2
  done
}

extract_public_host() {
  grep '^PUBLIC_API_HOST=' "${ENV_FILE}" | tail -n 1 | cut -d'=' -f2-
}

[[ $# -ge 1 && $# -le 2 ]] || die "Usage: bash import-yasno-backend-bundle.sh <bundle-dir-or-tar.gz> [target-dir]"

require_cmd docker
require_cmd tar
require_cmd sha256sum
require_cmd mktemp
require_cmd install
require_cmd grep
require_cmd find

BUNDLE_INPUT="$1"
TARGET_DIR="${2:-${DEFAULT_TARGET_DIR}}"

if [[ -d "${BUNDLE_INPUT}" ]]; then
  BUNDLE_DIR="$(resolve_bundle_dir "${BUNDLE_INPUT}")"
elif [[ -f "${BUNDLE_INPUT}" ]]; then
  TMP_DIR="$(mktemp -d)"
  log "Extracting bundle archive"
  tar -xzf "${BUNDLE_INPUT}" -C "${TMP_DIR}"
  BUNDLE_DIR="$(resolve_bundle_dir "${TMP_DIR}")"
else
  die "Bundle path does not exist: ${BUNDLE_INPUT}"
fi

ensure_bundle_files "${BUNDLE_DIR}"

log "Verifying bundle checksums"
(
  cd "${BUNDLE_DIR}"
  sha256sum -c SHA256SUMS.txt
)

log "Installing runtime files into ${TARGET_DIR}"
install_runtime_files "${BUNDLE_DIR}" "${TARGET_DIR}"

COMPOSE_FILE="${TARGET_DIR}/docker-compose.server.yml"
ENV_FILE="${TARGET_DIR}/.env.server"

require_env_file "${ENV_FILE}"

log "Validating Docker Compose configuration"
compose config >/dev/null

log "Loading API image"
docker load -i "${BUNDLE_DIR}/api-image.tar" >/dev/null

log "Stopping application services before restore"
compose stop api caddy >/dev/null 2>&1 || true

log "Starting PostgreSQL only"
compose up -d postgres >/dev/null
wait_for_service_health "postgres" 120

POSTGRES_CONTAINER_ID="$(compose ps -q postgres)"
[[ -n "${POSTGRES_CONTAINER_ID}" ]] || die "Could not find postgres container after startup"

log "Restoring PostgreSQL dump"
docker cp "${BUNDLE_DIR}/postgres.dump" "${POSTGRES_CONTAINER_ID}:/tmp/postgres.dump"
docker exec "${POSTGRES_CONTAINER_ID}" sh -lc 'PGPASSWORD="$POSTGRES_PASSWORD" pg_restore --clean --if-exists --no-owner --no-privileges -U "$POSTGRES_USER" -d "$POSTGRES_DB" /tmp/postgres.dump'
docker exec "${POSTGRES_CONTAINER_ID}" sh -lc 'rm -f /tmp/postgres.dump'

log "Restoring uploads volume"
docker volume create "${UPLOADS_VOLUME_NAME}" >/dev/null
docker run --rm \
  -e YASNO_API_UID="${YASNO_API_UID}" \
  -e YASNO_API_GID="${YASNO_API_GID}" \
  -v "${UPLOADS_VOLUME_NAME}:/restore" \
  -v "${BUNDLE_DIR}:/bundle:ro" \
  alpine:3.20 \
  sh -lc 'mkdir -p /restore && find /restore -mindepth 1 -maxdepth 1 -exec rm -rf {} + && tar -xzf /bundle/uploads.tar.gz -C /restore && mkdir -p /restore/images && chown -R "$YASNO_API_UID:$YASNO_API_GID" /restore && chmod -R u+rwX,go+rX /restore'

log "Starting API and Caddy"
compose up -d api caddy >/dev/null
wait_for_service_health "api" 180

PUBLIC_API_HOST="$(extract_public_host)"

printf '\nImport completed.\n'
printf 'Target directory: %s\n' "${TARGET_DIR}"
printf 'Bundle source:    %s\n' "${BUNDLE_DIR}"
printf '\nRecommended verification commands:\n'
printf '  docker compose --env-file %s -f %s ps\n' "${ENV_FILE}" "${COMPOSE_FILE}"
printf '  curl -I https://%s/health\n' "${PUBLIC_API_HOST}"
printf '  curl https://%s/health\n' "${PUBLIC_API_HOST}"
printf '  docker volume inspect %s\n' "${UPLOADS_VOLUME_NAME}"
