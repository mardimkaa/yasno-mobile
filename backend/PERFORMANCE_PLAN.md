# Performance Plan

## Implemented In This Phase

- Server deploy changed to prebuilt Docker image flow to avoid Gradle builds on the VPS.
- Backend is exposed only through Nginx on port `80`; internal backend `8080` and PostgreSQL `5432` are not public.
- PostgreSQL server compose gets conservative defaults for a small VPS:
  - `max_connections=30`
  - `shared_buffers=64MB`
  - `work_mem=2MB`
  - `maintenance_work_mem=32MB`
- API JVM gets bounded heap defaults through `JAVA_TOOL_OPTIONS`.
- Uploads remain in a persistent Docker volume.
- Nginx gzip is enabled for JSON/text responses.
- Nginx adds `Cache-Control: public, max-age=86400` for `/uploads/**`.

## Observed Baseline

- VPS RAM: about `890MiB`, no swap.
- Available memory after stack start: about `320MiB`.
- Runtime memory:
  - API: about `136MiB` of `384MiB` limit.
  - PostgreSQL: about `39MiB` of `192MiB` limit.
  - Nginx: about `9MiB` of `64MiB` limit.
- DB size: about `9543 kB`.
- Row counts:
  - `users`: `3`
  - `snos`: `2`
  - `events`: `2`
  - `posts`: `4`
  - `uploaded_images`: `0`
- Public checks:
  - `80` open through Nginx.
  - `8080` closed externally.
  - `5432` closed externally.
  - `443` is occupied by `amnezia-xray`.

## Backend Follow-Up

- Make `/health` DB-aware or add `/health/db` so deployment checks confirm PostgreSQL connectivity, not only Ktor liveness.
- Review endpoints that return lists and enforce bounded pagination for feed, events, SNO, notifications, comments and users.
- Add rate limiting for login, register, upload and search at Nginx or backend level.
- Keep improving cache headers for `/uploads/**`, ideally with immutable filenames or content-hash based URLs.
- Reduce production startup schema noise by moving from Exposed auto-schema sync to versioned migrations.

## PostgreSQL Follow-Up

- Capture table sizes and row counts after production start.
- Check indexes for fields used by filters and joins: `user_id`, `sno_id`, `event_id`, `post_id`, `created_at`.
- Add indexes only after matching them to repository queries.
- Watch logs for slow checkpoints, autovacuum delays and connection pressure.

## Android Follow-Up

- Debug is temporarily pointed to the VPS HTTP endpoint `http://31.207.45.134/` for smoke testing.
- Staging/release build config is guarded so temporary HTTP/IP debug endpoints fall back to `https://api.yasno.ru/`.
- Keep production base URL explicit and separate from LAN/debug URLs.
- Avoid loading unbounded lists; introduce pagination by screen starting with feed and events.
- Use preview image URLs in lists and full images only on detail screens.
- Verify image upload path compresses/resizes before upload and checks final file size.
- Avoid duplicate network calls on recomposition by keeping fetch orchestration in ViewModel/use cases.

## Future Infrastructure

- Move media to object storage or CDN when uploads grow.
- Add Cloudflare Tunnel or a dedicated HTTPS plan if port `443` remains occupied.
- Consider a VPS with more RAM or swap before enabling heavier background jobs.
