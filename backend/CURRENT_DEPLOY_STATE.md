# Current Deploy State

## Snapshot

- Date: 2026-04-30
- Host: `31.207.45.134`
- SSH user: `deploy`
- Project path: `/opt/yasno/backend`
- Runtime path exists and is owned by `deploy`.

## Server Load

- RAM: about `890MiB` total, no swap.
- Disk: root filesystem about `39G`, `37%` used after deploy checks.
- Load average after deploy check: low, about `0.04 0.09 0.06`.
- Available memory after stack start: about `320MiB`.
- Risk: the VPS is too small for Gradle/Docker builds; backend images must be built off-server.

## Containers

- `yasno-server-postgres`: running and healthy, `5432/tcp` is internal to Docker only.
- `yasno-server-api`: running and healthy, `8080/tcp` is internal to Docker only.
- `yasno-server-nginx`: running and publishing public `80/tcp`.
- Existing unrelated services:
  - `amnezia-xray` occupies public `443/tcp`.
  - `amnezia-awg` and `amnezia-awg2` publish UDP ports.

Container memory during the check:

- `yasno-server-api`: about `136MiB` of `384MiB` limit.
- `yasno-server-postgres`: about `39MiB` of `192MiB` limit.
- `yasno-server-nginx`: about `9MiB` of `64MiB` limit.

## Files Present

- `/opt/yasno/backend/.env.server` exists and must remain secret.
- `/opt/yasno/backend/backups/initial/postgres.dump` exists.
- `/opt/yasno/backend/backups/initial/uploads.tar.gz` exists.
- `/opt/yasno/backend/backups/20260430-005059` exists as the first server backup.
- `/opt/yasno/backend/backups/20260430-105402` exists as the pre-deploy backup made by `scripts/deploy.sh`.
- `/opt/yasno/api-image.tar` was transferred and loaded as Docker image `yasno-api:server`.

## What Happened

- The earlier deploy timed out while trying to build/start the backend on a weak VPS.
- No stuck Gradle, Java/Ktor, Docker build, Docker Compose, apt or certbot process was found during recovery audit.
- The deployment process was changed to a lightweight flow:
  - build `yasno-api:server` locally;
  - transfer `api-image.tar` to the VPS;
  - run `docker load`;
  - start `postgres`, `api` and `nginx` with `--no-build`.

## Current Checks

- `curl http://127.0.0.1/health` returns `{"status":"ok","version":"0.1.0"}`.
- `curl http://31.207.45.134/health` returns `{"status":"ok","version":"0.1.0"}`.
- External check from the workstation to `http://31.207.45.134/health` returns HTTP `200`.
- Invalid auth smoke request to `POST /api/v1/auth/login` reaches backend and returns HTTP `401`, not edge `502/530`.
- Public TCP ports:
  - `80`: open for Nginx.
  - `443`: open by `amnezia-xray`, not touched.
  - `8080`: closed externally.
  - `5432`: closed externally.

## Database Snapshot

- Database size: about `9543 kB`.
- Row counts:
  - `users`: `3`
  - `snos`: `2`
  - `events`: `2`
  - `posts`: `4`
  - `uploaded_images`: `0`
- Largest tables are still tiny: `chats`, `refresh_tokens`, `events`, `users`, `feed_items`.

## Uploads

- Docker volume `yasno_server_uploads` is mounted into API at `/app/uploads`.
- The volume contains migrated files under `/uploads/images`.
- Static upload GET works through Nginx, for example `/uploads/images/64d9cced-2d02-473f-b2be-18ff13967a02.jpg` returned HTTP `200`.
- API restart did not remove the uploads volume.

## Open Risks

- Public HTTPS is blocked until a separate decision is made for port `443`, Cloudflare proxy/tunnel, or another TLS route.
- Android debug is temporarily pointed to `http://31.207.45.134/` for VPS smoke testing.
- Android staging/release are guarded to use `https://api.yasno.ru/` instead of inheriting the temporary HTTP IP.
- VPS has no swap and very limited memory.
- Backend now uses Flyway in code; the existing VPS database still needs a documented one-time baseline rollout before the old auto-schema-sync risk is closed in production.
- Nginx returns short `502` windows while API is restarting; this is expected without zero-downtime deployment.
