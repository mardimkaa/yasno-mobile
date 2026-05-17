# Полный аудит проекта ЯСНО

Дата аудита: 2026-05-12, локальный контекст `D:\SSS-main-V2`.

Документ фиксирует фактическое состояние проекта по исходникам и конфигурации. Целевая архитектура из `architecture/skeleton` рассматривается только как reference-only материал и не считается текущим runtime.

## Executive Summary

ЯСНО - монорепозиторий Android-приложения и Kotlin/Ktor backend для студенческих научных обществ: СНО, мероприятий, заявок, профилей, уведомлений, social/wall/feed сценариев и text-only чатов.

Текущий runtime разделен на два активных контура:

- Android-приложение: единственный подключенный Gradle-модуль `:app`.
- Backend: отдельный Gradle-проект в `backend`, запускаемый локально, через Docker Compose или как заранее собранный Docker image на VPS.

Ключевое состояние:

- Android stack современный и согласованный: AGP 8.7.3, Kotlin 2.1.0, JVM 17, Compose BOM 2024.12.01, minSdk 24, compile/targetSdk 35.
- Backend stack: Kotlin 2.1.0, Ktor 3.0.3, Netty, PostgreSQL 16, Exposed, Flyway, HikariCP, JWT, WebSockets.
- Сетевое взаимодействие Android направлено на `BuildConfig.API_BASE_URL`; debug может использовать локальный HTTP, staging/release принудительно уходят на публичный HTTPS host `https://api.yasno.ru/`.
- База Android: Room schema version 13, экспорт схем включен.
- База backend: PostgreSQL, миграции Flyway `V1`-`V3`, `cleanDisabled=true`, `validateOnMigrate=true`.
- CI/CD включает Android unit/lint/static checks, backend test/build, Docker compose validation/image build, OWASP Dependency-Check и Gitleaks.

Главный operational риск: в текущей рабочей копии `git status` показывает добавленные `.ssh`-файлы, включая приватный ключ `D:\SSS-main-V2\.ssh\yasno_codex_deploy`. Содержимое ключей не инспектировалось, но сам факт попадания `.ssh`-артефактов в индекс/рабочую копию рядом с проектом является критическим security issue и должен быть устранен до любых коммитов или публикации репозитория.

## Архитектура Репозитория

### Активные части

- `app/` - Android runtime, единственный активный модуль в root `settings.gradle.kts`.
- `backend/` - отдельный backend Gradle-проект `yasno-api`.
- `gradle/libs.versions.toml` - основной Android version catalog.
- `backend/gradle/libs.versions.toml` - backend version catalog.
- `.github/workflows/` - CI workflows.
- `fastlane/` - Android release automation.
- `ci/` - detekt, build/security guides, smoke checklist.
- `data_model/` - DDL, ERD, JSON schemas, PII/security matrix.
- `docs/product/` - product/business documentation.
- `migration/` - legacy Firestore/PostgreSQL migration tooling.
- `security/` - отдельный security sweep.

### Reference-only часть

`architecture/skeleton` содержит target-модульную структуру feature/core модулей. Она не подключена в root `settings.gradle.kts`, не участвует в сборке и не должна использоваться как источник истины для текущего поведения без сверки с runtime-кодом.

### Gradle graph

Root project:

- `rootProject.name = "yasno-android"`.
- Подключен только `include(":app")`.
- Feature/core modules в `settings.gradle.kts` закомментированы.

Backend project:

- `rootProject.name = "yasno-api"`.
- Изолированная Gradle-конфигурация внутри `backend`.

## Android Audit

### Platform and build

Фактические версии из `gradle/libs.versions.toml` и `app/build.gradle.kts`:

| Компонент | Версия / состояние |
|---|---|
| Android Gradle Plugin | 8.7.3 |
| Kotlin | 2.1.0 |
| KSP | 2.1.0-1.0.29 |
| JVM target | 17 |
| minSdk | 24 |
| targetSdk | 35 |
| compileSdk | 35 |
| Compose BOM | 2024.12.01 |
| App version | `versionCode = 1`, `versionName = "0.1.0"` |
| Namespace / applicationId | `ru.yasno.app` |

Build types:

- `debug`: debuggable, no minify, `applicationIdSuffix = ".debug"`, local/debug API URL allowed.
- `staging`: based on debug, but `isDebuggable=false`, minify/shrink enabled, release-like signing required.
- `release`: minify/shrink enabled, release signing required.

Release-like builds are guarded by `checkReleaseLikeSigning`; staging/release must not fall back to debug signing.

### UI and presentation

Android UI is Jetpack Compose-based:

- Screens live under `app/src/main/java/ru/yasno/app/ui/screen`.
- Navigation is centralized under `ui/navigation`.
- Shared UI primitives/components are under `ui/components`.
- Theme/design tokens are under `ui/theme`.
- ViewModels are used per screen/feature; Hilt provides dependencies.

Current runtime is package-layered rather than multi-module:

- `domain/*` - models, repository interfaces, use cases.
- `data/*` - repositories, remote/local/cache implementations.
- `ui/*` - screens, navigation, components.
- `auth/*`, `core/*`, `notifications/*`, `logging/*` - cross-cutting app features.

### Networking

Android network stack:

- Retrofit 2.11.0.
- OkHttp 4.12.0.
- Moshi 1.15.2.
- `NetworkModule` provides Moshi, OkHttp, Retrofit, `YasnoApi`, and `RefreshTokenApi`.
- OkHttp cache: 50 MB under `context.cacheDir/http_cache`.
- Timeouts: connect/read 30s, write 120s.
- Debug builds enable BODY-level HTTP logging.
- `AuthHeaderInterceptor` and `TokenRefreshAuthenticator` are installed for authenticated calls.

API base URL policy:

- Default: `https://api.yasno.ru/`.
- Debug can read `YASNO_API_BASE_URL` from environment/local properties.
- Staging/release sanitize local HTTP/private LAN values back to public HTTPS.

### Local storage

Room database:

- Database class: `YasnoDatabase`.
- Version: 13.
- `exportSchema = true`.
- Schema files exist under `app/schemas/ru.yasno.app.data.local.YasnoDatabase`.

Entities cover:

- Events, registrations, reminders.
- SNO cache and memberships.
- Notifications.
- Chat summaries/messages/attachments/read state/cursors.
- Profile/public profile cache.
- Posts, walls, comments, comments pages.
- Uploaded image cache.

Security/storage:

- SQLCipher dependency is present.
- `EncryptedTokenStorage` and AndroidX Security Crypto are present.
- DataStore dependency is present.
- WorkManager and Hilt Work are present for background work.

### Android manifest and permissions

Declared permissions:

- `INTERNET`.
- `ACCESS_NETWORK_STATE`.
- `POST_NOTIFICATIONS` for API 33+.

Hardware features:

- Camera and autofocus are optional, not required.

Application security/behavior:

- `allowBackup=false`.
- `fullBackupContent=false`.
- `dataExtractionRules` configured.
- Network security config configured.
- Single `MainActivity` with Compose navigation.
- Deep links: custom `yasno://` and HTTPS app links for `api.yasno.ru` and `yasno.ru`.
- Sentry auto-init disabled unless configured.
- WorkManager default initializer removed for Hilt-managed setup.

## Backend and Server Audit

### Backend build stack

Фактические версии из `backend/gradle/libs.versions.toml`:

| Компонент | Версия / состояние |
|---|---|
| Kotlin JVM | 2.1.0 |
| Ktor | 3.0.3 |
| Exposed | 0.57.0 |
| Flyway | 12.3.0 |
| PostgreSQL JDBC | 42.7.4 |
| HikariCP | 6.2.1 |
| Logback | 1.5.12 |
| bcrypt | 0.10.2 |
| Google API client | 2.9.0 |
| Google HTTP client Gson | 2.1.0 |
| Mail | `com.sun.mail:jakarta.mail:2.0.1` |

Application entrypoint:

- `mainClass = "ru.yasno.api.ApplicationKt"`.
- Runtime module installs database/migrations, serialization, WebSockets, security, status pages, CORS, call logging, caching, and routing.
- Ktor deployment defaults to host `0.0.0.0`, port `8080`.

### Backend runtime plugins

Installed capabilities:

- Content negotiation / Kotlinx JSON serialization.
- JWT authentication.
- Status pages / structured error handling.
- CORS.
- Call logging.
- Conditional headers / caching.
- WebSockets.
- Static file serving for uploads.

JWT behavior:

- Auth provider name: `auth-jwt`.
- Refresh tokens are rejected as access tokens by checking claim `type != "refresh"`.
- Principal subject is used as authenticated user id.
- Default role fallback is `student`.

### API capabilities

Registered route groups in runtime:

- `GET /health`.
- `GET /.well-known/assetlinks.json`.
- Static uploads under `/uploads`.
- Auth routes.
- User routes.
- Event routes.
- University routes.
- SNO routes.
- Upload routes.
- Notification routes.
- Social routes.
- Chat routes.

Functional areas present in code/tests/docs:

- Email/password auth.
- Google auth.
- VK auth.
- Password reset/change.
- Users and public profiles.
- Universities.
- Events, event applications, responsibles, categories, activity.
- SNO, memberships, owner/admin actions.
- Uploads/images.
- Notifications.
- Social posts, walls, feed, moderation.
- Text-only chat.

Note: `backend/API.md` still labels the framework as "Ktor 2.x", while the actual backend version catalog uses Ktor 3.0.3. The audit source of truth is the build file; the API document should be corrected separately.

### Database

Backend database stack:

- PostgreSQL.
- Exposed ORM.
- HikariCP pool.
- Flyway migrations from `classpath:db/migration`.

Runtime database settings:

- `DATABASE_URL`, `DATABASE_USER`, `DATABASE_PASSWORD` are used from environment first.
- `database.maxPoolSize` defaults to 10 in `application.yaml`.
- Hikari transaction isolation: `TRANSACTION_REPEATABLE_READ`.
- `autoCommit=false`.

Migration safety:

- `baselineOnMigrate` controlled by `DATABASE_BASELINE_ON_MIGRATE`.
- Invalid boolean values fail startup.
- `baselineVersion("1")`.
- `validateOnMigrate(true)`.
- `outOfOrder(false)`.
- `cleanDisabled(true)`.

Production-like password protection:

- Empty DB password is rejected.
- Dev-only passwords are rejected outside development mode.
- `DATABASE_PASSWORD` is required for production-like startup.

### Docker and deployment

Default Docker Compose (`backend/docker-compose.yml`):

- `postgres`: `postgres:16-alpine`, published on `5432:5432` for production-like local/default compose.
- `api`: built from `backend/Dockerfile`, published on `8080:8080`.
- Volumes: `pgdata`, `uploads`.
- Health checks for PostgreSQL and API.

Server Docker Compose (`backend/docker-compose.server.yml`):

- Compose project name: `yasno-server`.
- `postgres`: `postgres:16-alpine`, not publicly published, memory limited to 192 MB.
- `api`: prebuilt image `yasno-api:server`, exposes `8080` only inside Docker network, memory limited to 384 MB.
- `nginx`: `nginx:1.27-alpine`, publishes only `80:80`, proxies to API, memory limited to 64 MB.
- Named volumes: `yasno_server_pgdata`, `yasno_server_uploads`.
- Server mode expects real env file values for DB, JWT, Google OAuth, CORS, SMTP and asset links.

Dockerfile:

- Build stage: `gradle:8.11-jdk17`.
- Runtime stage: `eclipse-temurin:17-jre-alpine`.
- Runs as non-root `yasno` user.
- Exposes port 8080.
- Health check: `GET /health`.

Reverse proxy:

- `nginx/yasno-api.conf.example` handles `api.yasno.ru`, `/uploads/`, WebSocket upgrade headers, gzip and 16 MB client upload limit.
- `Caddyfile` exists with HTTPS-oriented headers and reverse proxy to `api:8080`, but deployment docs describe Docker nginx as the current public reverse proxy.

VPS deployment model:

- `backend/DEPLOYMENT.md` describes a weak VPS where Gradle builds should not run.
- API image is built off-server, transferred as `api-image.tar`, then loaded and deployed.
- PostgreSQL and API are internal behind nginx.
- Public HTTP check examples include `31.207.45.134`; HTTPS cutover should use `https://api.yasno.ru/health`.
- Port 443 is documented as occupied by another service on the referenced VPS and should not be changed during normal ЯСНО deployment.

## CI/CD and Tooling

### Gradle and quality tools

Root build applies:

- detekt 1.23.7.
- ktlint 12.1.2.
- Shared detekt/ktlint setup across subprojects.

Gradle properties:

- `org.gradle.jvmargs=-Xmx4096m -Dfile.encoding=UTF-8`.
- Gradle daemon, parallel execution and caching enabled.
- Configuration cache disabled because of Hilt/KSP/AGP compatibility note.
- AndroidX enabled.
- Non-transitive R classes enabled.

### GitHub Actions

Workflows present:

- `build-and-test.yml`.
- `pr-checks.yml`.
- `release.yml`.
- `e2e-tests.yml`.

Main CI checks include:

- Android `assembleDebug`.
- Android `testDebugUnitTest`.
- Android `lintDebug`.
- detekt.
- ktlint.
- Instrumented tests on API 28 and 34 in the full build workflow.
- Backend `test build`.
- Docker compose config validation.
- Backend Docker image build.
- OWASP Dependency-Check.
- Gitleaks.

### Fastlane

Fastlane lanes:

- `lint`.
- `test`.
- `build_debug`.
- `build_staging`.
- `build_release`.
- `deploy_play`.
- `bump_version`.
- `full_release`.

Risk: `build_staging` calls `assembleStagingRelease`, but the Android build defines a custom build type `staging`, whose standard task is typically `assembleStaging`. This lane should be verified and corrected separately if it fails.

## Security Audit

### Strengths

- Release-like Android variants fail fast when signing values are missing.
- Staging/release do not inherit local debug HTTP API URLs.
- Android backup is disabled.
- Network security config is explicitly configured.
- Sentry auto-init is disabled unless DSN is configured.
- Tokens are stored through dedicated token storage abstractions, including encrypted storage implementation.
- SQLCipher is included for local database encryption.
- Backend rejects empty/default DB passwords outside development.
- Backend rejects refresh tokens in access-token authentication.
- Flyway destructive clean is disabled.
- Server compose keeps PostgreSQL and backend API off public ports in VPS mode.
- Docker runtime uses a non-root user.
- CI includes secret scanning and dependency vulnerability scanning.

### Critical risks

1. `.ssh` artifacts in repository working tree.
   - `git status --short` shows `.ssh/known_hosts`, `.ssh/known_hosts.old`, `.ssh/yasno_codex_deploy`, and `.ssh/yasno_codex_deploy.pub` as added files.
   - A private deploy key inside the repo tree is a critical leak risk even if not committed yet.
   - Required action: remove these files from the repo index/tree, rotate the deploy key if it was ever committed/pushed/shared, and ensure `.ssh/` is ignored.

2. Local secret material must stay out of tracked files.
   - `local.properties` exists locally and is correctly treated as local-only by convention.
   - Audit did not inspect secret values.
   - Required action: keep only `local.properties.example` tracked.

3. API documentation drift.
   - `backend/API.md` states Ktor 2.x, but build uses Ktor 3.0.3.
   - Known problems listed in older docs may be stale and should be revalidated against current code before being treated as open defects.

4. Public HTTP deployment mode.
   - Server nginx compose publishes port 80.
   - Deployment docs mention HTTPS cutover later and note port 443 conflict on the current VPS.
   - Required action: do not send real OAuth/JWT traffic over public HTTP; complete TLS/domain cutover before production usage.

### High-priority security recommendations

- Remove and rotate any deploy keys that touched the repository tree.
- Add/verify `.gitignore` coverage for `.ssh/`, `*.jks`, `.env*`, Play Store JSON keys and local generated bundles.
- Run Gitleaks locally and in CI against full history before sharing or publishing.
- Verify release `network_security_config` disallows unintended cleartext traffic.
- Confirm SQLCipher is actually enabled at Room open time, not only declared as a dependency.
- Validate upload path handling and MIME sniffing for `/uploads/images`.
- Keep `JWT_SECRET`, DB credentials, SMTP credentials and OAuth client IDs only in server env/secrets.

## Testing and Quality Audit

### Existing test surface

Android tests:

- Unit tests under `app/src/test`.
- Instrumented smoke test under `app/src/androidTest`.
- Coverage includes auth, remote contracts, mappers, repositories, ViewModels, Room/cache mappers, navigation routes, event/profile/social/chat/notification flows.

Backend tests:

- Tests under `backend/src/test/kotlin`.
- Coverage includes auth/JWT, DB config, services, model contracts, repository rules, route tests, status pages and call logging.

CI checks:

- Android unit tests, lint, detekt, ktlint.
- Backend test/build.
- Docker compose config and image build.
- Optional/full instrumented emulator tests.

### Recommended local gates

For routine Android changes:

- `.\gradlew.bat :app:testDebugUnitTest --continue`
- `.\gradlew.bat :app:lintDebug --continue`
- `.\gradlew.bat detekt --continue`

For backend changes:

- `cd backend`
- `.\gradlew.bat test build --continue`
- `docker compose -f docker-compose.yml config`

For release/deploy changes:

- Validate signing env without exposing secrets.
- Validate Docker server compose with real `.env.server` on the deployment machine.
- Run `/health` checks after deploy.
- Run smoke auth request with invalid token only over safe transport.

## Documentation Audit

The repository has unusually broad documentation coverage:

- `README.md` - current architecture and quick start.
- `PROJECT_TECHNICAL_DOCUMENTATION.md` - broader technical documentation.
- `ANDROID_RELEASE_AUDIT.md` - release-focused Android audit.
- `DEVICE_COMPATIBILITY_AUDIT.md` - device compatibility.
- `UI_AUDIT.md` and `docs/UI_AUDIT_FOR_DESIGNER.md` - UI/design audit materials.
- `security/SECURITY_SWEEP.md` - security sweep.
- `docs/product/*.md` - product model, API contracts, roles, business rules, screen map, user flows, roadmap.
- `backend/API.md` - API reference.
- `backend/DEPLOYMENT.md`, `CURRENT_DEPLOY_STATE.md`, `DEPLOYMENT_RESULT.md`, `DOCKER_SERVER_MIGRATION.md`, `INTERNET_ACCESS.md` - backend deployment history/state.

Main documentation issue: several files are historical or target-state oriented. Engineers should treat build files, runtime source and current deployment config as the source of truth, then update older docs when drift is found.

## Main Risks and Recommendations

### P0 - before any commit/publication

- Remove `.ssh` files from repository tracking and rotate exposed deploy credentials if there is any chance they were committed or shared.
- Run secret scan over full history.
- Confirm `.gitignore` blocks local secret artifacts.

### P1 - before production use

- Complete HTTPS/TLS path for `api.yasno.ru`; avoid real auth/OAuth traffic on public HTTP.
- Revalidate backend authorization rules on mutation endpoints against current tests and code, not only historical `CODE_REVIEW.md`.
- Confirm SQLCipher is active at database creation/opening time.
- Validate upload security: size limit, extension/MIME validation, path traversal resistance, public cache headers.
- Correct stale API documentation version references.

### P2 - engineering quality

- Fix Fastlane staging lane if `assembleStagingRelease` is not a valid task.
- Add a single "current-state" index that marks historical docs vs active source-of-truth docs.
- Keep `architecture/skeleton` clearly labeled as reference-only until modules are actually included.
- Consider adding a backend OpenAPI generation/check step to reduce API doc drift.
- Keep targeted local checks aligned with CI so Android/backend failures are found before PR.

## Final Assessment

The project has a strong current implementation baseline: Android and backend stacks are coherent, versioned, testable and supported by CI. The active app is not yet the documented target multi-module architecture, but the package-level layering is understandable and consistent enough for continued development.

The largest immediate risk is not architecture; it is operational security around local secret artifacts in the repository tree. After cleaning that up, the next priority is production hardening of TLS/deployment and revalidation of authorization/upload/database encryption guarantees.

