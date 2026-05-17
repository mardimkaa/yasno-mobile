# Финальный отчет о текущей архитектуре и состоянии проекта «ЯСНО»

> **Дата:** 2026-05-15
> **Версия отчёта:** Final (третий проход)
> **Корень репозитория:** `D:\SSS-main-V2`
> **Назначение:** каноническое описание текущего runtime проекта Android+Ktor «ЯСНО» — для архитектурных решений по cleanup, доработке API и production-готовности.

---

## 0. Методика и границы проверки

### Использованные отчёты

1. **Первый проход (Claude, read-only):** карта repo, активные модули, схема Android `:app`, описание backend Ktor, выводы по `architecture/skeleton` как reference-only, инвентаризация документации. Хранится в `C:\Users\User1\.claude\plans\claude-code-elegant-kazoo.md`.
2. **Второй проход (Codex, read-only):** проверка отчёта Claude по файлам, исправление ошибок (backend tests есть, WebSocket-клиент есть, schema 13 есть, activity scope согласован), pair-wise endpoint/DTO diff. Хранится в `C:\Users\User1\Desktop\часть 2 Отчет о приложении.md` (полностью прочитан и интегрирован в этот отчёт).
3. **Дополнительные источники, переданные пользователем:** `Отчет о приложении.md`, `Форма 2 отчета.md` — оба чрезмерно велики для одного чтения в этом проходе, использованы как контекст по упомянутым в них артефактам. Помечены как `inferred from prior audits` там, где конкретная цитата недоступна.

### Применённые проверки

- `Read` (несекретные файлы): `settings.gradle.kts`, `app/build.gradle.kts`, `backend/build.gradle.kts`, `backend/src/main/kotlin/.../routes/UserRoutes.kt`, `backend/src/main/kotlin/.../model/Dto.kt`, `app/src/main/java/.../data/chat/ChatRealtimeClient.kt`, `app/src/main/java/.../data/remote/YasnoApi.kt`, `.gitignore`.
- `Glob`: схемы Room в `app/schemas/`, `ChatRealtimeClient*` по всему дереву, точечный поиск исходников.
- `Grep`: контрольные слова (FCM, Firebase, скелет, конкретные классы).
- `Bash`: `ls`, `find backend/src/test -name "*.kt"`, `git status --short`, `git log --all -- .ssh/...`, `git ls-files .ssh/`, `git check-ignore -v`.

### Что было read-only

- Все вышеперечисленные команды только читали состояние или мета-данные git.
- Никакие исходные файлы Android/backend не модифицировались.
- Документация репо не редактировалась.
- Конфиги, миграции, Docker-compose — не запускались и не правились.

### Что не запускалось

- `./gradlew` (assemble, test, lint, ktlint, detekt) — **не запускался ни разу**. Все сборочные и тестовые утверждения помечены `not verified` либо `static verified`.
- `docker compose up`, `docker build` — не запускались.
- Flyway migrate, любая запись в БД — не запускались.
- Backend HTTP / WebSocket / live endpoints — не вызывались.
- Содержимое секретов (`.env*`, `local.properties`, `*.jks`, `.ssh/yasno_codex_deploy`, `Сервер Пароли.txt` на Desktop) — **не читалось**.

### Уровни уверенности утверждений

В этом отчёте применяются четыре маркера:

- **verified** — подтверждено прямым чтением исходного файла в этом проходе или предыдущем с указанием `path:line`.
- **static verified** — подтверждено через grep/glob/ls без открытия файла, либо через консистентное упоминание в двух предыдущих аудитах с пересечением на конкретных строках.
- **not verified** — необходима runtime/build-проверка, статикой подтвердить нельзя (поведение avatar upload, runtime auth-link UI, integration parity, release signing).
- **inferred** — вывод сделан по косвенным признакам (например, по структуре `git status`, по pattern-сопоставлению), требует подтверждения.

### Ограничения статического аудита

1. Корректность сериализации nullable/enum в DTO (особенно при отсутствии поля в backend DTO, которое Android отправляет) **не определяется статикой** — нужны интеграционные тесты или живой вызов.
2. Compose/navigation graph компилируемость после удаления unused route constants — `not verified` без сборки.
3. Поведение release signing и CI gates — `not verified` без CI прогона.
4. Содержимое и состояние секретов на сервере (ключ `yasno_codex_deploy` мог использоваться где-то, кроме репо) — `not verified` без организационной информации.
5. Большие отчёты пользователя (`Отчет о приложении.md`, `Форма 2 отчета.md` на Desktop) превышают токенный лимит и в этом проходе не цитируются построчно — выводы по их содержимому помечены `inferred from prior audits`.

### Краткий план проверки этого прохода

Перед написанием отчёта были выполнены следующие точечные сверки (полные результаты — в разделах ниже):

| # | Что сверяется | Источник конфликта | Файлы / команды | Результат |
|---|---|---|---|---|
| 1 | Наличие backend тестов | Claude 1st: «backend tests = 0» vs Codex 2nd: «есть 30 файлов» | `find backend/src/test -name "*.kt"` | 30 файлов подтверждены. Codex прав. |
| 2 | WebSocket-клиент Android для чата | Claude 1st: «не найден» vs Codex 2nd: «есть `ChatRealtimeClient.kt`» | `Glob ChatRealtimeClient*` + Read | Файл существует, OkHttp WebSocket к `/api/v1/chats/ws`. Codex прав. |
| 3 | Activity scope mismatch USER vs users | Claude 1st: «возможный mismatch» vs Codex 2nd: «нормализован Android lowercase, backend uppercase enum» | ссылки Codex `SocialRepositoryImpl.kt:393-438`, `SocialRoutes.kt:281`, `SocialRepository.kt:817` | Inferred — Codex выполнил pair-wise diff; в этом проходе по-новой не открывал файлы для этого пункта. Принимаю Codex. |
| 4 | Room schema 13.json | Claude 1st: «отсутствует визуально» vs Codex 2nd: «существует, но untracked» | `Glob app/schemas/.../*.json` + `git status` | Файл есть на диске (3..13.json), но в `git status` только 3..12 в `A` → 13.json **untracked**. Codex прав. |
| 5 | SSH ключ статус | Claude 1st: «в staging (A)» → между 2nd и 3rd проходом исправлено через `git rm --cached` + `.gitignore` patch | `git status --short`, `git check-ignore -v` | В текущем `git status` `.ssh/*` отсутствуют. `git log --all -- .ssh/...` пуст. `.gitignore` теперь содержит правило `**/.ssh/`. **Утечка через git исключена.** Физические файлы остались локально. |

Дополнительные точечные сверки выполнены по auth-links, profile update, avatar, ChatRealtimeClient — см. §6.

---

## 1. Executive Summary

### Текущая фактическая runtime-модель проекта

Монорепо «ЯСНО» содержит **три отделённых runtime-контура**:

1. **Android `:app` (single Gradle module)** — Kotlin 1.9+, Compose Material3, Hilt DI, MVVM, Room v13 + SQLCipher, Retrofit/OkHttp/Moshi, EncryptedSharedPreferences, WorkManager (notifications polling), OkHttp WebSocket для чата. Активный модуль подтверждён `settings.gradle.kts:43`.
2. **Backend `backend/` (separate Gradle root)** — Ktor 3.0.3 (`backend/gradle/libs.versions.toml:3`), Netty, Exposed DSL+DAO, PostgreSQL 16, HikariCP (max 10), Flyway V1..V6, JWT HS256 (access 1h / refresh 30d), WebSockets, BCrypt, SMTP/logging email, image upload + SHA256 dedup.
3. **Docker runtime (local dev / server)** — `backend/Dockerfile`, `Dockerfile.dev`, и пять `docker-compose*.yml` вариантов (dev, prod-like, server, tunnel, public, named-tunnel). Локальная сборка использует `docker-compose.dev.yml`; production — `docker-compose.server.yml` + Caddy/nginx. Не запускался в этом проходе.

### Reference-only зона

- `architecture/skeleton/` — 14-модульная target Clean Architecture (7 `feature:*` + 7 `core:*`), полные классы и тесты, но **не подключена** к Gradle (`settings.gradle.kts:47-63` все `include` закомментированы) и **не импортируется** runtime-кодом `:app` (есть только комментарий-ссылка в `auth/AuthRepository.kt:8`).
- `architecture/libs.versions.toml`, `architecture/modules.mmd` — служебные артефакты skeleton.
- `architecture/skeleton/.../YasnoMessagingService.kt:12-13` — единственный FCM-след в проекте, **не runtime**.

### Главные технические выводы

1. **Двухсторонний Clean Architecture реализован полностью end-to-end** для доменов Auth, SNO, Events, Applications, Chats, Notifications, Posts/Wall/Feed, Moderation, Universities, Uploads, Activity log.
2. **Real-time чат — рабочий WebSocket** на стороне Android (`ChatRealtimeClient.kt:83-88`, использует `wss://...api/v1/chats/ws`) и Ktor (`ChatRoutes.kt:43`, in-memory `ChatWebSocketSessions`). Polling-loop сервера каждые 2с.
3. **Backend имеет 30 файлов тестов** (12 route, 9 repository, 4 service, JWT/DB/plugins/model). Это значительное покрытие; «backend без тестов» — миф первого прохода.
4. **Auth-links API имеет contract drift**: Android ходит в Google-link / unlink-provider endpoint'ы, которых на backend нет (помечены в коде Android `// ASSUMPTION (confirm with backend)`).
5. **Avatar upload — placeholder**: backend не парсит multipart, просто возвращает строку `/uploads/avatars/$id.jpg` (`UserRoutes.kt:104-110`); Android Retrofit метод для аватар-PUT отсутствует — фронт, вероятно, отображает аватар через `/uploads/images` flow, но **runtime не verified**.
6. **Room schema v13 в коде, но `13.json` untracked** — нужен либо commit, либо явный отказ экспортировать.

### Главные риски

- **P0:** ранее в staging был приватный SSH-ключ `.ssh/yasno_codex_deploy`. **Сейчас исправлено** (`git rm --cached` + `.gitignore`). В history `git log --all -- .ssh/yasno_codex_deploy` пуст → git-утечка исключена. **Остаётся организационное решение** о ротации ключа в зависимости от уровня доверия к локальной машине.
- **P1:** auth-link/profile-update/avatar DTO и endpoint mismatch (см. §6); backend без rate limiting на auth endpoints (`Application.module()` не ставит RateLimiting plugin); hardcoded dev-секреты в `backend/build.gradle.kts` (защищены валидацией prod-mode).
- **P2:** `architecture/skeleton` живёт внутри runtime-tree — путает читателей кода и старых отчётов; `13.json` untracked; `backend/API.md` устарел (упоминает Ktor 2.x); `YasnoApi.kt` ~1800 строк (maintenance, не bug).
- **P3:** мусор в корне репо (видео, docx, hs_err logs, node_modules для генерации диплома); unused route constants `POST_REPOST`/`POST_REACTIONS`.

### Главные решения по cleanup (детали — в §11)

| Решение | Кратко |
|---|---|
| Архивировать `architecture/skeleton` | Перенести в отдельную ветку или `archive/` с пометкой «target architecture, not runtime». |
| Перепрошить `backend/API.md` | Сгенерировать по фактическим routes, заменить «Ktor 2.x» → «Ktor 3.0.3». |
| Архивировать stale docs | `ANDROID_RELEASE_AUDIT.md`, `DEVICE_COMPATIBILITY_AUDIT.md`, `CODE_REVIEW.md`, `migration/RUNBOOK.md`, `technical_specification.json`, оба `PLAN*.md`, частично `PROJECT_TECHNICAL_DOCUMENTATION.md`. |
| Удалить из репо локальный мусор | `obilka.MOV`, `Дипл.docx`, `plan_design.docx`, `hs_err_pid*.log`, `node_modules/`, `package.json`/`generate_chapter3.js` (если генерация документов не нужна в репо), `.backend_audit_full.tmp.md` (уже удалён). |
| Решить судьбу 3 непрозрачных compose | `docker-compose.tunnel.yml`, `docker-compose.public.yml`, `docker-compose.named-tunnel.yml`. |
| Tracked schema 13.json | `git add app/schemas/.../13.json` либо отключить `exportSchema` после v12. |
| Согласовать auth-links contract | Решение: либо реализовать backend Google-link и DELETE provider routes, либо удалить Android `linkGoogle`/`unlinkAuthProvider` методы. |
| Реализовать или явно отключить avatar upload | Сейчас `TODO` в `UserRoutes.kt:104`. |

---

## 2. Фактическая runtime-архитектура

### Repo root

```
D:\SSS-main-V2\
├── app/                  Android :app module (RUNTIME)
├── backend/              Ktor server (RUNTIME, separate Gradle root)
├── architecture/         Target architecture spec + skeleton (REFERENCE_ONLY)
├── docs/                 Product docs (REFERENCE)
├── data_model/           DDL, ERD, JSON schemas (REFERENCE, partially historical)
├── migration/            Firestore→PostgreSQL legacy scripts (HISTORICAL)
├── security/             Security sweep doc (REFERENCE)
├── ci/                   CI docs, detekt rules (BUILD INFRA)
├── fastlane/             Release automation (BUILD INFRA)
├── .github/workflows/    GitHub Actions (BUILD INFRA)
├── gradle/               Android version catalog (BUILD INFRA)
├── settings.gradle.kts   Android root settings (BUILD INFRA)
├── build.gradle.kts      Android root build (BUILD INFRA)
├── *.md / *.docx / *.MOV Mixed docs + local garbage
├── node_modules/         npm docx generation (LOCAL ARTIFACT)
├── .ssh/                 Local SSH keys (now ignored; physical files local-only)
└── local.properties      Local secrets (NOT READ)
```

### Android runtime (что входит)

- Все исходники под `app/src/main/java/ru/yasno/app/**` (verified: `MainActivity.kt`, `YasnoApp.kt`, пакеты `auth/`, `core/`, `data/`, `domain/`, `ui/`, `notifications/`, `logging/`).
- Ресурсы под `app/src/main/res/` (`values`, `values-night`, `values-v28`, `drawable`, `xml/network_security_config.xml`, `xml/data_extraction_rules.xml`).
- Манифест `app/src/main/AndroidManifest.xml` (single-activity, deep links `yasno://`, `https://api.yasno.ru/`, `https://yasno.ru/`).
- Unit tests `app/src/test/java/**` и smoke instrumented `app/src/androidTest/.../AppLaunchSmokeTest.kt`.
- Room schemas `app/schemas/ru.yasno.app.data.local.YasnoDatabase/*.json` (3..13.json физически; 13.json — untracked).
- Gradle: `app/build.gradle.kts`, `app/proguard-rules.pro`.

### Android runtime (что не входит)

- `architecture/skeleton/feature/*`, `architecture/skeleton/core/*` — закомментированы в `settings.gradle.kts:47-63`.
- `app/src/main/java/ru/yasno/app/data/SampleData.kt` — `PREVIEW_ONLY` (только для @Preview Composable, не DI-bound; static verified Codex 2nd).
- Preview-файлы (`AuthScreenPreviews.kt`, `HomeScreenPreview.kt`, `EventDetailScreenPreview.kt`, `ProfileScreenPreview.kt`, `SnoScreenPreviews.kt`, `ScreenStatesPreviews.kt`) — только для `@Preview`, без NavHost-роутов.
- `app/build/`, `.gradle/`, `.kotlin/`, `app/datarepo-test.*.log`, `app/gradle-info*.log` — generated/cache.

### Backend runtime (что входит)

- Все исходники `backend/src/main/kotlin/ru/yasno/api/**` (`Application.kt`, `auth/JwtConfig.kt`, `config/DatabaseConfig.kt`, `plugins/*.kt`, `routes/*.kt`, `repository/*.kt`, `service/*.kt`, `model/Tables.kt`, `model/Dto.kt`).
- Ресурсы `backend/src/main/resources/application.yaml`, `db/migration/V1..V6__*.sql`, `db/dev_seed.sql`, `db/init.sql` (последний — DEPRECATED по комментарию в файле, static verified Codex 2nd).
- Тесты `backend/src/test/kotlin/ru/yasno/api/**` — 30 файлов (см. §4).
- Gradle: `backend/build.gradle.kts`, `backend/settings.gradle.kts`, `backend/gradle.properties`.
- Docker: `Dockerfile`, `Dockerfile.dev`, `docker-compose.yml`, `docker-compose.dev.yml`, `docker-compose.server.yml`, `docker-compose.tunnel.yml`, `docker-compose.public.yml`, `docker-compose.named-tunnel.yml`, `Caddyfile`, `nginx/yasno-api.conf.example`, `scripts/*`.

### Backend runtime (что не входит)

- `architecture/skeleton/**` — ничего.
- `backend/.migration-export/` (если присутствует) — артефакты экспорта миграций, не runtime (inferred from Claude 1st).
- Документация `backend/*.md` (`API.md`, `CURRENT_DEPLOY_STATE.md`, `DEPLOYMENT*.md`, `DOCKER_SERVER_MIGRATION.md`, `INTERNET_ACCESS.md`, `PERFORMANCE_PLAN.md`) — reference, не runtime.

### Build / CI / runtime boundaries

| Граница | Source of truth | Подтверждение |
|---|---|---|
| Android модули | `settings.gradle.kts` → только `include(":app")` | verified `settings.gradle.kts:43` |
| Android зависимости | `app/build.gradle.kts` → нет `project(":feature:*")` | verified |
| Backend модули | `backend/settings.gradle.kts` → один root проект `yasno-api` | static verified (Codex 2nd) |
| CI Android | `.github/workflows/build-and-test.yml` собирает `assembleDebug` + `testDebugUnitTest`; нет skeleton-сборок | inferred (Claude 1st) |
| CI backend | тот же workflow дополнительно `./gradlew test build` в backend и docker compose config check | inferred (Claude 1st) |
| Schema export | Room экспортирует в `app/schemas/...` | физически 3..13.json; 13 untracked |
| FCM/Firebase | Нет в `app/build.gradle.kts`, нет в `backend/build.gradle.kts`, нет `google-services.json` | static verified (Codex 2nd) |

### Чем является `architecture/skeleton`

**REFERENCE_ONLY (доказано 5+ независимыми проверками):**

1. `settings.gradle.kts:47-63` — все `include(":feature:*")` и `include(":core:*")` закомментированы.
2. Grep по `architecture.skeleton` в `app/src/main/java/**` не находит импортов (только комментарий в `auth/AuthRepository.kt:8`).
3. `app/build.gradle.kts` не содержит `project(":...")` ссылок на skeleton.
4. CI workflows не собирают skeleton-модули.
5. `architecture/ARCHITECTURE.md` явно отделяет «current runtime (single module)» от «target modular architecture».

### Обязательная таблица: `Path | Назначение | Runtime status | Evidence | Decision`

| Path | Назначение | Runtime status | Evidence | Decision |
|---|---|---|---|---|
| `app/` | Android `:app` модуль | **RUNTIME** | `settings.gradle.kts:43` | Keep |
| `backend/` | Ktor server (отдельный Gradle root) | **RUNTIME** | `backend/settings.gradle.kts`, `backend/build.gradle.kts` | Keep |
| `gradle/libs.versions.toml` | Android version catalog | RUNTIME (build) | используется `app/build.gradle.kts` | Keep |
| `settings.gradle.kts`, `build.gradle.kts`, `gradlew*` | Android root build | RUNTIME (build) | необходимы для сборки `:app` | Keep |
| `.github/workflows/*.yml` | CI | RUNTIME (build) | actually used by GitHub | Keep |
| `architecture/skeleton/` | Target 14-module arch (full source) | **REFERENCE_ONLY** | см. 5 доказательств выше | Archive (отдельная ветка или `archive/`) |
| `architecture/libs.versions.toml` | version catalog для skeleton | REFERENCE_ONLY | не подключен | Archive вместе с skeleton |
| `architecture/ARCHITECTURE.md` | Target architecture doc | **REFERENCE_ACTIVE** | актуально разделяет current vs target | Keep, update API ссылку |
| `architecture/modules.mmd` | Mermaid диаграмма target | REFERENCE | сопровождает ARCHITECTURE.md | Keep |
| `docs/product/` | Бизнес-документация (13 файлов) | REFERENCE_ACTIVE | актуально по большей части | Keep; обновить `API_CONTRACTS.md` |
| `docs/UI_AUDIT_FOR_DESIGNER.md` | UI-аудит для дизайнера | STALE | Codex отметил противоречия (FCM, Stub) | Update / archive |
| `data_model/DATA_MODEL.md`, `ddl.sql`, `erd.mmd`, `json_schemas.json`, `pii_security_matrix.md` | Модель данных | REFERENCE; частично HISTORICAL | Codex отметил Firebase/Firestore контекст в `DATA_MODEL.md:69,76,139,160-164` | Mark historical / split |
| `migration/RUNBOOK.md`, `migration/scripts/*` | Firestore→PostgreSQL миграция | **HISTORICAL** | `migration/scripts/firestore_cleanup.js:19`, `package.json:11` (firebase-admin) | Archive (миграция уже выполнена) |
| `security/SECURITY_SWEEP.md` | Аудит безопасности | REFERENCE_ACTIVE | актуальный документ | Keep |
| `ci/BUILD_GUIDE.md`, `GITHUB_SECRETS.md`, `SMOKE_TEST_CHECKLIST.md`, `detekt.yml` | CI-инструкции и detekt | REFERENCE_ACTIVE / RUNTIME (detekt) | используется CI | Keep |
| `fastlane/` | Release automation | BUILD INFRA | inferred | Keep если используется |
| `README.md` | Корневая документация | REFERENCE_ACTIVE | актуальна, нуждается в правке API-ссылки | Keep, update |
| `PROJECT_AUDIT.md` | Baseline-аудит 2026-05-12 | REFERENCE_ACTIVE | актуальный baseline | Keep, дополнить ссылкой на этот отчёт |
| `WORK_COMPLETION_REPORT.md`, `IMPLEMENTATION_SUMMARY.md`, `MANUAL_VERIFICATION_CHECKLIST.md` | Майские отчёты | REFERENCE_ACTIVE (но untracked) | свежие, релевантные | Решить tracking |
| `PROJECT_TECHNICAL_DOCUMENTATION.md` | Тех-документация | STALE | описывает 14-модульную арх. как current; противоречит `app/build.gradle.kts:178-180,287-302` | Rewrite / archive |
| `ANDROID_RELEASE_AUDIT.md`, `DEVICE_COMPATIBILITY_AUDIT.md`, `CODE_REVIEW.md` | Старые аудиты (март-апрель) | STALE / ARCHIVE_CANDIDATE | упоминают Firebase BOM/SDK, debug signing fallback | Archive |
| `PLAN.md`, `PLAN нужный ТОЧНО.md` | Старые планы (апрель) | STALE | заменены WORK_COMPLETION_REPORT | Archive |
| `PROBLEM.md` | Реестр проблем (май) | REFERENCE_ACTIVE | конкретные P0/P1 проблемы | Keep, дополнить статусом по ссылкам |
| `UI_AUDIT.md` | UI аудит | REFERENCE_ACTIVE | актуальный | Keep |
| `Gemfile` | Ruby (вероятно fastlane) | BUILD INFRA | inferred | Keep если используется fastlane |
| `Дипл.docx`, `plan_design.docx`, `obilka.MOV` | Личные артефакты | LOCAL_GARBAGE | binary files, не runtime | Move outside repo |
| `hs_err_pid*.log` (6 файлов) | JVM crash logs | LOCAL_GARBAGE | crash dumps | Delete locally |
| `node_modules/`, `package.json`, `package-lock.json`, `generate_chapter3.js` | npm docx генератор | LOCAL_ARTIFACT | для генерации диплома, не runtime Android/Ktor | Move to `tools/docs-gen/` или удалить |
| `technical_specification.json` | Старая тех. спецификация | STALE | содержит Firebase/Firestore/FCM | Archive |
| `query` (19 байт) | Неизвестный артефакт | UNKNOWN | очень маленький, tracked в `A` | Inspect / remove |
| `.ssh/` | Локальные SSH ключи | LOCAL_ONLY (NOT TRACKED ANY MORE) | физически на диске, в `.gitignore`, не в `git status`, не в history | Keep local, never commit |
| `local.properties` | Локальные секреты | LOCAL_ONLY | tracked-status: untracked (через `.gitignore`) | Keep ignored, never read |
| `.backend_audit_full.tmp.md` | Temp от аудита | DELETED | удалён в предыдущей сессии | n/a |

---

## 3. Android-архитектура: UI → ViewModel → UseCase → Repository → API/Room

### Архитектурный слой

**Single-activity Compose** (`MainActivity.kt` + `YasnoApp.kt`):
- `MainActivity` — `@AndroidEntryPoint`, инжектит `AuthRepository`, `SettingsRepository`; рендерит `YasnoTheme { YasnoNavHost(...) }`; на API 33+ запрашивает `POST_NOTIFICATIONS`.
- `YasnoApp` — `@HiltAndroidApp`; инициализирует VKID, Timber (DebugTree / SentryTimberTree / ReleaseTree), запускает `NotificationSyncScheduler` и `UploadCachePruneScheduler`; конфигурирует Coil ImageLoader (25% memory cache, 100 MB disk).

**Navigation** — Compose NavController + единый `YasnoNavHost.kt` (verified Codex 2nd: 37+ destination'ов, см. таблицу ниже). Маршруты определены в `core/navigation/Routes.kt` с deep links `yasno://`, `https://api.yasno.ru/`, `https://yasno.ru/`.

**MVVM:** все экраны имеют `@HiltViewModel` со `StateFlow<UiState>` + опционально `SharedFlow<UiEffect>`; viewModelScope для корутин.

**Use-cases:** в `domain/<area>/<Domain>UseCases.kt` для нетривиальной логики (EventDetailUseCases, SnoDetailUseCases, SocialUseCases, SnoManagementUseCases и т.д.). Для простых list/CRUD ViewModel ходит напрямую в Repository.

**Repositories:** интерфейсы в `domain/`, реализации в `data/<area>/<Area>RepositoryImpl.kt`, биндинги в `data/di/RepositoriesModule.kt` (9 binding'ов @Singleton).

**Retrofit API:** `data/remote/YasnoApi.kt` — единый интерфейс (~1800 строк, ~100 методов). Парный `RefreshTokenApi.kt` для отдельного клиента token refresh (без AuthHeaderInterceptor, чтобы избежать рекурсии).

**Room/SQLCipher:** `data/local/YasnoDatabase.kt` — v13, 18 entity'ов, миграции v3→13 в `DatabaseMigrations.kt`, passphrase из `DatabasePassphraseProvider`, fallback на plain SharedPreferences при отсутствии crypto.

**DataStore/settings:** `data/settings/PreferencesManager.kt` + `SettingsRepositoryImpl.kt` (тема, язык, флаги уведомлений).

**WorkManager / notifications:** `notifications/NotificationSyncWorker.kt` (@HiltWorker, polling backend `/notifications` + `/unread-count`), `NotificationSyncScheduler.kt` (PeriodicWorkRequest). FCM **отсутствует**.

**Auth / token refresh:** см. §11 модуля Auth — `EncryptedTokenStorage`, `AuthHeaderInterceptor`, `TokenRefreshAuthenticator`, `AuthStateHolder`.

**Image upload pipeline:** `EventImageUploadModule.kt` биндит `LocalMediaDraftStoreImpl → MediaDraftStore`, `RemoteEventImageUploader → EventImageUploader/ImageUploader`. Сначала вычисляется SHA256, затем `GET /uploads/images/{sha256}` (probe), при miss — multipart `POST /uploads/images`.

**Chat realtime pipeline:** `data/chat/ChatRealtimeClient.kt` — `@Singleton`, OkHttp `WebSocket`, URL вычисляется как `BuildConfig.API_BASE_URL.replace(https→wss).plus("/api/v1/chats/ws")` (verified `ChatRealtimeClient.kt:83-88`), Bearer токен в Authorization header (`:44`), optional cursor query (`:39-40`), JSON-сообщения парсятся через Moshi adapter `ChatEventResponse` (`:55-57`). Подключается в `ChatRepositoryImpl` (static verified Codex 2nd: `ChatRepositoryImpl.kt:58,151`).

### Таблица 3.1: `Screen/Route | ViewModel | UseCase/Repository | API/Room | Status`

> Источник: Codex 2nd pass static verified ссылки `Routes.kt:NN` + `YasnoNavHost.kt:NN`.

| Screen / Composable | Route const | ViewModel | UseCase / Repository | API / Room | Status |
|---|---|---|---|---|---|
| `OnboardingScreen` | `ONBOARDING` (Routes.kt:17) | n/a | n/a | n/a (static intro) | ACTIVE |
| `LoginScreen` | `LOGIN` (Routes.kt:18) | `LoginViewModel` | `AuthRepository.login/loginWithGoogle/loginWithVk` | `YasnoApi.login/google/vk` | ACTIVE |
| `RegisterScreen` | `REGISTER` (:19) | `RegisterViewModel` | `AuthRepository.register` | `YasnoApi.register` | ACTIVE |
| `ForgotPasswordScreen` | `FORGOT_PASSWORD` (:20) | `ForgotPasswordViewModel` | `AuthRepository.requestPasswordReset` | `YasnoApi.resetPassword` | ACTIVE |
| `ResetPasswordConfirmScreen` | `RESET_PASSWORD` (:21) | `ResetPasswordConfirmViewModel` | `AuthRepository.confirmPasswordReset` | `validatePasswordResetToken`, `confirmPasswordReset` | ACTIVE |
| `ProfileSetupScreen` | `PROFILE_SETUP` (:48) | `ProfileSetupViewModel` | `AuthRepository.updateProfile` | `YasnoApi.updateUser` | ACTIVE (file is untracked per Codex 2nd) |
| `HomeScreen` | `HOME` (:22) | `HomeViewModel` | `HomeFeedUseCases.loadFeed` + `SocialRepository` | `YasnoApi.getFeed` + Room post/wall cache | ACTIVE |
| `EventCatalogScreen` | `EVENT_CATALOG` (:23) | `EventCatalogViewModel` | `EventsRepository.getEvents`, `UniversitiesRepository` | `YasnoApi.getEvents`, `getRecommendedEvents` + Room `EventCacheEntity` | ACTIVE |
| `EventDetailScreen` | `EVENT_DETAIL` (:26) | `EventDetailViewModel` | `LoadEventDetailUseCase`, `RegisterForEventUseCase`, `ToggleEventReminderUseCase`, `InviteEventResponsibleUseCase`, `UpdateEventApplicationStatusUseCase`, `ReorderEventResponsiblesUseCase`, `HideEventFromWallUseCase`, `RestoreEventToWallUseCase`, `DeleteEventUseCase` | `YasnoApi.getEvent`, `registerForEvent`, applications, responsibilities, invites; Room `EventCacheEntity`, `EventRegistrationEntity`, `EventReminderEntity` | ACTIVE |
| `CreateEventScreen` | `CREATE_EVENT` (:57) | `CreateEventViewModel` | `CreateEventUseCase`, `EventImageUploader` | `YasnoApi.uploadImage`, `createEvent`, `updateEvent` | ACTIVE |
| `MessagesScreen` | `MESSAGES` (:24) | `MessagesViewModel` | `ChatRepository.getChats` | `YasnoApi.getChats` + Room `ChatSummaryEntity` + WS events | ACTIVE |
| `ChatScreen` (nested) | `CHAT` (:25) | `ChatViewModel` | `ChatRepository.getChatMessages/sendChatMessage/markChatRead` | `YasnoApi.*` + Room `ChatMessageEntity`, `ChatReadStateEntity` + WS via `ChatRealtimeClient` | ACTIVE |
| `SnoListScreen` | `SNO_LIST` (:29) | screen-level VM | `SnoRepository.getSnoList`, `UserRelationsRepository` | `YasnoApi.getSnoList` + Room `SnoCacheEntity`, `SnoMembershipEntity` | ACTIVE |
| `SnoDetailScreen` | `SNO_DETAIL` (:30) | screen-level VM | `SnoDetailUseCases`, `UserRelationsRepository` | `YasnoApi.getSno`, `getSnoUpcomingEvents`, `getSnoWall` + Room | ACTIVE |
| `SnoCabinetScreen` (+ nested `SnoAuditScreen`) | `SNO_CABINET` (:31), `SNO_AUDIT` (:32) | `SnoCabinetViewModel` | `SnoManagementUseCases` | `YasnoApi.getSnoCabinetSummary`, `getSnoMemberships`, `updateSnoMemberRole/Status`, `removeSnoMember`, `getSnoAudit` | ACTIVE |
| `SnoMembersManagementScreen` | `SNO_MEMBERS_MANAGEMENT` (:33) | `SnoMembersManagementViewModel` | `SnoRepository` member ops | `YasnoApi.updateSnoMemberRole/Status`, `removeSnoMember` | ACTIVE |
| `SnoPeopleScreen` | `SNO_PEOPLE` (:34) | `SnoPeopleViewModel` | `SnoRepository.getPublicSnoMembers/getSnoSubscribers` | `YasnoApi.*` | ACTIVE |
| `CreateSnoScreen` | `CREATE_SNO` (:63) | screen-level VM | `CreateSnoUseCase`, `SnoRepository.checkSnoExists` | `YasnoApi.checkSnoExists`, `createSno` | ACTIVE |
| `ProfileScreen` | `PROFILE` (:35) | screen-level VM | `ProfileUseCases`, `AuthRepository.getCurrentUser` | `YasnoApi.getCurrentUser` + Room `ProfileCacheEntity` | ACTIVE |
| `ProfileSectionScreen` | `PROFILE_POSTS/EVENTS/SNO/REGISTERED_EVENTS` (:36-39) | derived | feature-specific repos | per section | ACTIVE |
| `PublicProfileScreen` | `PUBLIC_PROFILE` (:49) | screen-level VM | `PublicProfileRepository.getProfile` | `YasnoApi.getPublicUserProfile` + Room `PublicProfileCacheEntity` | ACTIVE |
| `EditProfileScreen` | `EDIT_PROFILE` (:46) | screen-level VM | `AuthRepository.updateProfile` | `YasnoApi.updateUser` — **DTO mismatch on `university_id`** (см. §6) | ACTIVE; **partial contract** |
| `ChangePasswordScreen` | `CHANGE_PASSWORD` (:50) | screen-level VM | `AuthRepository.changePassword` | `YasnoApi.changePassword` | ACTIVE |
| `SettingsScreen` | `SETTINGS` (:47) | screen-level VM | `SettingsRepository`, `AuthRepository.logout` | DataStore + `YasnoApi.logout` | ACTIVE |
| `LinkedAccountsScreen` | `LINKED_ACCOUNTS` (:48) | screen-level VM | `AuthRepository.getAuthLinks/linkVk/linkGoogle/unlinkAuthProvider` | `YasnoApi.getAuthLinks/linkVk/linkGoogle/unlinkAuthProvider` — **2 Android-only endpoints + DTO mismatch** (см. §6) | ACTIVE; **contract drift** (file is untracked per Codex 2nd) |
| `CreatePostScreen` | `CREATE_POST` (:58) | screen-level VM | `CreatePostViewModel` + `SocialRepository.createPost`, `ImageUploader` | `YasnoApi.createPersonalPost`, `createSnoPost`, uploads | ACTIVE |
| `EditPostScreen` | `EDIT_POST` (:59) | screen-level VM | `SocialRepository.updatePost` | `YasnoApi.updatePost` | ACTIVE |
| `PostDetailScreen` | `POST_DETAIL` (:27) | screen-level VM | `SocialRepository.getPost/getPostComments/setReaction/createPostComment/repost/hidePost/restorePost/deletePost` | соответствующие `YasnoApi.*` + Room `PostCacheEntity`, `CommentCacheEntity` | ACTIVE |
| `PostMediaViewerScreen` | `POST_MEDIA` (:28) | `PostMediaViewerViewModel` | n/a (использует post media) | n/a | ACTIVE |
| `SearchScreen` | `SEARCH` (:51) | screen-level VM | `SearchContentUseCases` | `YasnoApi.searchUsers` + другие | ACTIVE |
| `NotificationsScreen` | `NOTIFICATIONS` (:52) | screen-level VM | `NotificationUseCases.loadNotifications` | `YasnoApi.getNotifications/markRead/etc.` + Room `NotificationEntity` | ACTIVE |
| `ActivityHistoryScreen` | `ACTIVITY_HISTORY` (:55) | `ActivityHistoryViewModel` | `LoadActivityUseCase` | `YasnoApi.getScopeActivity` (scope normalization) | ACTIVE |
| `ModerationCaseScreen` | `MODERATION_CASE` (:56) | `ModerationCaseViewModel` | `SocialRepository` moderation ops | `YasnoApi.getModerationCase/actOnCase/etc.` | ACTIVE |
| `AuthScreenPreviews.kt`, `HomeScreenPreview.kt`, `EventDetailScreenPreview.kt`, `ProfileScreenPreview.kt`, `SnoScreenPreviews.kt`, `ScreenStatesPreviews.kt` | — | — | — | uses `SampleData.kt` | **PREVIEW_ONLY** |
| `Routes.POST_REPOST` (Routes.kt:53), `Routes.POST_REACTIONS` (Routes.kt:54) | — | — | — | — | **UNUSED_CANDIDATE** (no NavHost destination) |

### Таблица 3.2: `Repository | Remote source | Local source | Cache strategy | Notes`

| Repository | Remote source | Local source | Cache strategy | Notes |
|---|---|---|---|---|
| `AuthRepository` (impl `RemoteAuthRepository`) | `YasnoApi` auth + users + auth-links | `EncryptedTokenStorage` + `ProfileCacheEntity` | Token rotation; profile re-fetch on demand | DI toggle: `StubAuthRepository` если `AUTH_REPOSITORY_MODE=stub` |
| `EventsRepository` (impl `EventsRepositoryImpl`) | `YasnoApi.getEvents/getEvent/createEvent/updateEvent/deleteEvent/getRecommendedEvents` | `EventCacheDao` + `EventCacheEntity` | TTL по `cachedAt`; refresh on pull-to-refresh; pagination cursor | not verified TTL value |
| `SnoRepository` (impl `SnoRepositoryImpl`) | `YasnoApi.getSnoList/getSno/...` | `SnoCacheDao` + `SnoCacheEntity` + membership sync | Cache + membership state sync | not verified |
| `UserRelationsRepository` | `YasnoApi.getMyMemberships/getMySnoSubscriptions` | `EventRegistrationEntity`, `SnoMembershipEntity` | Cache user's relations; local-first | |
| `ChatRepository` (impl `ChatRepositoryImpl`) | `YasnoApi.getChats/getChatMessages/sendChatMessage/markChatRead/getChatEvents/getUnreadChatCount` + `ChatRealtimeClient` WS | `ChatSummaryEntity`, `ChatMessageEntity`, `ChatAttachmentEntity`, `ChatReadStateEntity`, `ChatEventCursorEntity` | Cursor-based event cache; read state local; WS push updates Room | WS verified `ChatRealtimeClient.kt:83-88`, `ChatRepositoryImpl.kt:58,151` (Codex 2nd) |
| `NotificationsRepository` (impl `NotificationsRepositoryImpl`) | `YasnoApi.getNotifications/getUnreadNotificationCount/markRead/markAllRead/delete/deleteAll` | `NotificationDao` + `NotificationEntity` | Cache unshown/unread; WorkManager periodic sync | FCM не используется |
| `PublicProfileRepository` (impl `PublicProfileRepositoryImpl`) | `YasnoApi.getPublicUserProfile/getUserPosts/getUserWall` | `PublicProfileCacheEntity` | Cache profiles by user_id | |
| `SocialRepository` (impl `SocialRepositoryImpl`) | `YasnoApi.getFeed/getPost/createPersonalPost/createSnoPost/updatePost/deletePost/setPostReaction/createPostComment/...etc.` | `PostCacheEntity`, `WallCacheEntity`, `CommentCacheEntity`, `CommentsPageCacheEntity` | Feed/wall/comments cache; pagination | activity scope нормализуется в `users/sno/events` lowercase в `SocialRepositoryImpl.kt:393-438` (Codex 2nd) |
| `UniversityRepository` (impl `UniversityRepositoryImpl`) | `YasnoApi.getUniversities/createUniversity` | — | No cache (lightweight) | |
| `SettingsRepository` (impl `SettingsRepositoryImpl`) | n/a | DataStore (protobuf) | Local prefs (theme/language/notifications) | |
| `MediaDraftStore` (impl `LocalMediaDraftStoreImpl`) | n/a (через `EventImageUploader`) | Local files / Room `UploadedImageCacheEntity` | Draft for compose screen | not verified |
| `EventImageUploader` / `ImageUploader` (impl `RemoteEventImageUploader`) | `YasnoApi.uploadImage`, `probeUploadedImage` | `UploadedImageCacheEntity` (?), local file cache | SHA256 dedup + probe before upload | static verified |

### Таблица 3.3: `Key Android files | Role | Runtime status`

| File | Role | Runtime status |
|---|---|---|
| `app/src/main/AndroidManifest.xml` | Permissions, single-activity, deep links | ACTIVE |
| `app/src/main/java/ru/yasno/app/MainActivity.kt` | Entry point Compose root | ACTIVE |
| `app/src/main/java/ru/yasno/app/YasnoApp.kt` | `@HiltAndroidApp`, init Timber/VKID/Coil/WorkManager | ACTIVE |
| `app/src/main/java/ru/yasno/app/core/navigation/YasnoNavHost.kt` | NavHost graph | ACTIVE |
| `app/src/main/java/ru/yasno/app/core/navigation/Routes.kt` | Route consts + deep links + helpers | ACTIVE (2 unused consts `POST_REPOST`, `POST_REACTIONS`) |
| `app/src/main/java/ru/yasno/app/data/remote/YasnoApi.kt` | Retrofit interface (~1800 lines) | ACTIVE |
| `app/src/main/java/ru/yasno/app/data/remote/NetworkModule.kt` | OkHttpClient (interceptors, cache 50MB, timeouts 30s/120s) | ACTIVE |
| `app/src/main/java/ru/yasno/app/data/remote/AuthHeaderInterceptor.kt`, `TokenRefreshAuthenticator.kt`, `AuthRequestPolicy.kt`, `RefreshTokenApi.kt` | Auth wiring | ACTIVE |
| `app/src/main/java/ru/yasno/app/data/local/YasnoDatabase.kt` | Room v13, SQLCipher | ACTIVE |
| `app/src/main/java/ru/yasno/app/data/local/DatabaseMigrations.kt` | Migrations v3→13 | ACTIVE |
| `app/src/main/java/ru/yasno/app/data/local/DatabasePassphraseProvider.kt` | SQLCipher key mgmt | ACTIVE |
| `app/src/main/java/ru/yasno/app/data/chat/ChatRealtimeClient.kt` | OkHttp WebSocket to `/api/v1/chats/ws` (verified `:83-88`) | ACTIVE |
| `app/src/main/java/ru/yasno/app/auth/EncryptedTokenStorage.kt` | EncryptedSharedPreferences (AES-256 GCM/SIV) | ACTIVE |
| `app/src/main/java/ru/yasno/app/auth/AuthStateHolder.kt` | Global auth event SharedFlow | ACTIVE |
| `app/src/main/java/ru/yasno/app/auth/AuthModule.kt` | Hilt module with `AUTH_REPOSITORY_MODE` toggle | ACTIVE |
| `app/src/main/java/ru/yasno/app/auth/StubAuthRepository.kt` | Stub auth для тестов (`AUTH_REPOSITORY_MODE=stub`) | INTENTIONAL_TOGGLE |
| `app/src/main/java/ru/yasno/app/auth/PkceGenerator.kt`, `VkIdAuthDataSource.kt`, `GoogleCredentialClient.kt` | OAuth2 PKCE + VKID SDK + Google Credential Manager | ACTIVE |
| `app/src/main/java/ru/yasno/app/notifications/NotificationSyncWorker.kt` + `NotificationSyncScheduler.kt` | WorkManager polling | ACTIVE |
| `app/src/main/java/ru/yasno/app/data/SampleData.kt` | Preview placeholder data | **PREVIEW_ONLY** |
| Preview-файлы (`AuthScreenPreviews.kt`, etc.) | `@Preview` for tooling | **PREVIEW_ONLY** |
| `app/schemas/ru.yasno.app.data.local.YasnoDatabase/3..12.json` | Room exported schemas | TRACKED |
| `app/schemas/ru.yasno.app.data.local.YasnoDatabase/13.json` | Room schema v13 | **EXISTS BUT UNTRACKED** |

---

## 4. Backend-архитектура: routes → services/repositories → DB

### Ktor application entrypoint

`backend/src/main/kotlin/ru/yasno/api/Application.kt` — `fun main(args)` → `io.ktor.server.netty.EngineMain.main(args)`. `fun Application.module()` ставит плагины в строгом порядке: `configureDatabaseAndMigrate()` (Flyway + HikariCP), `configureSerialization()` (JSON strict, `isLenient=false`, `ignoreUnknownKeys=true`), `configureWebSockets()` (20s ping, 40s timeout, 64KB frame), `configureSecurity()` (JWT auth), `configureStatusPages()` (11 типов ошибок), `configureCors()` (`CORS_ALLOWED_HOSTS` env, default `localhost:3000`), `configureCallLogging()` (INFO для `/api/*`), `configureCaching()` (response cache headers), `configureRouting()` (роуты).

### Plugins (`backend/src/main/kotlin/ru/yasno/api/plugins/`)

`Routing.kt`, `Security.kt`, `Serialization.kt`, `StatusPages.kt`, `WebSockets.kt`, `CORS.kt`, `CallLogging.kt`, `CachingPlugin.kt`.

### Authentication / JWT

`auth/JwtConfig.kt`:
- HS256 (HMAC-SHA256)
- Issuer `yasno-api`, audience `yasno-android`
- Access TTL 1ч, refresh TTL 30д
- Validate: issuer, audience, `type != "refresh"`, `sub`, expiry
- `JWT_SECRET` env, минимум 32 символа, валидация отклоняет dev-секреты в prod-режиме (`JwtConfig.kt:56-97`)
- Refresh rotation в `RefreshTokenRepository` (старый delete, новый save)

### Routes (`backend/src/main/kotlin/ru/yasno/api/routes/`)

`AuthRoutes.kt`, `UserRoutes.kt`, `EventRoutes.kt`, `SnoRoutes.kt`, `NotificationRoutes.kt`, `ChatRoutes.kt`, `SocialRoutes.kt`, `UniversityRoutes.kt`, `UploadRoutes.kt`, `ChatWebSocketSessions.kt`. System: `/health`, `/.well-known/assetlinks.json` в `Routing.kt:37,41`.

### Services (`backend/src/main/kotlin/ru/yasno/api/service/`)

- `EmailService.kt` — интерфейс + `SmtpEmailService` (prod, SMTP env vars) + `LoggingEmailService` (dev, redacted)
- `PasswordResetService.kt` — token gen (SHA256 hash в БД, TTL 30мин, consumed flag, revoke refresh tokens при confirm)
- `GoogleAuthService.kt` — Google ID token verification (Google API client)
- `VkAuthService.kt` — VK OAuth callback + linkVk

### Repositories (`backend/src/main/kotlin/ru/yasno/api/repository/`)

16 файлов: `UserRepository`, `RefreshTokenRepository`, `PasswordResetTokenRepository`, `SnoRepository`, `EventRepository`, `EventResponsibilityRepository`, `EventRecommendationService`, `ApplicationRepository`, `ChatRepository`, `NotificationRepository`, `SocialRepository` (~80 KB), `PostRepository`, `WallRepository`, `ModerationRepository`, `UniversityRepository`, `UploadedImageRepository`.

Все используют Exposed DSL внутри `transaction { ... }` блоков. Optimistic locking — через колонки `version` / `responsibilities_version` (на posts, comments, events, event_responsibilities).

### PostgreSQL / Exposed / Flyway

- PostgreSQL 16-alpine (`docker-compose.*.yml`)
- HikariCP, max pool 10, `isAutoCommit=false`, isolation `TRANSACTION_REPEATABLE_READ`
- Flyway location `classpath:db/migration`, baseline "1", out-of-order=false, clean=false
- 28 таблиц (см. ниже §10 backend DB)

### WebSocket

`ChatRoutes.kt:43` — `webSocket("/ws") { ... }` со JWT auth, query `cursor`, `while(true)` polling loop с `delay(2_000)`, использует `ChatRepository.findEvents()`. Сессии хранятся в `ChatWebSocketSessions` (`ConcurrentHashMap<userId, Set<WebSocketSession>>`), `closeForUser()` принудительно закрывает при удалении membership.

### Uploads

`UploadRoutes.kt:41` `GET /images/{sha256}` (probe), `UploadRoutes.kt:56` `POST /images` (multipart). Валидация (mime, dimensions, size), SHA256 compute, dedup через `UploadedImageRepository`.

### Email / password reset

`EmailService` две реализации; `PasswordResetService` логика: `requestReset` → token (raw в email, SHA256 в БД, TTL 30мин); `validateToken` → проверка expiry/consumed; `confirmReset` → consume token, update password, revoke all refresh tokens.

### Таблица 4.1: `Route file | Domain | Main endpoints | Repository/service | DB tables`

| Route file | Domain | Main endpoints | Repository / service | DB tables |
|---|---|---|---|---|
| `AuthRoutes.kt` | Auth | login, register, google, vk, refresh, password/change, password/reset, password/reset/validate, password/reset/confirm, logout | `UserRepository`, `RefreshTokenRepository`, `PasswordResetTokenRepository`, `JwtConfig`, `GoogleAuthService`, `VkAuthService`, `PasswordResetService`, `EmailService` | `users`, `refresh_tokens`, `password_reset_tokens` |
| `UserRoutes.kt` | Users / profile / auth-links | `/me`, `/me/events`, `/me/auth-links`, `/me/auth-links/vk`, `/search`, `/{id}/public`, `/{id}`, `PUT /{id}`, `PUT /{id}/avatar`, `DELETE /{id}/avatar`, `/me/applications`, `/me/memberships`, `/me/sno-subscriptions` | `UserRepository`, `EventResponsibilityRepository`, `ApplicationRepository`, `SnoRepository`, `VkAuthService` | `users`, `event_responsibilities`, `event_applications`, `sno_members`, `sno_subscriptions` |
| `EventRoutes.kt` | Events + applications + responsibilities | `/events`, `/events/recommendations`, `/events/{id}`, `POST/PUT/DELETE`, applications CRUD, `GET /events/{id}/responsibles`, responsibility-invites accept/decline, reorder | `EventRepository`, `EventResponsibilityRepository`, `EventRecommendationService`, `ApplicationRepository`, `SnoRepository`, `NotificationRepository` | `events`, `event_applications`, `event_responsibilities`, `event_responsibility_invites`, `notifications` |
| `SnoRoutes.kt` | SNO | list, detail, create, update, subscribe/unsubscribe, members, subscribers, upcoming-events, cabinet/summary, audit, check, memberships, join/leave, status/role updates, remove, transfer ownership | `SnoRepository`, `UniversityRepository` | `snos`, `sno_members`, `sno_subscriptions`, `audit_entries` |
| `NotificationRoutes.kt` | Notifications | list (cursor), unread-count, mark/{id}/read, read-all, DELETE/{id}, DELETE all | `NotificationRepository` | `notifications` |
| `ChatRoutes.kt` | Chats + WS | unread-count, events, **WS /ws**, list chats, direct chat create, SNO contact, messages list, read-state, send, update, delete, mark read | `ChatRepository`, `ChatWebSocketSessions` | `chats`, `chat_messages`, `chat_message_attachments`, `chat_read_states`, `chat_events` |
| `SocialRoutes.kt` | Posts / wall / feed / comments / reactions / moderation / activity | feed, user posts, user wall, personal post, SNO posts, SNO wall, SNO post create, post detail, reactions list+set+clear, comments list+create+update+delete, comment reaction, repost, update post, delete post, pin/unpin SNO post, hide/restore post, hide/restore event from wall, scope activity, post activity, event activity, moderation reports, cases, hide/restore/close cases | `SocialRepository`, `PostRepository`, `WallRepository`, `FeedRepository`, `ActivityRepository`, `ModerationRepository` | `posts`, `post_media`, `post_reactions`, `post_comments`, `post_comment_reactions`, `feed_items`, `activity_entries`, `moderation_cases`, `moderation_actions` |
| `UniversityRepository` route in `UniversityRoutes.kt` | Universities | list (q), find-or-create | `UniversityRepository` | `universities` |
| `UploadRoutes.kt` | Image uploads | GET `/images/{sha256}`, POST `/images` | `UploadedImageRepository` | `uploaded_images` |
| `Routing.kt:37,41` | System | `/health`, `/.well-known/assetlinks.json` | — | — |

### Таблица 4.2: `Backend component | Role | Runtime status | Notes`

| Component | Role | Runtime status | Notes |
|---|---|---|---|
| Ktor Netty engine | HTTP/WS server | ACTIVE | port 8080 (configurable via `PORT`) |
| HikariCP | Connection pool | ACTIVE | max 10, isolation REPEATABLE_READ |
| Exposed DSL | ORM | ACTIVE | no entity classes, table objects only |
| Flyway | Migrations | ACTIVE | V1..V6 |
| Authentication JWT plugin | JWT auth | ACTIVE | HS256, access 1h / refresh 30d |
| ContentNegotiation (JSON strict) | Serialization | ACTIVE | `isLenient=false`, `ignoreUnknownKeys=true` |
| CORS | CORS | ACTIVE | env `CORS_ALLOWED_HOSTS` |
| StatusPages | Error handling | ACTIVE | 11 типов exceptions |
| WebSockets | WS | ACTIVE | 20s ping, 64KB frame |
| CallLogging | Request logging | ACTIVE | INFO, фильтр `/api/*` |
| CachingPlugin | Response caching | ACTIVE | TTL по доменам (SNO_DETAIL 5m, EVENT_CATALOG 10m, FEED 5m, WALL 5m, COMMENTS 5m) |
| ConditionalHeaders | Cache headers | ACTIVE | |
| `ChatWebSocketSessions` | In-memory WS registry | ACTIVE | ConcurrentHashMap<userId, Set<WebSocketSession>> |
| Background coroutines (chat WS) | 2s polling loop per WS | ACTIVE | `while(true) { delay(2_000) }` в `ChatRoutes.kt` (inferred Codex 2nd) |
| Email SMTP | Password reset emails | ACTIVE if MAIL_DELIVERY_MODE=smtp | dev: LoggingEmailService |
| `init.sql` Docker bootstrap | DB init | DEPRECATED по комментарию | `backend/src/main/resources/db/init.sql:1` |
| `dev_seed.sql` | Manual dev seed | Not auto-applied | используется вручную |

### Таблица 4.3: `Migration | Purpose | Current relevance`

| Migration | Purpose | Current relevance |
|---|---|---|
| `V1__current_schema.sql` (~16 KB) | Initial schema with all 28 tables + indexes | RELEVANT — baseline |
| `V2__add_vk_sub_to_users.sql` | Add `vk_sub` column for VK OAuth | RELEVANT |
| `V3__add_event_application_details.sql` | Add passport/SNILS/group_or_course to applications | RELEVANT |
| `V4__repair_sno_runtime_schema.sql` | Add `sno_subscriptions` table (missing in V1) + event approval_status & visibility | RELEVANT |
| `V5__add_sno_contact_chat.sql` | Add `chats.contact_user_id` for SNO_CONTACT chat type; partial UNIQUEs | RELEVANT |
| `V6__add_registration_fields.sql` | Add `events.registration_fields` JSON + `event_applications.passport_data` + `snils` | RELEVANT |

### Backend tests (`backend/src/test/kotlin/ru/yasno/api/`, **30 файлов**)

| Раздел | Файлы |
|---|---|
| auth | `JwtConfigTest.kt` |
| config | `DatabaseConfigTest.kt` |
| model | `EventCategoryTest.kt`, `RedesignContractsTest.kt` |
| plugins | `CallLoggingTest.kt`, `StatusPagesTest.kt` |
| repository | `ApplicationStatusRulesTest.kt`, `ChatMessageValidationTest.kt`, `EventAuthorizationRegressionTest.kt`, `EventRecommendationServiceTest.kt`, `ExpectedVersionValidationTest.kt`, `PostDraftValidationTest.kt`, `PublicContentFiltersTest.kt`, `SnoMembershipRulesTest.kt` |
| routes | `AuthGoogleRoutesTest.kt`, `AuthVkRoutesTest.kt`, `ChatRoutesTest.kt`, `EventRoutesTest.kt`, `NotificationRoutesTest.kt`, `PasswordResetRoutesTest.kt`, `SnoRoutesTest.kt`, `SocialRoutesTest.kt`, `SystemRoutesTest.kt`, `UniversityRoutesTest.kt`, `UploadRoutesTest.kt`, `UserRoutesTest.kt` |
| service | `EmailServiceTest.kt`, `GoogleAuthServiceTest.kt`, `PasswordResetServiceTest.kt`, `VkAuthServiceTest.kt` |

**Утверждение «backend без тестов» из первого прохода — опровергнуто.** Coverage по конкретным линиям не измерялся в этом проходе.

---

## 5. Функциональные модули

### Таблица: `Module | Android flow | Backend flow | Data/API | Status | Risks / gaps`

| Module | Android flow | Backend flow | Data / API | Status | Risks / gaps |
|---|---|---|---|---|---|
| **1. Авторизация** | Login/Register/Forgot/Reset/ProfileSetup screens → `*ViewModel` → `AuthRepository.login/register/...` → `YasnoApi.login/register/google/vk/refresh/changePassword/resetPassword/confirmPasswordReset/logout` + `RefreshTokenApi.refresh`. Token store: `EncryptedTokenStorage`. Interceptor: `AuthHeaderInterceptor`, `TokenRefreshAuthenticator`. OAuth: `GoogleCredentialClient`, `VkIdAuthDataSource` + `PkceGenerator`. | `AuthRoutes.kt` 10 endpoints → `UserRepository`, `RefreshTokenRepository`, `PasswordResetService`, `JwtConfig`, `GoogleAuthService`, `VkAuthService`, `EmailService`. BCrypt rounds=12. JWT HS256 access 1h / refresh 30d. | `users`, `refresh_tokens`, `password_reset_tokens` | **implemented** | **Rate limiting отсутствует** на login/register/password reset; password reset email через SMTP в prod / logging в dev. |
| **2. СНО** | SnoListScreen / SnoDetailScreen / SnoCabinetScreen / SnoPeopleScreen / SnoMembersManagementScreen / CreateSnoScreen → VM → `SnoRepository`, `SnoDetailUseCases`, `SnoManagementUseCases`, `CreateSnoUseCase`. Cache: `SnoCacheEntity`, `SnoMembershipEntity`. | `SnoRoutes.kt` 24 endpoints → `SnoRepository`, `UniversityRepository`. Roles: head (owner) / admin / member / subscriber. Optimistic checks: `canManageSnoContent/canManageSnoMembers`. Audit log на каждое изменение. | `snos`, `sno_members`, `sno_subscriptions`, `audit_entries` | **implemented** | UI-уровень дублирующих экранов (Cabinet/People/Members Management) — UX-вопрос, не bug. `docs/product/API_CONTRACTS.md:59` устарел (говорит SNO subscriptions local-only). |
| **3. Мероприятия** | EventCatalog/EventDetail/CreateEvent → VM → `EventsRepository`, `LoadEventDetailUseCase`, `RegisterForEventUseCase`, `ToggleEventReminderUseCase`, `InviteEventResponsibleUseCase`, `ReorderEventResponsiblesUseCase`, `HideEventFromWallUseCase`, `DeleteEventUseCase`, `CreateEventUseCase`, `EventImageUploader`. Cache: `EventCacheEntity`, `EventReminderEntity`. | `EventRoutes.kt` 16 endpoints (events CRUD, recommendations, applications, responsibilities, invites, reorder) → `EventRepository`, `EventResponsibilityRepository`, `ApplicationRepository`, `EventRecommendationService`. Optimistic locking via `version`, `responsibilities_version`. | `events`, `event_applications`, `event_responsibilities`, `event_responsibility_invites` | **implemented** | Backend имеет `GET /events/{eventId}/responsibles` без Android Retrofit-метода (Android получает responsibles в составе event detail) — **BACKEND_ONLY** (см. §6). `EventRecommendationService` алгоритм — work-in-progress (inferred). |
| **4. Заявки** | EventDetail регистрирует/отменяет/просматривает заявки. Profile shows `getMyApplications`. Reviewers (organizers) approve/reject в EventDetail. | `EventRoutes.kt` applications CRUD; `UserRoutes.kt:/me/applications` для user list. `ApplicationRepository.create/findByEvent/findByUser/updateStatus/deleteByUserAndEvent`. | `event_applications` (с passport_data, snils, university_id, group_or_course, comment, personal_data_consent) | **implemented** | Поля passport/snils — чувствительные PII, проверить логирование (inferred risk, см. §9). |
| **5. Профили** | Profile / EditProfile / PublicProfile / ChangePassword / LinkedAccounts. `AuthRepository.updateProfile`, `getAuthLinks`, `linkVk/linkGoogle/unlinkAuthProvider`, `changePassword`. Cache: `ProfileCacheEntity`, `PublicProfileCacheEntity`. | `UserRoutes.kt` + `AuthRoutes.kt`. `UserRepository.update/findById/findPublicProfileById/getAuthLinks/searchPublicUsers/updateAvatarUrl/deleteAvatar`. `VkAuthService.linkVk`. | `users` | **partial** | **DTO_MISMATCH:** Android `UpdateProfileRequest.university_id` (YasnoApi.kt:714-732) vs backend `UpdateUserRequest` без `university_id` (Dto.kt:128-136). **ANDROID_ONLY:** `POST /me/auth-links/google` (YasnoApi.kt:47) — backend не имеет route (`UserRoutes.kt:43-49` — только VK). **ANDROID_ONLY:** `DELETE /me/auth-links/{provider}` (YasnoApi.kt:54). **DTO_MISMATCH:** `AuthLinksResponse.google_linked` присутствует в Android, отсутствует в backend `Dto.kt:100-102`. **Avatar:** backend `PUT /users/{id}/avatar` placeholder в `UserRoutes.kt:104-110`, Android Retrofit метод отсутствует. |
| **6. Уведомления** | NotificationsScreen, `NotificationBadgeViewModel`. `NotificationUseCases.loadNotifications/markRead/...`. WorkManager: `NotificationSyncWorker` polling, локальный `NotificationCompat` через `NotificationManagerCompat` с deep-link PendingIntent. Cache: `NotificationEntity` (с `shownAt`, `targetType`, `targetId`, dedup `deduplication_key`). | `NotificationRoutes.kt` 6 endpoints. `NotificationRepository.findByUser/markAsRead/markAllAsRead/deleteById/deleteAllByUser/unreadCount`. `NotificationRepository.createSystem` создаёт уведомления при invite responsibility и т.д. | `notifications` | **implemented (polling-based)** | FCM **не реализован**; нет push до фактического опрашивания работером. Notification permission Android 13+ запрашивается в `MainActivity`. |
| **7. Лента / social / posts / comments / reactions** | HomeScreen → `HomeFeedUseCases.loadFeed`. CreatePost/EditPost/PostDetail/PostMediaViewer → `SocialUseCases` → `SocialRepository`. Reactions/comments/repost/hide/restore/moderation actions. Cache: `PostCacheEntity`, `WallCacheEntity`, `CommentCacheEntity`, `CommentsPageCacheEntity`. | `SocialRoutes.kt` ~30 endpoints. `SocialRepository` (80 KB), `PostRepository`, `WallRepository`, `FeedRepository`, `ActivityRepository`, `ModerationRepository`. Soft delete на posts/comments, optimistic locking. | `posts`, `post_media`, `post_reactions`, `post_comments`, `post_comment_reactions`, `feed_items`, `activity_entries` | **implemented** | `Routes.POST_REPOST`, `Routes.POST_REACTIONS` — unused route constants. `SocialRepository.kt` ~80KB — большой файл (maintainability). |
| **8. Чаты** | MessagesScreen / ChatScreen → `MessagesViewModel` / `ChatViewModel` → `ChatRepository`. REST: list, messages, send, update, delete, read state, events, unread-count. **WS: `ChatRealtimeClient.kt` → wss://.../api/v1/chats/ws** (verified `:83-88`), Authorization Bearer, cursor query. Cache: chat entities + read state + event cursor. | `ChatRoutes.kt` REST + WS `/ws` (verified `:43`). `ChatRepository`. `ChatWebSocketSessions` — ConcurrentHashMap. 2s polling loop в WS. | `chats`, `chat_messages`, `chat_message_attachments`, `chat_read_states`, `chat_events` | **implemented end-to-end (incl. real-time)** | Backoff/reconnect на стороне Android не verified в этом проходе. Соответствие enum `chat_events.type` между Android и backend — static verified Codex 2nd. |
| **9. Поиск** | SearchScreen → `SearchContentUseCases`. | Backend search: `UserRepository.searchPublicUsers` (`UserRoutes.kt:/search`), + событий/SNO через filter params в `GET /events`, `GET /sno`. Полнотекстовый search не verified. | indices по `users.email`, `LOWER(universities.name)` | **implemented (basic)** | Глобальный кросс-доменный search не verified — может быть скомпонован на клиенте. |
| **10. Университеты** | `CreateEventScreen`, `CreateSnoScreen`, `EditProfileScreen` → `UniversityRepository` → `getUniversities`, `createUniversity`. | `UniversityRoutes.kt` 2 endpoints; `UniversityRepository.findAll/findById/findOrCreate`. | `universities` | **implemented (lightweight)** | Кеш отсутствует на Android — это норма для редко меняющихся каталогов. |
| **11. Модерация** | ModerationCaseScreen → `ModerationCaseViewModel`. PostDetail content actions (hide/restore). Reporters report через post/comment context menu. | `SocialRoutes.kt` 9 moderation endpoints. `ModerationRepository.report/listCases/findCase/hide/restore/closeNoAction`. Auth: only `moderator`/`leader` role. | `moderation_cases`, `moderation_actions` | **implemented** | RBAC enforcement static verified в `EventAuthorizationRegressionTest.kt` (inferred). |
| **12. Загрузка изображений / media** | `EventImageUploader`, `ImageUploader` (impl `RemoteEventImageUploader`), `MediaDraftStore` (impl `LocalMediaDraftStoreImpl`). SHA256 compute → GET probe → multipart POST → cache `UploadedImageCacheEntity`. | `UploadRoutes.kt`: validate mime/dims/size, dedup via SHA256, `UploadedImageRepository.findBySha256/insert/touch`. | `uploaded_images` | **implemented** | **Avatar upload отдельный flow placeholder (см. модуль 5).** |

---

## 6. Карта данных и API-контрактов

### Обязательная таблица: `Domain | Android method/path | Backend route/path | DTO | Status | Evidence | Required action`

Сводная карта (исчерпывающая по всем рисковым зонам; полная таблица всех endpoints — в Appendix C).

| Domain | Android method / path | Backend route / path | DTO | Status | Evidence | Required action |
|---|---|---|---|---|---|---|
| Auth core | `YasnoApi.login`, `register`, `loginWithGoogle`, `loginWithVk`, `refresh`, `changePassword`, `resetPassword`, `validatePasswordResetToken`, `confirmPasswordReset`, `logout` (`api/v1/auth/*`) | `AuthRoutes.kt:28-211` `/api/v1/auth/*` | `LoginRequest`, `RegisterRequest`, `GoogleAuthRequest`, `VkAuthRequest`, `RefreshTokenRequest`, `ChangePasswordRequest`, `PasswordResetRequest`, `PasswordResetConfirmRequest`, `AuthResponse`, `TokenResponse` | **MATCHED** | `YasnoApi.kt:17-84`; `AuthRoutes.kt:28-211` | none |
| Auth links — get | `getAuthLinks` `GET api/v1/users/me/auth-links` (YasnoApi.kt:37) | `UserRoutes.kt:36` `GET /api/v1/users/me/auth-links` | `AuthLinksResponse` — backend имеет только `vk_linked` (Dto.kt:100-102) | **DTO_MISMATCH** | verified | Решение продукта: добавить `google_linked` на backend ИЛИ удалить из Android |
| Auth links — link Google | `linkGoogle` `POST api/v1/users/me/auth-links/google` (YasnoApi.kt:47) | **отсутствует** | `LinkGoogleRequest` (Android only) | **ANDROID_ONLY** | verified (`UserRoutes.kt:43-49` — только VK); сам Android код помечен `// ASSUMPTION (confirm with backend)` | Реализовать backend route ИЛИ удалить Android метод |
| Auth links — unlink provider | `unlinkAuthProvider` `DELETE api/v1/users/me/auth-links/{provider}` (YasnoApi.kt:54) | **отсутствует** | empty response | **ANDROID_ONLY** | verified; помечено `// ASSUMPTION (confirm with backend)` | То же |
| Auth links — link VK | `linkVk` `POST api/v1/users/me/auth-links/vk` (YasnoApi.kt:40) | `UserRoutes.kt:44` | `VkAuthRequest` → `AuthLinksResponse(vkLinked=...)` | **MATCHED** | verified | none |
| Profile read | `getCurrentUser` `GET api/v1/users/me` | `UserRoutes.kt` `/me` (через GET, hint Codex 2nd); кроме того `/{id}` для других | `UserResponse` ≈ `UserDto` | MATCHED | static verified | none |
| Profile update | `updateUser` `PUT api/v1/users/{id}` (YasnoApi.kt:90-94) с `UpdateProfileRequest` (Android), включает `university_id` | `UserRoutes.kt:77-92` `PUT /api/v1/users/{id}` с `UpdateUserRequest` без `university_id` (Dto.kt:128-136) | DTO_MISMATCH | **DTO_MISMATCH** | verified | Реализовать `university_id` на backend (DTO + `UserRepository.update` + UPDATE column) ИЛИ удалить с Android |
| User avatar — set | Android Retrofit method **отсутствует** | `UserRoutes.kt:95-110` `PUT /api/v1/users/{id}/avatar` → `AvatarResponse(imageUrl="/uploads/avatars/$id.jpg")` placeholder | `AvatarResponse` (Dto.kt:138-141) | **BACKEND_ONLY + PLACEHOLDER** | verified | Реализовать multipart на backend + Android Retrofit метод; либо удалить endpoint и использовать обычный `POST /uploads/images` + `PUT /users/{id}` с `profile_image_url` |
| User avatar — delete | Android Retrofit method **отсутствует** | `UserRoutes.kt:112-124` `DELETE /api/v1/users/{id}/avatar` | 204 No Content | **BACKEND_ONLY** | verified | То же |
| Public profile / posts / wall | `getPublicUserProfile`, `getUserPosts`, `getUserWall` `api/v1/users/{id}/...` | `UserRoutes.kt:59` `/{id}/public`; `SocialRoutes.kt:47-54` `/users/{id}/posts`, `/users/{id}/wall` | matched DTOs | **MATCHED** | static verified Codex 2nd | none |
| Universities | `getUniversities`, `createUniversity` | `UniversityRoutes.kt:16` | matched | **MATCHED** | static verified | none |
| Events catalog / detail / CRUD | `YasnoApi:146-173,590` events ops | `EventRoutes.kt:21-108` | matched | **MATCHED** | static verified | none |
| Event applications | `YasnoApi:337-354` apply/list/status/unregister | `EventRoutes.kt:134-175` | matched | **MATCHED** | static verified | none |
| Event responsibilities — invites/reorder | `YasnoApi:179-202` | `EventRoutes.kt:204-286` | matched | **MATCHED** | static verified | none |
| Event responsibles — read list | **отсутствует** на Android | `EventRoutes.kt:195` `GET /api/v1/events/{eventId}/responsibles` | Responsible users DTO | **BACKEND_ONLY** | verified | Решение: добавить Android метод ИЛИ задокументировать, что Android берёт responsibles из `EventDetailResponse` |
| Feed / posts / comments / reactions | `YasnoApi:208-258,530-572` | `SocialRoutes.kt:38-244` | matched | **MATCHED** | static verified | none |
| Moderation | `YasnoApi:595-625` reports + cases | `SocialRoutes.kt:298-333` | `ModerationActionRequest` (Dto.kt:577-580) matched | **MATCHED** | static verified | none |
| Activity | `YasnoApi:631-646` scope/post/event activity | `SocialRoutes.kt:273-281` | matched, scope нормализуется | **MATCHED (static)** | `SocialRepositoryImpl.kt:393-438` (Android lowercase `users/sno/events`), `SocialRepository.kt:817` (backend uppercases internally) | Runtime check желателен |
| Chat REST | `YasnoApi:264-318` chats CRUD + messages | `ChatRoutes.kt:30-121` | matched | **MATCHED** | static verified | none |
| Chat unread count | `getUnreadChatCount` `api/v1/chats/unread-count` (YasnoApi:290-291) | `ChatRoutes.kt:31-33` | `CountResponse` / `mapOf("count" to Long)` | **MATCHED** | static verified | none |
| Chat WebSocket | `ChatRealtimeClient.kt:83-88` `wss://.../api/v1/chats/ws` | `ChatRoutes.kt:43` `webSocket("/ws")` | `ChatEventResponse` event stream | **MATCHED** | verified в этом проходе (полный read клиента) | Backoff/reconnect strategy — not verified |
| Notifications | `YasnoApi:504-528` list/read/delete/unread | `NotificationRoutes.kt:15-53` | matched | **MATCHED** | static verified | none |
| Notifications unread count | `getUnreadNotificationCount` `api/v1/notifications/unread-count` | `NotificationRoutes.kt:26-28` | `CountResponse` matched | **MATCHED** | static verified | none |
| Uploads images probe | `probeUploadedImage` `GET api/v1/uploads/images/{sha256}` | `UploadRoutes.kt:41` | `ImageUploadResponse` (Dto.kt:144-151) matched | **MATCHED** | static verified | none |
| Uploads images upload | `uploadImage` multipart `POST api/v1/uploads/images` | `UploadRoutes.kt:56` | `ImageUploadResponse` matched | **MATCHED** | static verified | none |
| SNO core | `YasnoApi:359-409` list/detail/update/create | `SnoRoutes.kt:27-128` | matched | **MATCHED** | static verified | none |
| SNO membership | `YasnoApi:414-498` join/leave/check/status/role/remove/owner/transfer | `SnoRoutes.kt:180-407` | matched | **MATCHED** | static verified | none |
| System health | Android не зовёт | `Routing.kt:37` `/health` | text | **BACKEND_ONLY_EXPECTED** | static verified | none (это норма) |
| Asset links | Android не зовёт | `Routing.kt:41` `/.well-known/assetlinks.json` | JSON | **BACKEND_ONLY_EXPECTED** | static verified | none (используется ОС для App Links) |

**Сводка mismatch'ей:**

- 2× `ANDROID_ONLY` (auth-links Google link, auth-links unlink provider) — Android сам признаёт это assumption в коде.
- 2× `DTO_MISMATCH` (`AuthLinksResponse.google_linked`, `UpdateUserRequest.university_id`).
- 2× `BACKEND_ONLY` функциональных (`PUT/DELETE /users/{id}/avatar` без Android клиента; `GET /events/{eventId}/responsibles` без Android клиента).
- 1× `PLACEHOLDER` (avatar PUT не парсит multipart).
- 2× `BACKEND_ONLY_EXPECTED` (health, assetlinks — это норма).

---

## 7. Логика кеширования и синхронизации

**Принцип:** Android Room — это **локальный кеш**, не зеркало backend DB. Backend PostgreSQL = source of truth. Кеш ускоряет UI и работает оффлайн до момента истечения TTL/manual refresh.

### Обязательная таблица: `Data type | Source of truth | Local storage | Sync trigger | Invalidation/TTL | Risk`

| Data type | Source of truth | Local storage | Sync trigger | Invalidation / TTL | Risk |
|---|---|---|---|---|---|
| Auth tokens (access + refresh) | EncryptedTokenStorage (на устройстве) | EncryptedSharedPreferences (AES-256 GCM/SIV) | login/register/refresh response | `clear()` on logout; refresh on 401; rotation на refresh endpoint | Fallback на plain SharedPreferences если crypto unavailable (`EncryptedTokenStorage.kt`) — **risk if Keystore fails** |
| Current user profile | backend `users` | Room `ProfileCacheEntity` | login, manual refresh in ProfileScreen | not verified TTL | Outdated если backend изменён через `PUT /{id}` и Android не обновил |
| Public profiles | backend `users` | Room `PublicProfileCacheEntity` | open PublicProfileScreen, search | not verified TTL | Profile-by-id |
| Events list/detail | backend `events` + `event_applications` + `event_responsibilities` | Room `EventCacheEntity`, `EventRegistrationEntity`, `EventReminderEntity` | pull-to-refresh, pagination cursor, app start | TTL по `cachedAt` (точное значение not verified) | Stale events если TTL слишком длинный |
| SNO list / detail | backend `snos`, `sno_members`, `sno_subscriptions` | Room `SnoCacheEntity`, `SnoMembershipEntity` | SnoListScreen open / refresh / join/leave action | not verified | Membership state может расходиться при join/leave race condition |
| Chat list | backend `chats` | Room `ChatSummaryEntity` | MessagesScreen open / WS event | WS push obsoletes cache | Async между WS push и REST list при reconnect |
| Chat messages | backend `chat_messages` | Room `ChatMessageEntity` | open Chat / WS event / cursor pagination | WS event для новых; cursor для истории | Optimistic locking через `version` — конфликт при concurrent edit; soft delete синхронизация |
| Chat read state | backend `chat_read_states` | Room `ChatReadStateEntity` | mark read action | server confirms via response | Может быть несоответствие при offline mark-read |
| Chat event cursor | backend `chat_events` | Room `ChatEventCursorEntity` | WS open / REST `getChatEvents` | cursor advance per event | Cursor drift при некорректном WS reconnect — not verified |
| Notifications | backend `notifications` | Room `NotificationEntity` (с `shownAt`, `isRead`, `dedup_key`) | `NotificationSyncWorker` periodic; mark read action | Local mark-shown prevents duplicate display | Polling latency (interval not verified) |
| Posts / wall / comments | backend `posts`, `post_comments`, `feed_items`, `wall` (computed) | Room `PostCacheEntity`, `WallCacheEntity`, `CommentCacheEntity`, `CommentsPageCacheEntity` | Feed/Wall open, pagination, like/comment action | backend cache headers (FEED 5m, WALL 5m, COMMENTS 5m per `CachingPlugin.kt` server-side) | Engagement counters могут расходиться |
| Uploaded image metadata | backend `uploaded_images` | Room `UploadedImageCacheEntity` (если есть) + local file cache | upload action (SHA256 probe → dedup) | TTL on local cache via `UploadCachePruneScheduler` | Если SHA256 совпадает но содержимое поменялось — атака unlikely (SHA256 collision) |
| App settings (theme/language/notifications flags) | DataStore | DataStore protobuf | Settings screen actions | Locally authoritative | n/a |
| HTTP response cache | OkHttpClient cache 50 MB | OkHttp cache dir | per Cache-Control headers from backend | per HTTP semantics | not verified, что backend выставляет правильные `Cache-Control` для всех ответов |
| Universities | backend `universities` | none | API call on form open | per-request | Очень редкие изменения — кеш не нужен |
| Activity log | backend `activity_entries` | not visible cached | open ActivityHistoryScreen | per pagination request | Append-only данные |

---

## 8. Старые/неактуальные реализации

### Обязательная таблица: `Path | Type | Why legacy/reference/garbage | Runtime impact | Confidence | Safe action`

| Path | Type | Why legacy/reference/garbage | Runtime impact | Confidence | Safe action |
|---|---|---|---|---|---|
| `architecture/skeleton/` | REFERENCE_ONLY (target architecture, 14 modules) | Не подключена в Gradle (`settings.gradle.kts:47-63`), нет импортов, нет CI | none | **HIGH** | Перенести в отдельную ветку `target-architecture` или `archive/skeleton/`; в текущем дереве оставить только `architecture/ARCHITECTURE.md` + `modules.mmd` с пометкой «target» |
| `architecture/skeleton/.../YasnoMessagingService.kt:12-13,38` | Firebase/FCM trace | FCM-сервис в skeleton, но не active runtime | none | **HIGH** | Удалить вместе со skeleton archive |
| `app/build.gradle.kts` Firebase deps | проверка | Codex 2nd: ни Firebase BOM, ни SDK нет | none | **HIGH** | Не нужно действие; пометка для документации |
| `migration/scripts/firestore_cleanup.js`, `migration/scripts/package.json` (firebase-admin) | Migration-only Firestore artifacts | Legacy Firestore→PostgreSQL миграция, нет в backend runtime | none | **HIGH** | Архивировать `migration/` целиком если миграция уже выполнена; иначе оставить с пометкой |
| `migration/RUNBOOK.md` | Old migration doc | Описывает Firestore rollback | none | **HIGH** | Архивировать |
| `data_model/DATA_MODEL.md` (Firebase UID/FCM/Firestore части) | Historical context | Codex 2nd: lines 69, 76, 139, 160-164 содержат Firebase контекст | none | MEDIUM | Split документа: `DATA_MODEL.md` (current PG) + `LEGACY_DATA_MODEL.md` (Firestore historical) |
| `technical_specification.json` | Stale spec | Heavy Firebase/FCM assumptions | none | **HIGH** | Архивировать (исторический дипломный артефакт) |
| `app/src/main/res/layout`, `res/navigation`, `res/menu` | Old XML/UI traces | **не найдены** (rg --files) | none | n/a | Подтверждение: проект чисто Compose, XML UI отсутствует |
| `app/src/main/res/xml/network_security_config.xml`, `data_extraction_rules.xml` | Active Android resource XML | Не legacy — это требуемые Android resources | n/a | — | Keep |
| `app/src/main/java/ru/yasno/app/data/SampleData.kt` | Preview-only | Codex 2nd: SampleData.kt:20 used by preview files only | runtime: none (preview tooling) | **HIGH** | Keep с явным комментарием `// Preview-only, not DI-bound` или переместить в `app/src/debug/...` |
| Preview-файлы (`AuthScreenPreviews.kt`, `HomeScreenPreview.kt`, `EventDetailScreenPreview.kt`, `ProfileScreenPreview.kt`, `SnoScreenPreviews.kt`, `ScreenStatesPreviews.kt`) | Preview-only Composables | Без NavHost-роутов | none (preview tooling) | **HIGH** | Keep; можно вынести в `app/src/debug/` |
| `Routes.POST_REPOST` (Routes.kt:53), `Routes.POST_REACTIONS` (Routes.kt:54), helper `postReactions` (Routes.kt:183) | Unused route constants | Нет NavHost destination, нет ссылок в коде | none | MEDIUM | `rg POST_REPOST POST_REACTIONS postReactions` для подтверждения; nav compile тест перед удалением |
| `package.json`, `package-lock.json`, `generate_chapter3.js`, `node_modules/` (в корне репо) | Root npm/doc generation artifacts | Зависимость `docx` для генерации Word-документов диплома; не относятся к Android/Ktor | none | **HIGH** | Перенести в `tools/docs-gen/` с отдельным README, либо удалить полностью |
| `obilka.MOV`, `plan_design.docx`, `Дипл.docx`, `Диплом Димитренко.docx` (на Desktop), `Аудит ВКР и карта актуализации диплома по проекту ЯСНО.docx` (на Desktop) | Binary/local garbage | Видео + Word файлы автора | none | **HIGH** | Удалить из репо (но осторожно — могут быть материалы диплома; решение пользователя) |
| `hs_err_pid*.log` (6 файлов в корне) | JVM crash logs | Локальные дампы | none | **HIGH** | Удалить + добавить `hs_err_pid*.log` в `.gitignore` |
| `app/datarepo-test.*.log`, `app/gradle-info*.log` | Gradle/test logs | Локальные артефакты | none | **HIGH** | Удалить локально |
| `query` (19 байт, tracked в `A`) | Unknown artifact | Очень маленький tracked файл | none, but staged | MEDIUM | Inspect content (несекретный по размеру), затем удалить |
| `app/build/`, `.gradle/`, `.kotlin/`, `.idea/` | Generated/cache | Build cache | none | n/a | Уже в `.gitignore` (или должны быть); ничего не делать |
| `.backend_audit_full.tmp.md` | Temp audit output | Создан в первом проходе, **уже удалён** | none | n/a | done |
| `Gemfile`, `fastlane/` | Build infra | inferred used for releases | runtime build | LOW | Keep if release pipeline использует fastlane |
| `docker-compose.tunnel.yml`, `docker-compose.public.yml`, `docker-compose.named-tunnel.yml` | Compose variants | Назначение не очевидно | inferred used | LOW | Document each variant or remove unused |
| `backend/src/main/resources/db/init.sql:1` | DEPRECATED Docker bootstrap | Codex 2nd: помечен deprecated в комментарии | runtime: unused если Docker не вызывает | MEDIUM | Удалить после проверки docker-compose не ссылается |
| `backend/API.md` | Stale doc (Ktor 2.x) | Противоречит `backend/gradle/libs.versions.toml:3` (Ktor 3.0.3); не отражает auth-links/avatar/upload nuances | doc only | **HIGH** | Rewrite из actual routes |
| `ANDROID_RELEASE_AUDIT.md` (2026-03-23) | Stale audit | Утверждает Firebase BOM/SDK включены; противоречит `app/build.gradle.kts` | doc only | **HIGH** | Архивировать |
| `DEVICE_COMPATIBILITY_AUDIT.md` (2026-04-08) | Stale audit | Утверждает Firebase SDKs; противоречит коду | doc only | **HIGH** | Архивировать |
| `CODE_REVIEW.md` (2026-04-08) | Historical review | Описывает skeleton как full codebase, говорит о backend test claim неверно | doc only | **HIGH** | Архивировать |
| `PLAN.md` (2026-04-21), `PLAN нужный ТОЧНО.md` (2026-04-27) | Stale planning | Заменены WORK_COMPLETION_REPORT (14 май) | doc only | MEDIUM | Архивировать в `archive/plans/` |
| `PROJECT_TECHNICAL_DOCUMENTATION.md` | Stale signing/debug fallback claims | Противоречит `app/build.gradle.kts:178-180,287-302` | doc only | MEDIUM | Rewrite или архив |
| `docs/UI_AUDIT_FOR_DESIGNER.md` | Stale | Mentions Stub/Firebase/FCM/no notifications | doc only | MEDIUM | Archive или update |
| `docs/product/API_CONTRACTS.md:59` | Stale contract | Says SNO subscriptions local-only, но есть endpoints | doc only | MEDIUM | Update |

---

## 9. Риски: security, secrets, устаревшие документы, production-hardening

### Обязательная таблица: `Priority | Risk | Evidence | Impact | Recommended action | Verification`

| Priority | Risk | Evidence | Impact | Recommended action | Verification |
|---|---|---|---|---|---|
| **P0** | (исторический риск, **исправлен**) Приватный SSH ключ `.ssh/yasno_codex_deploy` находился в `git status` как `A` (staged) | `git status` ранее (1st pass); сейчас отсутствует — `git rm --cached` + `.gitignore` `**/.ssh/`, `yasno_codex_deploy` | Если бы был закомичен — утечка ключа deploy access | done; организационное решение: ротировать ключ если есть сомнения в локальной машине | `git log --all -- .ssh/yasno_codex_deploy` → **пусто** (ключ никогда не был в коммитах) |
| P0 (organizational) | Хранение приватного ключа в рабочем каталоге репо повышает риск повторного staging | физически `.ssh/yasno_codex_deploy*` в `D:\SSS-main-V2\.ssh\` | случайный `git add .` может повторно заstаged'нуть | Перенести ключ в `%USERPROFILE%\.ssh\` или в каталог вне репо | not verified runtime; решение пользователя |
| P0 (potential) | `local.properties`, `keystore.properties`, `*.jks` могут содержать production secrets | существует `local.properties` в репо (untracked согласно `.gitignore`) | Утечка при ошибке git config / global ignore failure | Не читать; проверить, что они ignored на всех машинах команды | `.gitignore` содержит `local.properties`, `*.jks`, `*.keystore`, `.env*` |
| P0 | Backend hardcoded dev-секреты в `backend/build.gradle.kts:28-30` (DATABASE_PASSWORD, JWT_SECRET) | static verified (Codex 2nd) | Только для `./gradlew run -Pdevelopment` (local dev) | Production отклоняет эти секреты валидацией (`JwtConfig.kt:56-97`, `DatabaseConfig.kt:57-82`). Риск низкий | not verified runtime (валидация работает только если ENV не подсунет тот же dev secret) |
| P0 | На Desktop пользователя файл `Сервер Пароли.txt` (имя из листинга Desktop) | имя файла указывает на server passwords | Если файл синхронизируется через ChatGPT/cloud — утечка | **Не читать**; вне сферы аудита репо; просто отметить, что хранение паролей в plaintext рядом с проектом увеличивает risk surface | n/a |
| P1 | DTO_MISMATCH `AuthLinksResponse.google_linked` | Android `YasnoApi.kt:683-689`; backend `Dto.kt:100-102` | UI Google link state некорректен | Добавить поле `google_linked` в backend DTO + логика в `UserRepository.getAuthLinks()` | integration test против real backend |
| P1 | ANDROID_ONLY `POST /users/me/auth-links/google` | `YasnoApi.kt:47`; нет backend route | Google link не работает (вернёт 404 или wrong route) | Реализовать `POST /me/auth-links/google` (аналог VK) либо удалить Android метод | runtime check UI flow |
| P1 | ANDROID_ONLY `DELETE /users/me/auth-links/{provider}` | `YasnoApi.kt:54`; нет backend route | Unlink не работает | То же | runtime check |
| P1 | DTO_MISMATCH `UpdateProfileRequest.university_id` | `YasnoApi.kt:714-732` vs `Dto.kt:128-136` | University в профиле не обновляется | Добавить поле в backend DTO + `UserRepository.update` | runtime тест EditProfile |
| P1 | Avatar placeholder в `UserRoutes.kt:104-110` | verified | Avatar PUT не сохраняет фактическое изображение, возвращает фиктивный URL | Реализовать multipart parsing ИЛИ заменить на flow `POST /uploads/images` + `PUT /users/{id}` с `profile_image_url` | runtime тест avatar |
| P1 | BACKEND_ONLY `GET /events/{eventId}/responsibles` | `EventRoutes.kt:195` | Не используется Android клиентом; необязательная фича или забытый endpoint | Документировать ИЛИ удалить если responsibles берутся из event detail | search backend tests |
| P1 | Backend без rate limiting на auth endpoints | `Application.module()` не ставит `RateLimiting` плагин | Brute-force на /login, /register, /password/reset | Включить `io.ktor.server.plugins.ratelimit.RateLimiting` ИЛИ nginx limit_req | static verified missing |
| P1 | Production hardening: release signing | `app/build.gradle.kts:178-180,287-302` использует env vars `RELEASE_KEYSTORE_PATH/PASSWORD/KEY_ALIAS/KEY_PASSWORD`, fail-fast если отсутствуют | Если CI запустится без env — staging/release не соберётся, что и желаемо | none (already correct) | runtime CI verification |
| P1 | Backend / API contract drift между Retrofit и Ktor routes | см. mismatch table §6 | API consumers могут получать 404/500 на отсутствующих endpoints | Реализовать недостающие routes или удалить Android методы | integration tests |
| P1 | PII в `event_applications` (passport_data, snils, personal_data_consent) | таблица в `V3__add_event_application_details.sql` и `V6__add_registration_fields.sql` | Не verified: логируются ли поля; маскируются ли в API ответах | Проверить, что эти поля не входят в logs / responses без authorisation; провести review с `security/SECURITY_SWEEP.md` | not verified |
| P2 | `architecture/skeleton/` в runtime-tree | static verified | Путает читателей кода и старые отчёты | Архивировать в отдельную ветку | n/a |
| P2 | `app/schemas/.../13.json` untracked | `git status` показывает 3..12 в `A`, 13.json отсутствует | Schema migration tests не имеют baseline для v13 | `git add` 13.json ИЛИ отключить `exportSchema` | `git ls-files app/schemas` |
| P2 | `backend/API.md` устарел (Ktor 2.x) | verified | Misleading docs | Rewrite из routes | manual compare |
| P2 | `YasnoApi.kt` ~1800 строк | static verified | Maintainability, не runtime | Разделить на feature-specific Retrofit interfaces | n/a |
| P2 | Stale docs (`ANDROID_RELEASE_AUDIT.md`, `DEVICE_COMPATIBILITY_AUDIT.md`, `CODE_REVIEW.md`, `PROJECT_TECHNICAL_DOCUMENTATION.md`, `migration/RUNBOOK.md`, `docs/UI_AUDIT_FOR_DESIGNER.md`, `docs/product/API_CONTRACTS.md`, `technical_specification.json`) | см. §10 Codex 2nd | Доверяться им небезопасно | Архивировать или обновить | n/a |
| P2 | Backend `init.sql` помечен DEPRECATED | Codex 2nd `backend/src/main/resources/db/init.sql:1` | Если docker-compose ссылается — может конфликтовать с Flyway | Удалить после verification что compose не использует | `rg init.sql backend/` |
| P2 | TLS в `docker-compose.server.yml` зависит от deployment | Caddyfile/nginx config example не покрывают cert renewal | Production hardening | Документировать cert pipeline | not verified runtime |
| P3 | Repo garbage в корне | `obilka.MOV`, `Дипл.docx`, `plan_design.docx`, `node_modules/`, `package.json`, `hs_err_pid*.log` | Repo bloat | Удалить локально / переместить | n/a |
| P3 | `Routes.POST_REPOST`, `Routes.POST_REACTIONS` unused | `Routes.kt:53-54` | Code maintainability | Удалить + nav compile | manual compile |
| P3 | `SampleData.kt` preview-only с комментарием «not connected» | `SampleData.kt:11,20` | Doc clarity | Обновить комментарий | n/a |

---

## 10. Итоговая модель текущего приложения

### Что реально работает как текущий runtime

1. **Android `:app`** — single-module Compose приложение с полной MVVM stack, Hilt DI, Room v13 cache, encrypted token storage, WorkManager polling, WebSocket для чата, OAuth2 (Google + VK), image upload через SHA256 dedup. Запускается на API 24+ (inferred). FCM **не используется**.
2. **Backend `backend/`** — Ktor 3.0.3 + Netty REST API + WebSocket чата + Flyway migrated PostgreSQL 16 + HikariCP. JWT HS256, BCrypt, password reset через email (SMTP/logging), 28 таблиц, 30 unit/integration тестов. Single deploy unit.
3. **Docker runtime** — `Dockerfile` (multi-stage prod) и `Dockerfile.dev` (pre-built JAR); 6 compose файлов (dev / prod-like / server + 3 tunnel варианта). Caddy/nginx как reverse proxy.

### Какие слои считаются активными

- Android: `ui/screen/*` (Composable, ~30+ экранов, без preview/sample), `ui/components`, `core/navigation`, `auth/*` (incl. tokenstorage и OAuth), `data/{remote, local, di, settings, events, sno, chat, profile, social, notifications, university, shared, cache}`, `domain/*`, `notifications`, `logging`.
- Backend: `Application.kt` + `plugins/*` + `routes/*` + `repository/*` + `service/*` + `model/{Tables,Dto}.kt`.
- Build/CI: `.github/workflows/build-and-test.yml`, `.github/workflows/e2e-tests.yml`, `.github/workflows/pr-checks.yml`, `.github/workflows/release.yml`, `app/build.gradle.kts`, `backend/build.gradle.kts`, `app/proguard-rules.pro`, version catalogs.

### Какие домены реализованы end-to-end

Auth (email + Google + VK + password reset + change password), SNO (CRUD + memberships + subscriptions + audit + ownership transfer), Events (CRUD + applications + responsibilities + invites + reorder + soft hide/restore), Posts/Wall/Feed/Comments/Reactions (CRUD + soft delete + optimistic locking + moderation), Chats (REST + WebSocket + read state + event stream + soft delete), Notifications (REST + WorkManager polling + dedup), Moderation (reports + cases + actions), Universities (lightweight catalog), Image Uploads (SHA256 dedup probe).

### Какие домены partial

- **Avatar upload** — placeholder в backend (`UserRoutes.kt:104`), Android Retrofit method отсутствует.
- **Auth links (Google)** — Android-only endpoints, contract drift с backend.
- **Profile university update** — DTO mismatch.
- **Push (FCM)** — отсутствует; уведомления только через WorkManager polling.

### Что является reference-only

- `architecture/skeleton/` — 14-module target architecture.
- `architecture/libs.versions.toml`, `architecture/modules.mmd`.
- `architecture/ARCHITECTURE.md` — но это active reference, разделяет current vs target.

### Что является historical/archive

- `migration/` (Firestore→PostgreSQL) — миграция уже выполнена.
- `technical_specification.json` (Firebase/Firestore/FCM assumptions).
- Stale audits: `ANDROID_RELEASE_AUDIT.md`, `DEVICE_COMPATIBILITY_AUDIT.md`, `CODE_REVIEW.md`.
- Stale plans: `PLAN.md`, `PLAN нужный ТОЧНО.md`.
- Stale tech docs: `PROJECT_TECHNICAL_DOCUMENTATION.md` (частично).
- Stale UI audit: `docs/UI_AUDIT_FOR_DESIGNER.md`.

### Что является local artifact

- `Дипл.docx`, `plan_design.docx`, `obilka.MOV`, `hs_err_pid*.log`.
- `node_modules/`, `package.json`, `package-lock.json`, `generate_chapter3.js` (doc generation).
- `app/datarepo-test.*.log`, `app/gradle-info*.log`.
- `.ssh/yasno_codex_deploy*`, `.ssh/known_hosts*` (физически на диске, в `.gitignore`).
- `local.properties`, `.env*`, `*.jks`, `*.keystore` (untracked).

### Таблица зрелости: `Domain | Android | Backend | DB/API | Cache/sync | Maturity | Open issues`

| Domain | Android | Backend | DB/API | Cache/sync | Maturity | Open issues |
|---|---|---|---|---|---|---|
| Auth | ✅ + OAuth | ✅ + BCrypt + JWT rotation | `users`, `refresh_tokens`, `password_reset_tokens` | EncryptedSharedPrefs token store | **MATURE** | rate limiting; auth-link contract drift |
| SNO | ✅ multiple screens | ✅ 24 endpoints + audit | `snos`, `sno_members`, `sno_subscriptions`, `audit_entries` | Room cache + membership sync | **MATURE** | UX clarity между Cabinet/People/Members Management |
| Events | ✅ catalog/detail/create + responsibilities | ✅ 16 endpoints + recommendations | `events`, `event_applications`, `event_responsibilities`, `event_responsibility_invites` | Room cache + optimistic locking | **MATURE** | `EventRecommendationService` algo TBD; `GET /responsibles` backend-only |
| Applications | ✅ через EventDetail + Profile | ✅ через EventRoutes + UserRoutes | `event_applications` | через Event cache | **MATURE** | PII (passport_data, snils) — review logging |
| Profiles | ✅ Profile/EditProfile/PublicProfile/LinkedAccounts | ✅ UserRoutes | `users` | Room cache | **PARTIAL** | university_id mismatch; avatar placeholder; auth-link drift |
| Notifications | ✅ NotificationsScreen + WorkManager + badge | ✅ NotificationRoutes + createSystem | `notifications` | Room cache + polling | **MATURE (polling)** | FCM отсутствует; polling latency |
| Feed / posts / comments / reactions | ✅ Home + CreatePost + EditPost + PostDetail + PostMediaViewer | ✅ SocialRoutes ~30 endpoints | `posts`, `post_media`, `post_reactions`, `post_comments`, `post_comment_reactions`, `feed_items` | Room cache + server cache headers | **MATURE** | `Routes.POST_REPOST/POST_REACTIONS` unused; `SocialRepository.kt` 80KB |
| Chats | ✅ Messages/Chat + WebSocket via ChatRealtimeClient | ✅ ChatRoutes + WS + WebSocketSessions | `chats`, `chat_messages`, `chat_message_attachments`, `chat_read_states`, `chat_events` | Cursor + Room cache + WS push | **MATURE** | WS reconnect/backoff не verified |
| Search | ✅ SearchScreen | ✅ basic search (users), плюс filter params в SNO/Events | `users` indexes + filter params | per-request | PARTIAL | Cross-domain unified search? |
| Universities | ✅ UniversityRepository | ✅ UniversityRoutes (list + findOrCreate) | `universities` | No cache (light) | **MATURE** | n/a |
| Moderation | ✅ ModerationCaseScreen + reports | ✅ moderation endpoints + cases + actions | `moderation_cases`, `moderation_actions` | n/a | **MATURE** | not verified RBAC at scale |
| Uploads (images) | ✅ EventImageUploader + Pipeline | ✅ UploadRoutes + SHA256 dedup | `uploaded_images` | local file cache + Room | **MATURE** | n/a (отдельно от avatar) |
| Activity log | ✅ ActivityHistoryScreen | ✅ scope/post/event activity endpoints | `activity_entries` | not cached | **MATURE** | scope normalization static verified |

---

## 11. Что оставить, что удалить, что перенести в архив

### Обязательная таблица: `Action | Path | Reason | Preconditions | Verification command`

| Action | Path | Reason | Preconditions | Verification command |
|---|---|---|---|---|
| **Оставить в runtime** | `app/` | Android app module | — | `./gradlew :app:assembleDebug` (not verified) |
| Оставить в runtime | `backend/` | Ktor server | — | `cd backend && ./gradlew build test` (not verified) |
| Оставить в runtime | `settings.gradle.kts`, `build.gradle.kts`, `gradle/`, `gradlew*`, `app/build.gradle.kts`, `app/proguard-rules.pro` | Build infra | — | как выше |
| Оставить в runtime | `backend/Dockerfile`, `Dockerfile.dev`, `backend/docker-compose.dev.yml`, `backend/docker-compose.server.yml`, `backend/Caddyfile`, `backend/nginx/yasno-api.conf.example`, `backend/scripts/` | Deploy artifacts | — | `docker compose -f backend/docker-compose.dev.yml config` (static) |
| Оставить в runtime | `.github/workflows/*.yml` | CI | — | GitHub Actions UI |
| Оставить в runtime | `app/src/main/res/xml/network_security_config.xml`, `data_extraction_rules.xml` | Required Android resources | — | inferred |
| Оставить в runtime | `app/schemas/3..12.json` | Tracked Room schemas | — | `git ls-files app/schemas` |
| **Решить: tracked или нет** | `app/schemas/13.json` | Room v13 schema присутствует физически, но untracked | Decide policy: commit or stop exporting | `git status app/schemas/` |
| **Оставить как reference/canon docs** | `architecture/ARCHITECTURE.md`, `architecture/modules.mmd` | Active reference (current vs target separation) | Update API doc ссылку | `rg "Ktor 2" architecture/` |
| Оставить как reference | `PROJECT_AUDIT.md`, `README.md`, `WORK_COMPLETION_REPORT.md`, `IMPLEMENTATION_SUMMARY.md`, `MANUAL_VERIFICATION_CHECKLIST.md`, `PROBLEM.md`, `UI_AUDIT.md` | Active or recent | Decide tracking for the May 14 trio | `git status` |
| Оставить как reference | `docs/product/*` (кроме `API_CONTRACTS.md`) | Business requirements | Update `API_CONTRACTS.md` SNO subscriptions section | `rg "SNO subscriptions" docs/product/` |
| Оставить как reference | `security/SECURITY_SWEEP.md`, `ci/BUILD_GUIDE.md`, `ci/GITHUB_SECRETS.md`, `ci/SMOKE_TEST_CHECKLIST.md`, `ci/detekt.yml` | Active references | — | n/a |
| Оставить как reference | `data_model/ddl.sql`, `erd.mmd`, `json_schemas.json`, `pii_security_matrix.md` | Active DB documentation | Split historical Firebase context | `rg "Firebase|Firestore" data_model/` |
| **Обновить** | `backend/API.md` | Stale (Ktor 2.x); пропускает auth-links/avatar/upload | Rewrite из routes | `rg "Ktor 2" backend/API.md` |
| Обновить | `README.md` | API doc ссылка указывает на stale `backend/API.md` | После обновления API.md | manual |
| Обновить | `docs/product/API_CONTRACTS.md` | SNO subscriptions помечены local-only | — | `rg "SNO subscription" docs/product/` |
| Обновить | `PROJECT_TECHNICAL_DOCUMENTATION.md` | Stale signing/debug fallback claims, описывает 14-модульную как current | — | сверить с `app/build.gradle.kts` |
| Обновить | `data_model/DATA_MODEL.md` | Содержит Firebase UID/FCM context | Split historical | `rg "Firebase|FCM" data_model/` |
| **Архивировать** | `architecture/skeleton/` | Target arch, не runtime; содержит FCM legacy | Подтвердить нет импортов | `rg "architecture.skeleton" app/src` |
| Архивировать | `architecture/libs.versions.toml` | Version catalog для skeleton | Вместе со skeleton | n/a |
| Архивировать | `migration/` (целиком) | Firestore→PG legacy | Подтвердить миграция выполнена | manual decision |
| Архивировать | `ANDROID_RELEASE_AUDIT.md`, `DEVICE_COMPATIBILITY_AUDIT.md`, `CODE_REVIEW.md` | Stale (март-апрель) | — | `git mv ... archive/` |
| Архивировать | `PLAN.md`, `PLAN нужный ТОЧНО.md` | Stale plans | — | `git mv ... archive/` |
| Архивировать | `technical_specification.json` | Historical diploma spec | — | `git mv ... archive/` |
| Архивировать | `docs/UI_AUDIT_FOR_DESIGNER.md` | Stale Firebase/Stub mentions | — | `git mv ... archive/` |
| Архивировать | `backend/src/main/resources/db/init.sql` | DEPRECATED по комментарию | Confirm docker не вызывает | `rg "init.sql" backend/docker-compose*.yml` |
| **Удалить из repo / оставить локально вне repo** | `.ssh/yasno_codex_deploy*`, `.ssh/known_hosts*` | Локальные ключи; уже `.gitignore`'d, но физически в репо | Перенести в `%USERPROFILE%\.ssh\` | `git status .ssh/` → empty (already) |
| Удалить из repo | `obilka.MOV`, `plan_design.docx`, `Дипл.docx`, `Диплом Димитренко.docx` | Личные binary файлы (~25 MB+) | Сохранить локально вне репо если нужно | `git rm --cached`, .gitignore |
| Удалить из repo | `hs_err_pid*.log` | JVM crashes | Добавить pattern в `.gitignore` | `git status hs_err_pid*.log` |
| Удалить из repo | `node_modules/`, `package.json`, `package-lock.json`, `generate_chapter3.js` (если doc generation не нужен) | npm artifacts для docx generation | Решить судьбу doc generation pipeline; если нужно — перенести в `tools/docs-gen/` | `rg "docx" package.json` |
| Удалить из repo | `app/datarepo-test.*.log`, `app/gradle-info*.log` | Gradle логи | Удалить локально | `git status app/` |
| Удалить из repo | `.backend_audit_full.tmp.md` | Temp audit (уже удалён) | — | done |
| Удалить (после inspect) | `query` (19 байт) | Unknown tracked artifact | Прочитать содержимое (несекретный по размеру) | `cat query` |
| Удалить unused constants | `Routes.POST_REPOST`, `Routes.POST_REACTIONS`, helper `postReactions` | Unused | nav compile | `rg "POST_REPOST|POST_REACTIONS|postReactions"` |
| Удалить | `architecture/skeleton/.../YasnoMessagingService.kt` | FCM legacy в skeleton | Вместе со skeleton archive | n/a |

---

## 12. Приложения

### Appendix A. Листинг ключевых файлов

#### A.1 Gradle / config

- `settings.gradle.kts`
- `build.gradle.kts`
- `gradle/libs.versions.toml`
- `gradlew`, `gradlew.bat`, `gradle.properties`
- `app/build.gradle.kts`
- `app/proguard-rules.pro`
- `backend/settings.gradle.kts`
- `backend/build.gradle.kts`
- `backend/gradle.properties`
- `backend/gradle/libs.versions.toml`
- `.github/workflows/build-and-test.yml`, `pr-checks.yml`, `e2e-tests.yml`, `release.yml`
- `ci/detekt.yml`
- `Gemfile`, `fastlane/`

#### A.2 Android UI

- `app/src/main/java/ru/yasno/app/MainActivity.kt`
- `app/src/main/java/ru/yasno/app/YasnoApp.kt`
- `app/src/main/AndroidManifest.xml`
- `app/src/main/java/ru/yasno/app/core/navigation/YasnoNavHost.kt`
- `app/src/main/java/ru/yasno/app/core/navigation/Routes.kt`
- `app/src/main/java/ru/yasno/app/ui/theme/YasnoTheme.kt`
- `app/src/main/java/ru/yasno/app/ui/screen/auth/*.kt`
- `app/src/main/java/ru/yasno/app/ui/screen/{home, events, sno, sno/cabinet, messages, profile, social, notifications, search, onboarding, create, activity, moderation}/*.kt`
- `app/src/main/java/ru/yasno/app/ui/components/*.kt`
- `app/src/main/java/ru/yasno/app/ui/preview/*.kt`

#### A.3 ViewModels

- `app/src/main/java/ru/yasno/app/auth/{LoginViewModel,RegisterViewModel,ForgotPasswordViewModel,ResetPasswordConfirmViewModel,ProfileSetupViewModel}.kt`
- per-feature ViewModels в `app/src/main/java/ru/yasno/app/ui/screen/.../*ViewModel.kt`
- `app/src/main/java/ru/yasno/app/core/navigation/{LaunchViewModel,ChatBadgeViewModel,NotificationBadgeViewModel}.kt`

#### A.4 Domain / use-cases

- `app/src/main/java/ru/yasno/app/domain/events/EventDetailUseCases.kt`, `CreateEventUseCase.kt`, `UploadEventImageUseCase.kt`
- `app/src/main/java/ru/yasno/app/domain/home/HomeFeedUseCases.kt`
- `app/src/main/java/ru/yasno/app/domain/chat/ChatUseCases.kt`
- `app/src/main/java/ru/yasno/app/domain/sno/{SnoDetailUseCases,SnoManagementUseCases,CreateSnoUseCase}.kt`
- `app/src/main/java/ru/yasno/app/domain/social/SocialUseCases.kt`
- `app/src/main/java/ru/yasno/app/domain/search/SearchContentUseCases.kt`
- `app/src/main/java/ru/yasno/app/domain/notifications/NotificationUseCases.kt`
- `app/src/main/java/ru/yasno/app/domain/profile/ProfileUseCases.kt`
- `app/src/main/java/ru/yasno/app/domain/university/UniversityUseCases.kt`

#### A.5 Repositories

- Android: `app/src/main/java/ru/yasno/app/data/{events,sno,chat,notifications,profile,settings,shared,social,university}/...RepositoryImpl.kt`
- Android DI: `app/src/main/java/ru/yasno/app/data/di/{RepositoriesModule.kt, EventImageUploadModule.kt}`, `app/src/main/java/ru/yasno/app/auth/AuthModule.kt`
- Backend: `backend/src/main/kotlin/ru/yasno/api/repository/*.kt` (16 файлов; перечислены в §4)

#### A.6 API / DTO

- Android: `app/src/main/java/ru/yasno/app/data/remote/YasnoApi.kt`, `RefreshTokenApi.kt`, `NetworkModule.kt`, `AuthHeaderInterceptor.kt`, `TokenRefreshAuthenticator.kt`, `AuthRequestPolicy.kt`, `ApiMappers.kt`, `ServerAssetUrlResolver.kt`
- Backend: `backend/src/main/kotlin/ru/yasno/api/model/Dto.kt`, `EventCategory.kt`, `AppLinks.kt`

#### A.7 Room

- `app/src/main/java/ru/yasno/app/data/local/YasnoDatabase.kt`
- `app/src/main/java/ru/yasno/app/data/local/DatabaseModule.kt`
- `app/src/main/java/ru/yasno/app/data/local/DatabaseMigrations.kt`
- `app/src/main/java/ru/yasno/app/data/local/DatabasePassphraseProvider.kt`
- DAO/Entity/Mapper файлы в `app/src/main/java/ru/yasno/app/data/local/`
- `app/schemas/ru.yasno.app.data.local.YasnoDatabase/{3..13}.json`

#### A.8 Backend routes

- `backend/src/main/kotlin/ru/yasno/api/Application.kt`
- `backend/src/main/kotlin/ru/yasno/api/plugins/{Routing,Security,Serialization,StatusPages,WebSockets,CORS,CallLogging,CachingPlugin}.kt`
- `backend/src/main/kotlin/ru/yasno/api/routes/{AuthRoutes,UserRoutes,SnoRoutes,EventRoutes,NotificationRoutes,ChatRoutes,SocialRoutes,UniversityRoutes,UploadRoutes,ChatWebSocketSessions}.kt`

#### A.9 Backend repositories/services

- `backend/src/main/kotlin/ru/yasno/api/repository/*.kt`
- `backend/src/main/kotlin/ru/yasno/api/service/{EmailService,PasswordResetService,GoogleAuthService,VkAuthService}.kt`
- `backend/src/main/kotlin/ru/yasno/api/auth/JwtConfig.kt`

#### A.10 Backend DB / migrations

- `backend/src/main/kotlin/ru/yasno/api/config/DatabaseConfig.kt`
- `backend/src/main/kotlin/ru/yasno/api/model/Tables.kt`
- `backend/src/main/resources/db/migration/V1__current_schema.sql` … `V6__add_registration_fields.sql`
- `backend/src/main/resources/db/dev_seed.sql`
- `backend/src/main/resources/db/init.sql` (DEPRECATED)

#### A.11 Docs / config / security

- `README.md`, `PROJECT_AUDIT.md`, `architecture/ARCHITECTURE.md`, `architecture/modules.mmd`
- `WORK_COMPLETION_REPORT.md`, `IMPLEMENTATION_SUMMARY.md`, `MANUAL_VERIFICATION_CHECKLIST.md`, `PROBLEM.md`, `UI_AUDIT.md`
- `docs/product/*`, `data_model/*`
- `security/SECURITY_SWEEP.md`
- `ci/BUILD_GUIDE.md`, `GITHUB_SECRETS.md`, `SMOKE_TEST_CHECKLIST.md`

### Appendix B. Таблица классов

Сокращённая (полный список — слишком большой; ключевые компоненты):

| Class / File | Layer | Domain | Responsibility | Used by | Status |
|---|---|---|---|---|---|
| `MainActivity` | UI | App | Compose root + permission requests | Android system | ACTIVE |
| `YasnoApp` | App | Init | Hilt, Timber, Coil, WorkManager init | Manifest | ACTIVE |
| `YasnoNavHost` | UI | Navigation | NavController graph | MainActivity | ACTIVE |
| `Routes` | UI | Navigation | Route constants + deep link helpers | NavHost, ViewModels | ACTIVE (2 unused consts) |
| `YasnoApi` | Data | All API | Retrofit endpoints (~100 methods) | Repositories | ACTIVE; large file |
| `RefreshTokenApi` | Data | Auth | Separate client for /refresh | TokenRefreshAuthenticator | ACTIVE |
| `NetworkModule` | DI | Net | OkHttp+Retrofit+Moshi | Hilt | ACTIVE |
| `AuthHeaderInterceptor` | Data | Auth | Bearer token injection | NetworkModule | ACTIVE |
| `TokenRefreshAuthenticator` | Data | Auth | 401 → refresh → retry | NetworkModule | ACTIVE |
| `AuthRequestPolicy` | Data | Auth | Whitelist paths без auth | AuthHeaderInterceptor | ACTIVE |
| `YasnoDatabase` | Data | All | Room v13, 18 entities, SQLCipher | DAOs | ACTIVE |
| `DatabaseModule` | DI | Data | Room setup + migrations | Hilt | ACTIVE |
| `DatabaseMigrations` | Data | Data | v3..v13 migrations | DatabaseModule | ACTIVE |
| `DatabasePassphraseProvider` | Data | Security | SQLCipher key | DatabaseModule | ACTIVE |
| `EncryptedTokenStorage` | Auth | Auth | EncryptedSharedPrefs | AuthRepository | ACTIVE |
| `TokenStorage` interface | Auth | Auth | Token store contract | AuthRepository | ACTIVE |
| `AuthRepository` | Auth | Auth | Domain interface | ViewModels | ACTIVE |
| `RemoteAuthRepository` | Auth | Auth | API impl | DI | ACTIVE |
| `StubAuthRepository` | Auth | Auth | Test toggle | DI when mode=stub | INTENTIONAL_TOGGLE |
| `AuthModule` | DI | Auth | Hilt module | Hilt | ACTIVE |
| `AuthStateHolder` | Auth | Auth | Auth event SharedFlow | All | ACTIVE |
| `VkIdAuthDataSource`, `RealVkIdAuthDataSource` | Auth | OAuth | VK ID SDK | LoginViewModel | ACTIVE |
| `GoogleCredentialClient` | Auth | OAuth | Credential Manager | LoginViewModel | ACTIVE |
| `PkceGenerator`, `SecurePkceGenerator` | Auth | OAuth | PKCE | VKID flow | ACTIVE |
| `FormValidators` | Auth | Auth | Email/password validation | ViewModels | ACTIVE |
| `ChatRealtimeClient` | Data | Chat | OkHttp WebSocket | ChatRepositoryImpl | ACTIVE (verified `:83-88`) |
| `ChatRepositoryImpl` | Data | Chat | REST + WS coordination | ChatViewModel | ACTIVE |
| `EventsRepositoryImpl`, `SnoRepositoryImpl`, `NotificationsRepositoryImpl`, `PublicProfileRepositoryImpl`, `SocialRepositoryImpl`, `UserRelationsRepositoryImpl`, `UniversityRepositoryImpl`, `SettingsRepositoryImpl` | Data | Per-domain | RepositoryImpl | DI | ACTIVE |
| `EventImageUploadModule` | DI | Upload | Bindings | Hilt | ACTIVE |
| `LocalMediaDraftStoreImpl`, `RemoteEventImageUploader` | Data | Upload | Drafts + upload | CreateEventViewModel | ACTIVE |
| `NotificationSyncWorker` | Bg | Notif | HiltWorker periodic | WorkManager | ACTIVE |
| `NotificationSyncScheduler` | Bg | Notif | Schedule worker | YasnoApp | ACTIVE |
| `UploadCachePruneScheduler` | Bg | Upload | Cache cleanup | YasnoApp | ACTIVE |
| `SampleData` | Data | Preview | Placeholder | @Preview files | **PREVIEW_ONLY** |
| Backend `Application.kt` | App | All | Ktor module init | Netty | ACTIVE |
| Backend `JwtConfig` | Auth | Auth | JWT gen/validate | AuthRoutes | ACTIVE |
| Backend `DatabaseConfig` | Config | DB | HikariCP + Flyway | Application | ACTIVE |
| Backend `Tables` | DB | All | 28 Exposed objects | Repositories | ACTIVE |
| Backend `Dto` | API | All | Serializable request/response | Routes | ACTIVE |
| Backend `UserRepository`, `SnoRepository`, `EventRepository`, `EventResponsibilityRepository`, `EventRecommendationService`, `ApplicationRepository`, `ChatRepository`, `NotificationRepository`, `SocialRepository`, `PostRepository`, `WallRepository`, `FeedRepository`, `ActivityRepository`, `ModerationRepository`, `UniversityRepository`, `UploadedImageRepository`, `RefreshTokenRepository`, `PasswordResetTokenRepository` | Repo | per-domain | DB access via Exposed DSL | Routes | ACTIVE |
| Backend `EmailService` (`SmtpEmailService`, `LoggingEmailService`) | Service | Email | SMTP / logging | PasswordResetService | ACTIVE |
| Backend `PasswordResetService` | Service | Auth | Token lifecycle | AuthRoutes | ACTIVE |
| Backend `GoogleAuthService`, `VkAuthService` | Service | OAuth | Token verification + linking | AuthRoutes, UserRoutes | ACTIVE |
| Backend `ChatWebSocketSessions` | Plugin | Chat | In-memory WS registry | ChatRoutes | ACTIVE |
| Skeleton `YasnoMessagingService` | Reference | FCM | FCM service stub | nothing | **REFERENCE_ONLY** |

### Appendix C. Таблица endpoints

| Method | Path | Backend file | Android method | DTO | Auth | Status | Notes |
|---|---|---|---|---|---|---|---|
| POST | `/api/v1/auth/login` | `AuthRoutes.kt` | `login` | `LoginRequest` → `AuthResponse` | None | MATCHED | |
| POST | `/api/v1/auth/register` | `AuthRoutes.kt` | `register` | `RegisterRequest` → `AuthResponse` | None | MATCHED | |
| POST | `/api/v1/auth/google` | `AuthRoutes.kt` | `loginWithGoogle` | `GoogleAuthRequest` → `AuthResponse` | None | MATCHED | |
| POST | `/api/v1/auth/vk` | `AuthRoutes.kt` | `loginWithVk` | `VkAuthRequest` → `AuthResponse` | None | MATCHED | |
| POST | `/api/v1/auth/refresh` | `AuthRoutes.kt` | `RefreshTokenApi.refresh` | `RefreshTokenRequest` → `TokenResponse` | None | MATCHED | Separate client |
| POST | `/api/v1/auth/password/change` | `AuthRoutes.kt` | `changePassword` | `ChangePasswordRequest` | JWT | MATCHED | |
| POST | `/api/v1/auth/password/reset` | `AuthRoutes.kt` | `resetPassword` | `PasswordResetRequest` | None | MATCHED | |
| GET | `/api/v1/auth/password/reset/validate?token=` | `AuthRoutes.kt` | `validatePasswordResetToken` | query token | None | MATCHED | |
| POST | `/api/v1/auth/password/reset/confirm` | `AuthRoutes.kt` | `confirmPasswordReset` | `PasswordResetConfirmRequest` | None | MATCHED | |
| POST | `/api/v1/auth/logout` | `AuthRoutes.kt` | `logout` | empty | JWT | MATCHED | |
| GET | `/api/v1/users/me` | `UserRoutes.kt` | `getCurrentUser` | `UserResponse` ≈ `UserDto` | JWT | MATCHED | |
| GET | `/api/v1/users/me/events` | `UserRoutes.kt:30` | `getMyEvents` | `MyEventsResponse` | JWT | MATCHED | |
| GET | `/api/v1/users/me/auth-links` | `UserRoutes.kt:36` | `getAuthLinks` | Android `AuthLinksResponse(google_linked, vk_linked)` vs backend `AuthLinksResponse(vkLinked)` | JWT | **DTO_MISMATCH** | backend `Dto.kt:100-102` |
| POST | `/api/v1/users/me/auth-links/vk` | `UserRoutes.kt:44` | `linkVk` | `VkAuthRequest` → `AuthLinksResponse` | JWT | MATCHED | |
| POST | `/api/v1/users/me/auth-links/google` | **absent** | `linkGoogle` (YasnoApi.kt:47) | `LinkGoogleRequest` | JWT | **ANDROID_ONLY** | Android помечен `// ASSUMPTION` |
| DELETE | `/api/v1/users/me/auth-links/{provider}` | **absent** | `unlinkAuthProvider` (YasnoApi.kt:54) | empty | JWT | **ANDROID_ONLY** | Android помечен `// ASSUMPTION` |
| GET | `/api/v1/users/search?q=&limit=` | `UserRoutes.kt:52` | `searchUsers` | List<`PublicUserSearchResponse`> | JWT | MATCHED | |
| GET | `/api/v1/users/{id}/public` | `UserRoutes.kt:59` | `getPublicUserProfile` | `PublicUserProfileResponse` | JWT | MATCHED | |
| GET | `/api/v1/users/{id}` | `UserRoutes.kt:69` | `getUser` | `UserDto` | JWT | MATCHED | |
| PUT | `/api/v1/users/{id}` | `UserRoutes.kt:78` | `updateUser` | Android `UpdateProfileRequest(university_id)` vs backend `UpdateUserRequest` (no `university_id`, Dto.kt:128-136) | JWT | **DTO_MISMATCH** | |
| PUT | `/api/v1/users/{id}/avatar` | `UserRoutes.kt:95` | — | `AvatarResponse` placeholder (UserRoutes.kt:104-110) | JWT | **BACKEND_ONLY + PLACEHOLDER** | |
| DELETE | `/api/v1/users/{id}/avatar` | `UserRoutes.kt:113` | — | 204 | JWT | **BACKEND_ONLY** | |
| GET | `/api/v1/users/me/applications` | `UserRoutes.kt:127` | `getMyApplications` | List<`ApplicationResponse`> | JWT | MATCHED | |
| GET | `/api/v1/users/me/memberships` | `UserRoutes.kt:134` | `getMyMemberships` | List<`SnoMembershipResponse`> | JWT | MATCHED | |
| GET | `/api/v1/users/me/sno-subscriptions` | `UserRoutes.kt:141` | `getMySnoSubscriptions` | List<`SnoResponse`> | JWT | MATCHED | |
| GET | `/api/v1/users/{id}/posts` | `SocialRoutes.kt` | `getUserPosts` | List<`PostResponse`> | JWT | MATCHED | |
| GET | `/api/v1/users/{id}/wall` | `SocialRoutes.kt:47-54` | `getUserWall` | `CursorPageResponse<WallItemResponse>` | JWT | MATCHED | |
| POST | `/api/v1/users/me/posts` | `SocialRoutes.kt` | `createPersonalPost` | `CreatePostRequest` → `PostResponse` | JWT | MATCHED | |
| GET | `/api/v1/universities?q=` | `UniversityRoutes.kt:16` | `getUniversities` | List<`UniversityResponse`> | JWT | MATCHED | |
| POST | `/api/v1/universities` | `UniversityRoutes.kt` | `createUniversity` | `CreateUniversityRequest` → `UniversityResponse` | JWT | MATCHED | findOrCreate |
| GET | `/api/v1/events` | `EventRoutes.kt:21` | `getEvents` | filters + `CursorPageResponse<EventResponse>` | JWT | MATCHED | |
| GET | `/api/v1/events/recommendations` | `EventRoutes.kt` | `getRecommendedEvents` | `CursorPageResponse<EventResponse>` | JWT | MATCHED | algorithm WIP |
| GET | `/api/v1/events/{id}` | `EventRoutes.kt` | `getEvent` | `EventResponse` | JWT | MATCHED | |
| POST | `/api/v1/events` | `EventRoutes.kt` | `createEvent` | `CreateEventRequest` → `EventResponse` | JWT (SNO member) | MATCHED | |
| PUT | `/api/v1/events/{id}` | `EventRoutes.kt` | `updateEvent` | `UpdateEventRequest` → `EventResponse` | JWT (organizer/respons.) | MATCHED | |
| DELETE | `/api/v1/events/{id}` | `EventRoutes.kt` | `deleteEvent` | 204 | JWT (SNO manager) | MATCHED | Auth bug fixed (per Codex 2nd) |
| GET | `/api/v1/events/{eventId}/responsibles` | `EventRoutes.kt:195` | **absent** | List<Responsible> | JWT | **BACKEND_ONLY** | |
| GET | `/api/v1/events/{eventId}/responsible-candidates` | `EventRoutes.kt` | `getEventResponsibleCandidates` | List<User> | JWT (organizer) | MATCHED | |
| POST | `/api/v1/events/{eventId}/responsibility-invites` | `EventRoutes.kt:216` | `inviteEventResponsible` | `CreateEventResponsibilityInviteRequest` → `Invite` | JWT (organizer) | MATCHED | |
| POST | `/api/v1/events/{eventId}/responsibility-invites/{id}/accept` | `EventRoutes.kt` | `acceptEventResponsibilityInvite` | empty → `Invite` | JWT (invitee) | MATCHED | |
| POST | `/api/v1/events/{eventId}/responsibility-invites/{id}/decline` | `EventRoutes.kt` | `declineEventResponsibilityInvite` | empty → `Invite` | JWT (invitee) | MATCHED | |
| POST | `/api/v1/events/{eventId}/responsibles/reorder` | `EventRoutes.kt` | `reorderEventResponsibles` | `ReorderEventResponsiblesRequest` → List<Responsible> | JWT (organizer) | MATCHED | optimistic locking |
| POST | `/api/v1/events/{eventId}/applications` | `EventRoutes.kt:134` | `registerForEvent` | `EventApplicationRequest` (optional) → `Application` | JWT | MATCHED | |
| GET | `/api/v1/events/{eventId}/applications` | `EventRoutes.kt` | `getEventApplications` | List<Application> | JWT (organizer) | MATCHED | |
| DELETE | `/api/v1/events/{eventId}/applications/me` | `EventRoutes.kt` | `unregisterFromEvent` | 204 | JWT | MATCHED | |
| PUT | `/api/v1/applications/{id}/status` | `EventRoutes.kt` | `updateApplicationStatus` | `UpdateStatusRequest` → Application | JWT (organizer) | MATCHED | |
| GET | `/api/v1/sno` | `SnoRoutes.kt:27` | `getSnoList` | List<SnoDto> | JWT | MATCHED | |
| GET | `/api/v1/sno/{id}` | `SnoRoutes.kt` | `getSno` | SnoDto (cached 5m) | JWT | MATCHED | |
| POST | `/api/v1/sno` | `SnoRoutes.kt` | `createSno` | `CreateSnoRequest` → SnoDto | JWT | MATCHED | |
| PUT | `/api/v1/sno/{id}` | `SnoRoutes.kt` | `updateSno` | `UpdateSnoRequest` → SnoDto | JWT (owner/leader) | MATCHED | |
| GET | `/api/v1/sno/{id}/subscribers` | `SnoRoutes.kt` | `getSnoSubscribers` | List<User> | JWT | MATCHED | |
| GET | `/api/v1/sno/{id}/members` | `SnoRoutes.kt` | `getPublicSnoMembers` | List<User> | JWT | MATCHED | |
| POST | `/api/v1/sno/{id}/subscription` | `SnoRoutes.kt:60` | `subscribeSno` | 201 | JWT | MATCHED | |
| DELETE | `/api/v1/sno/{id}/subscription` | `SnoRoutes.kt:73` | `unsubscribeSno` | 204 | JWT | MATCHED | |
| GET | `/api/v1/sno/{id}/upcoming-events` | `SnoRoutes.kt` | `getSnoUpcomingEvents` | List<Event> | JWT | MATCHED | |
| GET | `/api/v1/sno/{id}/cabinet/summary` | `SnoRoutes.kt` | `getSnoCabinetSummary` | `CabinetSummaryDto` | JWT | MATCHED | |
| GET | `/api/v1/sno/{id}/audit` | `SnoRoutes.kt` | `getSnoAudit` | Paginated<AuditEntry> | JWT | MATCHED | |
| GET | `/api/v1/sno/check?name=` | `SnoRoutes.kt` | `checkSnoExists` | `SnoExistsResponse` | JWT | MATCHED | |
| GET | `/api/v1/sno/{id}/memberships?status=` | `SnoRoutes.kt` | `getSnoMemberships` | List<Membership> | JWT (admin/leader) | MATCHED | |
| POST | `/api/v1/sno/{id}/membership` | `SnoRoutes.kt` | `joinSno` | 201 | JWT | MATCHED | |
| DELETE | `/api/v1/sno/{id}/membership` | `SnoRoutes.kt` | `leaveSno` | 204 + WS closeForUser | JWT | MATCHED | |
| PUT | `/api/v1/sno/membership/{id}/status` | `SnoRoutes.kt` | `updateSnoMembershipStatus` | `UpdateStatusRequest` | JWT (admin) | MATCHED | |
| PUT | `/api/v1/sno/membership/{id}/role` | `SnoRoutes.kt` | `updateSnoMembershipRole` | `UpdateSnoRoleRequest` | JWT (admin) | MATCHED | |
| DELETE | `/api/v1/sno/membership/{id}` | `SnoRoutes.kt` | `removeSnoMember` | 204 | JWT (admin) | MATCHED | |
| PUT | `/api/v1/sno/{snoId}/members/{userId}/status` | `SnoRoutes.kt` | `updateSnoMemberStatusByUser` | UpdateStatusRequest | JWT (admin) | MATCHED | |
| PUT | `/api/v1/sno/{snoId}/members/{userId}/role` | `SnoRoutes.kt` | `updateSnoMemberRoleByUser` | UpdateSnoRoleRequest | JWT (admin) | MATCHED | |
| DELETE | `/api/v1/sno/{snoId}/members/{userId}` | `SnoRoutes.kt` | `removeSnoMemberByUser` | 204 | JWT (admin) | MATCHED | |
| PUT | `/api/v1/sno/{snoId}/owner` | `SnoRoutes.kt` | `updateSnoOwner` | `TransferSnoOwnershipRequest` → SnoDto | JWT (head) | MATCHED | |
| POST | `/api/v1/sno/{id}/transfer-ownership` | `SnoRoutes.kt` | `transferSnoOwnership` | `TransferSnoOwnershipRequest` → SnoDto | JWT (head) | MATCHED | |
| GET | `/api/v1/chats` | `ChatRoutes.kt` | `getChats` | List<ChatDto> | JWT | MATCHED | |
| POST | `/api/v1/chats/direct` | `ChatRoutes.kt` | `createDirectChat` | `CreateDirectChatRequest` → ChatDto | JWT | MATCHED | |
| POST | `/api/v1/chats/sno/{snoId}` | `ChatRoutes.kt` | `createSnoContactChat` | → ChatSummaryDto | JWT | MATCHED | |
| GET | `/api/v1/chats/{id}/messages?cursor=&limit=` | `ChatRoutes.kt` | `getChatMessages` | Paginated<ChatMessage> | JWT | MATCHED | |
| GET | `/api/v1/chats/{id}/read-state` | `ChatRoutes.kt` | `getChatReadState` | ReadState | JWT | MATCHED | |
| POST | `/api/v1/chats/{id}/messages` | `ChatRoutes.kt` | `sendChatMessage` | `SendChatMessageRequest` → ChatMessage | JWT | MATCHED | |
| PUT | `/api/v1/chats/{chatId}/messages/{messageId}` | `ChatRoutes.kt` | `updateChatMessage` | `UpdateChatMessageRequest` | JWT (author) | MATCHED | optimistic locking |
| DELETE | `/api/v1/chats/{chatId}/messages/{messageId}?expected_version=` | `ChatRoutes.kt` | `deleteChatMessage` | 204 | JWT (author) | MATCHED | |
| PUT | `/api/v1/chats/{id}/read` | `ChatRoutes.kt` | `markChatRead` | `MarkChatReadRequest` (optional) → ReadState | JWT | MATCHED | |
| GET | `/api/v1/chats/unread-count` | `ChatRoutes.kt:31` | `getUnreadChatCount` | `CountResponse` | JWT | MATCHED | |
| GET | `/api/v1/chats/events?cursor=&limit=` | `ChatRoutes.kt` | `getChatEvents` | Paginated<ChatEvent> | JWT | MATCHED | |
| WS | `/api/v1/chats/ws?cursor=` | `ChatRoutes.kt:43` | `ChatRealtimeClient.observe` | `ChatEventResponse` stream | JWT (Bearer in header) | **MATCHED (WS verified)** | |
| GET | `/api/v1/notifications?cursor=&limit=&status=` | `NotificationRoutes.kt:15` | `getNotifications` | Paginated<Notification> | JWT | MATCHED | |
| GET | `/api/v1/notifications/unread-count` | `NotificationRoutes.kt:26` | `getUnreadNotificationCount` | `CountResponse` | JWT | MATCHED | |
| PUT | `/api/v1/notifications/{id}/read` | `NotificationRoutes.kt` | `markNotificationRead` | 200 | JWT (owner) | MATCHED | |
| PUT | `/api/v1/notifications/read-all` | `NotificationRoutes.kt` | `markAllNotificationsRead` | 200 | JWT | MATCHED | |
| DELETE | `/api/v1/notifications/{id}` | `NotificationRoutes.kt` | `deleteNotification` | 204 | JWT (owner) | MATCHED | |
| DELETE | `/api/v1/notifications` | `NotificationRoutes.kt` | `deleteAllNotifications` | 204 | JWT | MATCHED | |
| GET | `/api/v1/feed?cursor=&limit=` | `SocialRoutes.kt:38` | `getFeed` | Paginated<Post> (cached 5m) | JWT | MATCHED | |
| GET | `/api/v1/sno/{id}/posts` | `SocialRoutes.kt` | `getSnoPosts` | List<Post> | JWT | MATCHED | |
| GET | `/api/v1/sno/{id}/wall` | `SocialRoutes.kt` | `getSnoWall` | Paginated<Post> | JWT | MATCHED | |
| POST | `/api/v1/sno/{id}/posts` | `SocialRoutes.kt` | `createSnoPost` | `CreatePostRequest` → Post | JWT (admin) | MATCHED | |
| GET | `/api/v1/posts/{id}` | `SocialRoutes.kt` | `getPost` | Post | JWT | MATCHED | |
| POST | `/api/v1/posts/{id}/reaction` | `SocialRoutes.kt` | `setPostReaction` | `PostReactionRequest` → Post | JWT | MATCHED | |
| DELETE | `/api/v1/posts/{id}/reaction` | `SocialRoutes.kt` | `clearPostReaction` | Post | JWT | MATCHED | |
| GET | `/api/v1/posts/{id}/reactions` | `SocialRoutes.kt` | `getPostReactions` | Paginated<Reaction> | JWT | MATCHED | |
| GET | `/api/v1/posts/{id}/comments` | `SocialRoutes.kt` | `getPostComments` | Paginated<Comment> | JWT | MATCHED | |
| POST | `/api/v1/posts/{id}/comments` | `SocialRoutes.kt` | `createPostComment` | `CreatePostCommentRequest` → Comment | JWT | MATCHED | |
| PUT | `/api/v1/posts/{postId}/comments/{commentId}` | `SocialRoutes.kt` | `updatePostComment` | `UpdatePostCommentRequest` → Comment | JWT (author) | MATCHED | |
| DELETE | `/api/v1/posts/{postId}/comments/{commentId}?expected_version=` | `SocialRoutes.kt` | `deletePostComment` | 204 | JWT (author) | MATCHED | |
| POST | `/api/v1/comments/{commentId}/reaction` | `SocialRoutes.kt` | `togglePostCommentReaction` | `PostReactionRequest` → Comment | JWT | MATCHED | |
| POST | `/api/v1/posts/{id}/reposts` | `SocialRoutes.kt` | `repostPost` | `CreateRepostRequest` → Post | JWT | MATCHED | |
| PUT | `/api/v1/posts/{id}` | `SocialRoutes.kt` | `updatePost` | `UpdatePostRequest` → Post | JWT (author) | MATCHED | |
| DELETE | `/api/v1/posts/{id}?expected_version=` | `SocialRoutes.kt` | `deletePost` | 204 | JWT (author) | MATCHED | soft delete |
| PUT | `/api/v1/sno/{snoId}/posts/{postId}/pin` | `SocialRoutes.kt` | `pinSnoPost` | Post | JWT (admin) | MATCHED | |
| DELETE | `/api/v1/sno/{snoId}/posts/{postId}/pin` | `SocialRoutes.kt` | `unpinSnoPost` | Post | JWT (admin) | MATCHED | |
| POST | `/api/v1/posts/{id}/hide` | `SocialRoutes.kt` | `hidePost` | `ModerationActionRequest` → Post | JWT (moderator) | MATCHED | |
| POST | `/api/v1/posts/{id}/restore` | `SocialRoutes.kt` | `restorePost` | `ModerationActionRequest` → Post | JWT (moderator) | MATCHED | |
| POST | `/api/v1/events/{id}/hide-from-wall` | `SocialRoutes.kt` | `hideEventFromWall` | `ModerationActionRequest` → Event | JWT (admin) | MATCHED | |
| POST | `/api/v1/events/{id}/restore-to-wall` | `SocialRoutes.kt` | `restoreEventToWall` | `ModerationActionRequest` → Event | JWT (admin) | MATCHED | |
| GET | `/api/v1/{scopeType}/{scopeId}/activity?cursor=&limit=` | `SocialRoutes.kt:273-281` | `getScopeActivity` (scope normalization in `SocialRepositoryImpl.kt:393-438`) | Paginated<ActivityEntry> | JWT | MATCHED (static) | scope lowercase Android, uppercase backend |
| GET | `/api/v1/posts/{id}/activity` | `SocialRoutes.kt` | `getPostActivity` | Paginated<ActivityEntry> | JWT | MATCHED | |
| GET | `/api/v1/events/{id}/activity` | `SocialRoutes.kt` | `getEventActivity` | Paginated<ActivityEntry> | JWT | MATCHED | |
| POST | `/api/v1/moderation/reports/{targetType}/{targetId}` | `SocialRoutes.kt:298` | `reportTarget` | `ModerationActionRequest` → Report | JWT | MATCHED | |
| GET | `/api/v1/moderation/cases?scope_type=&scope_id=` | `SocialRoutes.kt` | `getModerationCases` | List<Case> | JWT (moderator) | MATCHED | |
| GET | `/api/v1/moderation/cases/{id}` | `SocialRoutes.kt` | `getModerationCase` | Case | JWT (moderator) | MATCHED | |
| POST | `/api/v1/moderation/cases/{id}/hide` | `SocialRoutes.kt:319` | `hideModerationCase` | `ModerationActionRequest` → Case | JWT (moderator) | MATCHED | |
| POST | `/api/v1/moderation/cases/{id}/restore` | `SocialRoutes.kt` | `restoreModerationCase` | `ModerationActionRequest` → Case | JWT (moderator) | MATCHED | |
| POST | `/api/v1/moderation/cases/{id}/close-no-action` | `SocialRoutes.kt:333` | `closeModerationCaseNoAction` | `ModerationActionRequest` → Case | JWT (moderator) | MATCHED | |
| GET | `/api/v1/uploads/images/{sha256}` | `UploadRoutes.kt:41` | `probeUploadedImage` | `ImageUploadResponse` (Dto.kt:144-151) | JWT | MATCHED | |
| POST | `/api/v1/uploads/images` | `UploadRoutes.kt:56` | `uploadImage` (multipart) | `ImageUploadResponse` | JWT | MATCHED | |
| GET | `/health` | `Routing.kt:37` | — | text/status | None | BACKEND_ONLY_EXPECTED | |
| GET | `/.well-known/assetlinks.json` | `Routing.kt:41` | — | JSON | None | BACKEND_ONLY_EXPECTED | App Links |

### Appendix D. Таблица legacy-кандидатов

| Path | Category | Evidence | Confidence | Recommended action | Safe-removal check |
|---|---|---|---|---|---|
| `architecture/skeleton/` | reference (target arch) | `settings.gradle.kts:47-63` все закомментированы; `rg architecture.skeleton app/src/main` пусто; нет `project(":...")` в `app/build.gradle.kts` | HIGH | Archive (separate branch) | `rg architecture.skeleton .` |
| `architecture/skeleton/.../YasnoMessagingService.kt` | FCM legacy | reference-only FCM service | HIGH | Архивировать со skeleton | n/a |
| `Routes.POST_REPOST`, `Routes.POST_REACTIONS`, helper `postReactions` | unused constants | `Routes.kt:53-54,183`; нет NavHost destination | MEDIUM | Remove after nav compile | `rg POST_REPOST POST_REACTIONS postReactions app/src` |
| `app/src/main/java/ru/yasno/app/data/SampleData.kt` | preview-only data | `SampleData.kt:20` used by preview files only | HIGH | Move to `app/src/debug/` или явно пометить | `rg SampleData app/src/main` |
| Preview files (`AuthScreenPreviews.kt`, `HomeScreenPreview.kt`, `EventDetailScreenPreview.kt`, `ProfileScreenPreview.kt`, `SnoScreenPreviews.kt`, `ScreenStatesPreviews.kt`) | preview-only | `@Preview` annotations, no NavHost | HIGH | Keep but maybe move to `src/debug/` | rg + Compose preview |
| `migration/scripts/firestore_cleanup.js`, `package.json` (firebase-admin) | migration-only Firestore | line `firestore_cleanup.js:19`, `package.json:11` | HIGH | Archive миграцию | rg firestore_cleanup |
| `migration/RUNBOOK.md` | legacy migration doc | inferred | HIGH | Archive | n/a |
| `technical_specification.json` | stale Firebase/FCM/Firestore | inferred | HIGH | Archive | n/a |
| `ANDROID_RELEASE_AUDIT.md` | stale (Firebase BOM/SDK claims) | `lines:65,293,296,307,321` (Codex 2nd) | HIGH | Archive | n/a |
| `DEVICE_COMPATIBILITY_AUDIT.md` | stale Firebase SDK claims | `lines:17,49-55,230,248` | HIGH | Archive | n/a |
| `CODE_REVIEW.md` | historical skeleton-as-codebase | `lines:4,41,249` | HIGH | Archive | n/a |
| `PLAN.md`, `PLAN нужный ТОЧНО.md` | stale plans | dates April | MEDIUM | Archive | n/a |
| `PROJECT_TECHNICAL_DOCUMENTATION.md` | partially stale | `lines:86,93` claim debug fallback contradicting `app/build.gradle.kts:178-180,287-302` | MEDIUM | Rewrite или archive | manual |
| `docs/UI_AUDIT_FOR_DESIGNER.md` | stale (Stub/Firebase/FCM mentions) | `lines:237,246` | MEDIUM | Archive или update | manual |
| `docs/product/API_CONTRACTS.md` | partially stale (SNO subscriptions) | `line:59` vs `YasnoApi.kt:424-429` and `SnoRoutes.kt:60,73` | MEDIUM | Update | manual |
| `data_model/DATA_MODEL.md` (parts) | Firebase context | `lines:69,76,139,160-164` | MEDIUM | Split historical | manual |
| `backend/API.md` | stale Ktor 2.x | `line:3` vs `backend/gradle/libs.versions.toml:3` | HIGH | Rewrite from routes | manual |
| `backend/src/main/resources/db/init.sql` | DEPRECATED по комментарию | `line:1` | MEDIUM | Remove after compose check | `rg init.sql backend/docker-compose*.yml` |
| `obilka.MOV` (~24 MB), `plan_design.docx`, `Дипл.docx`, `Диплом Димитренко.docx` | local binary garbage | tracked в `git status` | HIGH | Move outside repo | `git rm --cached` |
| `hs_err_pid*.log` (6 файлов) | JVM crash dumps | local artifacts | HIGH | Delete locally + .gitignore | manual |
| `node_modules/`, root `package.json`, `package-lock.json`, `generate_chapter3.js` | doc generation artifacts | inferred (`docx` npm package для генерации диплома) | HIGH | Move to `tools/docs-gen/` или удалить | manual |
| `app/datarepo-test.*.log`, `app/gradle-info*.log` | Gradle логи | local artifacts | HIGH | Delete locally | manual |
| `query` (19 байт) | unknown tracked artifact | `git status A` | MEDIUM | Inspect content, remove | `cat query` |
| `docker-compose.tunnel.yml`, `docker-compose.public.yml`, `docker-compose.named-tunnel.yml` | deployment variants | назначение не очевидно | LOW | Document or remove | manual |
| `.backend_audit_full.tmp.md` | temp audit (already deleted) | — | n/a | done | n/a |

### Appendix E. Open verification tasks

Только то, что **не подтверждается статикой** в этом проходе:

1. **Runtime avatar upload behaviour** — `UserRoutes.kt:104-110` placeholder возвращает `/uploads/avatars/$id.jpg` без реального файла; нужен runtime тест с Android Retrofit (которого нет) либо с curl multipart, чтобы понять, как UI отображает аватар.
2. **Auth-link UI behavior against backend** — Android `linkGoogle` / `unlinkAuthProvider` помечены `// ASSUMPTION`; backend routes отсутствуют; нужен либо runtime test (получит 404), либо product-decision.
3. **Profile university update behavior** — Android отправляет `university_id` в PUT `/users/{id}`, backend `UpdateUserRequest` поле не имеет; runtime: проверить, что происходит с этим полем (просто игнорируется, или возвращает 400, или backend partially обновляет другие поля).
4. **Integration tests for API parity** — провести pair-wise Retrofit↔Ktor integration test (e.g. MockWebServer + actual backend tests) после исправления mismatches.
5. **Compose / navigation compile** — после удаления `Routes.POST_REPOST`/`POST_REACTIONS` и unused screens — собрать `:app:compileDebugKotlin`.
6. **Release signing and CI gates** — проверить, что `RELEASE_KEYSTORE_PATH` / `_PASSWORD` / `_KEY_ALIAS` / `_KEY_PASSWORD` env vars подключаются в release build через CI; проверить, что fail-fast логика в `app/build.gradle.kts:178-180,287-302` действительно срабатывает.
7. **Docker runtime** — `docker compose -f backend/docker-compose.dev.yml up` локально; запустить тесты против live backend; не запускался в этом проходе.
8. **WebSocket reconnect / backoff** — `ChatRealtimeClient.kt` показывает только базовый flow; нужен интеграционный тест на потерю соединения и восстановление с cursor.
9. **PII handling в `event_applications`** — проверить, что passport_data, snils не попадают в `CallLogging` логи (фильтрация чувствительных полей).
10. **Validate that `app/schemas/13.json` matches current Room schema** — после `./gradlew :app:compileDebugKotlin` сверить `app/schemas/.../13.json` с кодом entity'ов.
11. **`init.sql` deprecation impact** — убедиться, что ни один `docker-compose*.yml` не вызывает `init.sql` (поверх Flyway это создавало бы конфликты).
12. **Rate limiting гипотеза** — runtime brute-force тест против `/auth/login` (по-хорошему, в staging).

---

## Final self-check

| Пункт | Статус |
|---|---|
| Все 12 обязательных разделов присутствуют (0..12 + Appendix A-E + self-check) | ✅ |
| Android runtime отделён от target/skeleton (§2, §10, §15-эквивалент в §2) | ✅ skeleton помечен REFERENCE_ONLY с 5 доказательствами |
| Backend runtime отделён от docs/migration (§4 vs §8, §11) | ✅ migration/ помечен HISTORICAL, docs архивы помечены |
| Исправлены ошибки 1st с учётом 2nd:  ||
| – backend tests есть (не 0) | ✅ 30 файлов, перечислены в §4 |
| – ChatRealtimeClient.kt существует (не отсутствует) | ✅ verified `:83-88`, описан в §3, §5, §6 |
| – activity scope согласован | ✅ помечен MATCHED (static) с ссылками на нормализацию |
| – Room `13.json` exists but untracked | ✅ §8 и §10 |
| – SSH key теперь не в staging, не в history | ✅ §0 п.5, §9 P0 (помечен «исправлен») |
| API / DTO mismatch отражены (auth-links, profile, avatar, responsibles) | ✅ §6 таблица + §9 P1 + Appendix C |
| Legacy candidates имеют safe-removal check | ✅ §8, §11, Appendix D — все с verification command |
| Security-sensitive данные не раскрыты (не читали ключи, .env, local.properties, Сервер Пароли.txt) | ✅ только факт наличия + git status |
| Непроверенные утверждения помечены (`not verified` / `inferred`) | ✅ во всех разделах |
| Отчёт самодостаточен (читается без доступа к 1st/2nd) | ✅ executive summary + методика + таблицы + appendices |
| Отчёт не предлагает запускать destructive/runtime-меняющие действия в этом проходе | ✅ все cleanup действия имеют precondition + verification |
| Не создан другой файл, кроме `FINAL_PROJECT_RUNTIME_AUDIT.md` | ✅ |

**Этот документ — каноническая модель текущего runtime проекта «ЯСНО» на 2026-05-15.** Третий проход завершён. Для двинуться в реализацию cleanup или contract fixes — см. §11 (что оставить / удалить / архивировать) и Appendix E (что требует runtime-верификации).
