# Docker Server Migration

## 1. What needs to be done

Move the current local YASNO backend runtime from the Windows Docker Desktop setup to a separate Linux server with a reproducible export/import flow.

The migration kit in this directory is built for:

- source host: current local Docker stack from `backend/docker-compose.yml`;
- target host: Linux server with Docker Engine + Compose plugin;
- public ingress: direct DNS + Caddy on `80/443`;
- transferred state: PostgreSQL data and uploaded files only;
- secret handling: template-only, with manual secure fill on the target server.

## 2. What is present in this project now

### Backend location and images

- Backend source lives in `backend/`.
- Main runtime image is built from `backend/Dockerfile`.
- Fast local dev image is built from `backend/Dockerfile.dev`.

### Compose files and services

- `backend/docker-compose.yml`: local default stack with `postgres` + `api`.
- `backend/docker-compose.dev.yml`: dev shortcut using `Dockerfile.dev`.
- `backend/docker-compose.public.yml`: direct public stack with `postgres` + `api` + `caddy`.
- `backend/docker-compose.tunnel.yml`: Cloudflare quick tunnel overlay.
- `backend/docker-compose.named-tunnel.yml`: Cloudflare named tunnel overlay.
- `backend/docker-compose.server.yml`: new target-server runtime file for restored deployment.

Current project services discovered in compose files:

- `postgres` via `postgres:16-alpine`
- `api` via `backend-api:latest`
- `caddy` via `caddy:2-alpine`
- `quick-tunnel` via `cloudflare/cloudflared:latest`
- `named-tunnel` via `cloudflare/cloudflared:latest`

Not used in this backend:

- Redis
- MinIO
- Nginx

### Persistent state and volumes

Local runtime stores persistent data in Docker volumes:

- `backend_pgdata`: PostgreSQL data directory
- `backend_uploads`: uploaded files under `/app/uploads`

Target server runtime uses named volumes from `docker-compose.server.yml`:

- `yasno_server_pgdata`
- `yasno_server_uploads`
- `yasno_server_caddy_data`
- `yasno_server_caddy_config`

### Environment and secrets

Existing env templates:

- `backend/.env.example`
- `backend/.env.public.example`

New target template:

- `backend/.env.server.example`

Runtime env variables used by the backend code:

- `DATABASE_URL`
- `DATABASE_USER`
- `DATABASE_PASSWORD`
- `JWT_SECRET`
- `PUBLIC_API_HOST`
- `RESET_PASSWORD_BASE_URL`
- `CORS_ALLOWED_HOSTS`
- `UPLOADS_DIR`
- `ANDROID_ASSETLINKS_RELEASE_PACKAGE`
- `ANDROID_ASSETLINKS_RELEASE_SHA256`
- `ANDROID_ASSETLINKS_DEBUG_PACKAGE`
- `ANDROID_ASSETLINKS_DEBUG_SHA256`
- `MAIL_DELIVERY_MODE`
- `MAIL_FROM_EMAIL`
- `SMTP_HOST`
- `SMTP_PORT`
- `SMTP_USERNAME`
- `SMTP_PASSWORD`
- `SMTP_STARTTLS`

Secrets that must not be exported in plaintext from local `.env`:

- `JWT_SECRET`
- `DATABASE_PASSWORD`
- `POSTGRES_PASSWORD`
- `SMTP_PASSWORD`
- Cloudflare tunnel tokens
- any future TLS, keystore or mail credentials

### Database bootstrapping and migrations

The backend uses Flyway SQL migrations as the runtime source of truth.

Database initialization now depends on:

- `backend/src/main/resources/db/migration`
  Versioned Flyway migrations. `V1__current_schema.sql` represents the current effective schema.
- `backend/src/main/resources/db/dev_seed.sql`
  Optional manual local-development seed data. It is not mounted into Docker and must not be applied to production.
- `backend/src/main/kotlin/ru/yasno/api/config/DatabaseConfig.kt`
  At application startup, Flyway runs pending migrations before Exposed connects.

Implication for migration:

- the target server must restore a logical PostgreSQL dump from the live source database;
- `init.sql` is intentionally not mounted in Docker compose files;
- an existing non-empty target database without `flyway_schema_history` requires a one-time startup with `DATABASE_BASELINE_ON_MIGRATE=true` after backup and schema review;
- after the baseline startup succeeds, return `DATABASE_BASELINE_ON_MIGRATE=false` so future schema changes must be explicit versioned migrations.

### Ports and connectivity

Local default stack publishes:

- PostgreSQL: `5432:5432`
- API: `8080:8080`

Direct public stack via Caddy publishes:

- `80:80`
- `443:443`

`backend/Caddyfile` reverse-proxies traffic to `api:8080` and uses `PUBLIC_API_HOST` for the site host.

## 3. Files added for this migration kit

- `backend/DOCKER_SERVER_MIGRATION.md`
- `backend/docker-compose.server.yml`
- `backend/.env.server.example`
- `backend/scripts/Export-YasnoBackendBundle.ps1`
- `backend/scripts/import-yasno-backend-bundle.sh`

## 4. Bundle contents

`Export-YasnoBackendBundle.ps1` creates a timestamped bundle under `backend/.migration-export/`.

Expected bundle layout:

- `api-image.tar`
- `postgres.dump`
- `uploads.tar.gz`
- `manifest.json`
- `SHA256SUMS.txt`
- `docker-compose.server.yml`
- `Caddyfile`
- `.env.server.example`
- `import-yasno-backend-bundle.sh`
- `DOCKER_SERVER_MIGRATION.md`

### Exported artifacts

- current Docker image `backend-api:latest`
- logical PostgreSQL dump created from live `yasno-postgres`
- archive of the current uploads volume `backend_uploads`
- target runtime files and offline documentation
- redacted metadata about source image, containers and included artifacts

### Not exported

- `backend/.env`
- any secret values from local `.env`
- Cloudflare quick or named tunnel runtime state
- Windows firewall rules, `portproxy`, Android local debug settings
- raw `backend_pgdata` volume copy

## 5. Source host prerequisites

Before export on the current local machine:

- Docker Desktop must be running.
- Containers `yasno-api` and `yasno-postgres` must be up.
- Docker image `backend-api:latest` must exist locally.
- Docker volume `backend_uploads` must exist locally.
- there must be enough free disk space for image tar, database dump and uploads archive.

Quick checks:

```powershell
docker compose -f backend\docker-compose.yml ps -a
docker image inspect backend-api:latest
docker volume inspect backend_uploads
```

## 6. Target server prerequisites

The target host is assumed to be a Linux server with:

- Docker Engine installed
- Docker Compose plugin available as `docker compose`
- public DNS already pointed to the server for `PUBLIC_API_HOST`
- inbound firewall rules open for `80/tcp` and `443/tcp`
- outbound access available so Caddy can obtain ACME certificates
- enough disk space for restored database, uploads and Docker image

Recommended target directory:

```bash
/opt/yasno-backend
```

## 7. Export procedure on the local Windows host

From the repository root:

```powershell
powershell -File backend\scripts\Export-YasnoBackendBundle.ps1
```

What the script does:

1. verifies that `yasno-api` and `yasno-postgres` are running;
2. verifies `backend-api:latest` image and `backend_uploads` volume;
3. saves `backend-api:latest` into `api-image.tar`;
4. creates a PostgreSQL custom dump with `pg_dump -Fc` inside `yasno-postgres`;
5. archives `backend_uploads` with a helper `alpine` container;
6. copies target server files and this runbook into the bundle;
7. writes `manifest.json`;
8. writes `SHA256SUMS.txt`;
9. if `tar` is available on the source host, also packs `<bundle>.tar.gz`.

Result:

- directory: `backend/.migration-export/<bundle-name>/`
- optional archive: `backend/.migration-export/<bundle-name>.tar.gz`

## 8. Prepare the target `.env.server`

On the target server, copy the template and fill it manually:

```bash
cp /opt/yasno-backend/.env.server.example /opt/yasno-backend/.env.server
```

Rules:

- set real secrets from secure storage;
- keep `DATABASE_USER` / `DATABASE_PASSWORD` aligned with the Postgres credentials;
- keep `DATABASE_URL` pointing to `jdbc:postgresql://postgres:5432/<db>`;
- set `MAIL_DELIVERY_MODE=smtp` and fill SMTP credentials before starting the server stack;
- do not reuse local tunnel tokens here, because this server stack is direct Caddy mode.

Minimum required values:

- `POSTGRES_DB`
- `POSTGRES_USER`
- `POSTGRES_PASSWORD`
- `DATABASE_URL`
- `DATABASE_USER`
- `DATABASE_PASSWORD`
- `JWT_SECRET`
- `PUBLIC_API_HOST`
- `RESET_PASSWORD_BASE_URL`
- `CORS_ALLOWED_HOSTS`

## 9. Import and start on the Linux target server

Copy either the extracted bundle directory or the `.tar.gz` archive to the target server.

Run:

```bash
bash import-yasno-backend-bundle.sh <bundle-or-dir> /opt/yasno-backend
```

What the import script does:

1. unpacks the bundle if needed;
2. verifies required bundle files;
3. validates `SHA256SUMS.txt`;
4. installs runtime files into `/opt/yasno-backend`;
5. requires a completed `/opt/yasno-backend/.env.server`;
6. validates the server compose config;
7. loads `api-image.tar` into Docker;
8. stops `api` and `caddy` if they already exist in the target stack;
9. starts only `postgres`;
10. waits for PostgreSQL health;
11. restores `postgres.dump` with:

```text
pg_restore --clean --if-exists --no-owner --no-privileges
```

12. restores uploads into `yasno_server_uploads`;
13. starts `api` and `caddy`;
14. waits for API health;
15. prints final verification commands.

## 10. DNS, firewall and Caddy prerequisites

This migration kit assumes direct public ingress, not Cloudflare tunnel mode.

Before final cutover:

- `PUBLIC_API_HOST` must resolve to the target server IP;
- inbound `80/tcp` and `443/tcp` must be open in the server firewall and any cloud firewall/security group;
- if there is a reverse proxy or load balancer in front, it must forward `80/443` to this server;
- no other service on the target host should already occupy `80` or `443`.

Typical checks on the target host:

```bash
ss -ltnp | grep -E ':80|:443'
curl -I http://127.0.0.1
docker compose --env-file /opt/yasno-backend/.env.server -f /opt/yasno-backend/docker-compose.server.yml ps
```

Public checks after startup:

```bash
curl -I https://<PUBLIC_API_HOST>/health
curl https://<PUBLIC_API_HOST>/health
```

## 11. Health checks after import

Minimum health checks:

- `docker compose ... ps` shows running `postgres`, `api` and `caddy`
- API health responds at `https://<PUBLIC_API_HOST>/health`
- authenticated DB-backed endpoint works
- at least one existing uploaded file opens under `/uploads/...`
- uploaded file still exists after `docker compose restart api`

Recommended commands:

```bash
docker compose --env-file /opt/yasno-backend/.env.server -f /opt/yasno-backend/docker-compose.server.yml ps
curl https://<PUBLIC_API_HOST>/health
docker volume inspect yasno_server_uploads
```

## 12. Rollback strategy

This process is intentionally conservative.

Rollback approach:

1. keep the source local stack running and untouched until the target server passes health checks;
2. keep the generated bundle and manifest;
3. if target import fails before cutover, stop the target stack and fix the issue without touching the source;
4. if DNS has already been switched and the target fails, point DNS back to the previous live host or keep clients on the old host until the target is fixed;
5. if a repeat import is needed on the target, create a fresh target backup first because the import script performs a clean logical restore and clears the target uploads volume.

The source machine remains the safest rollback point because the migration kit does not destroy local source data.

## 13. Why this solution is correct for the current project

- It matches the actual backend architecture in this repo: `postgres + api`, with optional `caddy` for direct public deployment.
- It preserves only real persistent state: PostgreSQL data and uploaded files.
- It avoids leaking secrets from `backend/.env`.
- It does not change Android contracts, backend routes or compose files used by current local dev/tunnel flows.
- It uses logical PostgreSQL restore instead of raw Docker volume copy, which is more portable between Windows Docker Desktop and a Linux server.
- It keeps target startup aligned with existing runtime expectations from `DatabaseConfig.kt`, `UploadRoutes.kt`, `Routing.kt`, `EmailService.kt` and `Caddyfile`.

## 14. Known limitations

- There is no zero-downtime replication or delta sync. This is a snapshot migration.
- If local data changes after export, a new bundle must be created.
- The target stack does not include quick tunnel or named tunnel containers.
- SMTP is required for the server stack; password reset links must not be delivered through logging mode outside local dev.
- `init.sql` is not mounted on any Docker stack; first boot on an empty database depends on Flyway migrations, while existing restored databases require the documented one-time Flyway baseline flag.
- This kit assumes a single server deployment and fixed Docker volume names on the target host.
