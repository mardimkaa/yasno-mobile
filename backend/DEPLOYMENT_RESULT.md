# Deployment Result

## What Was Done

- Recovered the VPS after the previous hanging deploy without killing unrelated services.
- Confirmed that the server is weak: about `890MiB` RAM, no swap, low disk pressure.
- Converted server deployment to prebuilt-image mode so Gradle/Docker build is not performed on the VPS.
- Built `yasno-api:server` locally and transferred it to `/opt/yasno/api-image.tar`.
- Loaded the image on the VPS with `docker load`.
- Started production stack from `/opt/yasno/backend`:
  - `yasno-server-postgres`
  - `yasno-server-api`
  - `yasno-server-nginx`
- Kept PostgreSQL and backend private to the Docker network.
- Published only Nginx on public port `80`.
- Left `443` untouched because it is occupied by `amnezia-xray`.
- Verified DB restore, row counts, Docker health, public HTTP health and upload file serving.
- Switched local Android debug configuration to `http://31.207.45.134/` for smoke testing.
- Guarded staging/release build config so that temporary HTTP/IP debug URLs resolve back to `https://api.yasno.ru/`.

## Commands Executed

Local workstation:

```powershell
docker compose --env-file backend\.env.server.test -f backend\docker-compose.server.yml config
docker build -t yasno-api:server backend
docker save -o <temp>\yasno-api-server.tar yasno-api:server
scp <temp>\yasno-api-server.tar deploy@31.207.45.134:/opt/yasno/api-image.tar
scp <temp>\yasno-backend-src.tar.gz deploy@31.207.45.134:/opt/yasno/yasno-backend-src.tar.gz
Invoke-WebRequest http://31.207.45.134/health
Invoke-WebRequest http://31.207.45.134/api/v1/auth/login
Test-NetConnection 31.207.45.134 -Port 80
Test-NetConnection 31.207.45.134 -Port 8080
Test-NetConnection 31.207.45.134 -Port 5432
```

VPS as `deploy`:

```bash
uptime
free -h
df -h / /opt/yasno
docker ps
docker stats --no-stream
docker image inspect yasno-api:server
cd /opt/yasno/backend
docker compose --env-file .env.server -f docker-compose.server.yml config
./scripts/deploy.sh
docker compose --env-file .env.server -f docker-compose.server.yml ps
docker logs --tail=120 yasno-server-api
docker logs --tail=120 yasno-server-postgres
docker logs --tail=120 yasno-server-nginx
curl http://127.0.0.1/health
curl http://31.207.45.134/health
docker compose --env-file .env.server -f docker-compose.server.yml restart api
```

## Files Changed

- `backend/docker-compose.server.yml`
- `backend/nginx/yasno-api.conf.example`
- `backend/scripts/deploy.sh`
- `backend/.env.example`
- `backend/DEPLOYMENT.md`
- `backend/CURRENT_DEPLOY_STATE.md`
- `backend/DEPLOYMENT_RESULT.md`
- `backend/PERFORMANCE_PLAN.md`
- `PROBLEM.md`
- `app/build.gradle.kts`
- `local.properties`

## Required Server Environment

`/opt/yasno/backend/.env.server` must exist and must not be committed.

Required variables:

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
- `UPLOADS_DIR`
- `MAIL_DELIVERY_MODE`
- `MAIL_FROM_EMAIL`
- `SMTP_HOST`
- `SMTP_USERNAME`
- `SMTP_PASSWORD`

Optional variables:

- `SMTP_PORT`
- `SMTP_STARTTLS`
- `ANDROID_ASSET_LINKS_PACKAGE`
- `ANDROID_ASSET_LINKS_SHA256`

## Verification Results

- `docker compose ps`: `postgres` healthy, `api` healthy, `nginx` running.
- `http://127.0.0.1/health`: HTTP `200`, body `{"status":"ok","version":"0.1.0"}`.
- `http://31.207.45.134/health`: HTTP `200`, body `{"status":"ok","version":"0.1.0"}`.
- `POST http://31.207.45.134/api/v1/auth/login` with invalid credentials: HTTP `401`, backend reached successfully.
- Public TCP `80`: open.
- Public TCP `8080`: closed.
- Public TCP `5432`: closed.
- Public TCP `443`: open by existing `amnezia-xray`, not by ЯСНО stack.
- Upload file GET through Nginx returned HTTP `200`.
- Upload file responses include `Cache-Control: public, max-age=86400`.
- Android `generateDebugBuildConfig`: debug `API_BASE_URL` is `http://31.207.45.134/`.
- Android `generateStagingBuildConfig`: staging `API_BASE_URL` is `https://api.yasno.ru/`.
- Android `assembleDebug`: passed.

Database snapshot:

- DB size: about `9543 kB`.
- `users`: `3`
- `snos`: `2`
- `events`: `2`
- `posts`: `4`
- `uploaded_images`: `0`

## How To Update Backend

Build and save the image off-server:

```powershell
docker build -t yasno-api:server backend
docker save -o api-image.tar yasno-api:server
scp api-image.tar deploy@31.207.45.134:/opt/yasno/api-image.tar
```

On the VPS:

```bash
cd /opt/yasno/backend
docker load -i /opt/yasno/api-image.tar
./scripts/deploy.sh
```

Do not run Gradle build on the VPS.

## How To Restore Backup

```bash
cd /opt/yasno/backend
./scripts/restore-db.sh <postgres.dump> [uploads.tar.gz]
```

Before restore, create a current backup:

```bash
./scripts/backup-db.sh
```

## Remaining Problems

- HTTPS is not active for the ЯСНО API because port `443` is occupied by `amnezia-xray`.
- DNS/domain cutover is not completed in this phase.
- Android should not be switched to production HTTP; debug can use HTTP only with explicit network-security decision.
- Backend code now uses Flyway migrations; production rollout must include DB backup, schema review and one-time Flyway baseline for the existing non-empty database.
- Password reset email delivery must be configured for production; logging reset links is unsafe outside dev.
- Weak VPS has no swap; heavy jobs, image builds and parallel Gradle tasks must remain off-server.
