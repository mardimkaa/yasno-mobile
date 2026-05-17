# YASNO Backend VPS Deployment

## What this deployment uses

- `docker-compose.server.yml` for `postgres` + `api` + `nginx`
- Docker `nginx` as the only public reverse proxy
- Docker volume `yasno_server_pgdata` for PostgreSQL
- Docker volume `yasno_server_uploads` for `/app/uploads`

Backend port `8080` is exposed only inside the Docker network. PostgreSQL is not published at all. The VPS is memory constrained, so the server must use a prebuilt `yasno-api:server` image instead of running Gradle builds.

## Required server prerequisites

- Ubuntu/Debian-like VPS with Docker Engine and Compose plugin
- DNS `api.<your-domain>` pointed to the VPS public IP when HTTPS/domain cutover is ready
- SSH access for the deploy user
- writable target directory, for example `/opt/yasno/backend`

## Files to prepare on the server

From the repository backend directory:

1. copy `backend/.env.server.example` to `backend/.env.server`
2. fill these variables with real values:
   - `POSTGRES_DB`
   - `POSTGRES_USER`
   - `POSTGRES_PASSWORD`
   - `DATABASE_URL`
   - `DATABASE_USER`
   - `DATABASE_PASSWORD`
   - `JWT_SECRET`
   - `GOOGLE_CLIENT_IDS`
   - `PUBLIC_API_HOST`
   - `RESET_PASSWORD_BASE_URL`
   - `CORS_ALLOWED_HOSTS`
   - `MAIL_FROM_EMAIL`
   - `SMTP_HOST`
   - `SMTP_USERNAME`
   - `SMTP_PASSWORD`
3. set `MAIL_DELIVERY_MODE=smtp`; logging delivery is local/dev-only
4. set `GOOGLE_CLIENT_IDS` to the comma-separated Android/web OAuth client IDs accepted by Google auth
5. leave `DATABASE_BASELINE_ON_MIGRATE=false` for empty databases; set it to `true` only for the first startup against an existing restored DB without `flyway_schema_history`, after taking a backup and reviewing the schema
6. make scripts executable:

```bash
chmod +x scripts/*.sh
```

## First migration from the local environment

The first VPS population should use a fresh bundle exported from the local backend.

Create the bundle locally:

```powershell
powershell -ExecutionPolicy Bypass -File backend\scripts\Export-YasnoBackendBundle.ps1
```

Copy the resulting archive from `backend/.migration-export/` to the server and extract it under `/opt/yasno/backend/`.

Then restore the snapshot on the VPS:

```bash
bash scripts/restore-db.sh backups/<timestamp>/postgres.dump backups/<timestamp>/uploads.tar.gz
```

## First start

From `backend/` on the server:

```bash
cp .env.server.example .env.server
docker compose --env-file .env.server -f docker-compose.server.yml config
docker load -i /opt/yasno/api-image.tar
docker compose --env-file .env.server -f docker-compose.server.yml up -d --no-build postgres api nginx
curl http://127.0.0.1/health
curl -i -X POST http://127.0.0.1/api/v1/auth/google -H "Content-Type: application/json" -d '{"id_token":"invalid"}'
```

The dummy Google request must return an auth/config error, not `501`. Do not send real Google ID tokens to the public HTTP IP; use HTTPS or a trusted tunnel for full E2E.

If this is the first start against an existing non-empty database that predates Flyway, set `DATABASE_BASELINE_ON_MIGRATE=true` only for this startup. After the API starts and `flyway_schema_history` exists, change it back to `false` and restart the API.

## Nginx reverse proxy

The compose file runs `nginx:1.27-alpine` and mounts `backend/nginx/yasno-api.conf.example`.

Validate it on the VPS:

```bash
docker compose --env-file .env.server -f docker-compose.server.yml exec nginx nginx -t
```

Only port `80` is published by this compose file. Port `443` must be added only when no other service occupies it.

Current VPS note: on `31.207.45.134`, port `443` is occupied by `amnezia-xray`. Do not change it as part of the normal ЯСНО deploy flow.

## Update backend

Build the image off-server and transfer it first:

```powershell
docker build -t yasno-api:server backend
docker save -o api-image.tar yasno-api:server
scp api-image.tar deploy@31.207.45.134:/opt/yasno/api-image.tar
```

Then from `backend/` on the server:

```bash
docker load -i /opt/yasno/api-image.tar
bash scripts/deploy.sh
```

What it does:

1. creates a timestamped backup under `backend/backups/`
2. validates compose config
3. verifies that `yasno-api:server` already exists
4. pulls only lightweight base images for `postgres` and `nginx`
5. restarts `postgres` and `api`
6. checks `http://127.0.0.1/health`

## Backup

Create DB + uploads backup:

```bash
bash scripts/backup-db.sh
```

Artifacts are created under `backend/backups/<timestamp>/`:

- `postgres.dump`
- `uploads.tar.gz`
- `manifest.txt`

## Restore

Restore database only:

```bash
bash scripts/restore-db.sh backend/backups/<timestamp>/postgres.dump
```

Restore database and uploads:

```bash
bash scripts/restore-db.sh backend/backups/<timestamp>/postgres.dump backend/backups/<timestamp>/uploads.tar.gz
```

## Validation after deploy

```bash
docker compose --env-file .env.server -f docker-compose.server.yml ps
curl http://127.0.0.1/health
curl http://31.207.45.134/health
curl -i -X POST http://31.207.45.134/api/v1/auth/google -H "Content-Type: application/json" -d '{"id_token":"invalid"}'
docker volume inspect yasno_server_uploads
```

When DNS/TLS is ready, replace the public IP check with:

```bash
curl https://api.yasno.ru/health
```

Read-only database sanity check for SNO/event-count issues:

```bash
docker compose --env-file .env.server -f docker-compose.server.yml exec api sh -lc 'printf "DATABASE_URL=%s\n" "$DATABASE_URL"'
docker compose --env-file .env.server -f docker-compose.server.yml exec postgres \
  psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -c "select current_database(), current_user;"
docker compose --env-file .env.server -f docker-compose.server.yml exec postgres \
  psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -c "select sno_id, count(*) as raw_events, count(*) filter (where approval_status = 'APPROVED' and visibility = 'VISIBLE' and deleted_at is null) as visible_approved_events from events group by sno_id order by sno_id;"
```

## Important operational rules

- do not expose `5432` publicly
- do not publish backend `8080` outside the Docker network
- keep JWT and DB secrets only in `.env.server`
- back up DB and uploads before restore or any invasive migration
- do not run Gradle builds on the weak VPS; build the image locally and transfer it as `api-image.tar`
