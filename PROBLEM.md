# PROBLEM.md

## 1. Executive summary

Проект выглядит существенно продвинутым: Android-клиент `:app` на Kotlin/Compose/MVVM/Hilt/Room/SQLCipher и отдельный backend-проект `backend` на Ktor/PostgreSQL/Exposed/JWT действительно связаны через Retrofit API `YasnoApi` и Ktor routes. Базовые unit-тесты Android и backend проходят, `assembleDebug` собирается.

При этом проект нельзя считать production-ready. Найдены критические проблемы в сборочном качестве, API-контрактах и security-конфигурации:

- Android lint gate фактически красный: `lintDebug` падает с 46 errors и 163 warnings.
- Несколько пользовательских сценариев выглядят реализованными, но ломаются или сохраняют не все данные: фильтры мероприятий, история активности, создание СНО с категорией/тегами, заявки на мероприятия.
- Backend имеет опасные default-секреты и режимы, при которых JWT, пароль БД и password-reset токены могут стать известными.
- CI/CD проверяет Android, но почти не проверяет отдельный backend Gradle-проект.
- Документация и старые архитектурные артефакты местами описывают уже не текущее состояние и создают ложную картину реализации.

Самые проблемные зоны: Android lint/minSdk compatibility, client-server contract, event/application flows, security defaults, release signing, stale docs/skeleton.

Отдельное инфраструктурное ограничение теперь должно считаться production-риск-фактором: backend работает на очень слабом VPS (`1GB` RAM, `30GB` внутренней памяти, `1` виртуальное CPU-ядро). Такой сервер нельзя использовать для сборки backend, тяжелых миграций, параллельных maintenance jobs или неограниченных upload/list scenarios; deployment и runtime должны проектироваться вокруг жестких лимитов памяти, CPU и диска.

## 2. Методика проверки

Проверенные директории:

- `app/` - Android-клиент, Compose UI, ViewModel, domain, repositories, Room, Retrofit, Hilt, resources, tests.
- `backend/` - Ktor application, plugins, routes, repositories, DTO, Exposed tables, Docker, tests.
- `.github/workflows/` - CI/CD.
- `gradle/`, `build.gradle.kts`, `settings.gradle.kts` - Gradle-конфигурация.
- `docs/`, `architecture/`, `security/`, `data_model/`, `migration/`, `ci/`, `fastlane/` - документация, планы, старые артефакты, миграционные/релизные файлы.

Команды и проверки:

- `Get-ChildItem -Force` - структура корня.
- `rg --files -g '!**/build/**' -g '!**/.gradle/**' -g '!**/.idea/**'` - полный список файлов без generated/build.
- `rg -n -i "TODO|FIXME|stub|mock|fake|placeholder|hardcoded|temp|temporary|dummy|sample|test data|not implemented|unsupported|coming soon|заглушка|временно|не реализовано|потом|черновик" ...` - маркеры незавершенности.
- `rg -n "password|secret|token|key|dsn|keystore|credential|localhost|127...|allowCredentials|fallbackToDestructiveMigration|cleartext|http://"` - security/config sweep.
- `rg` по Retrofit annotations и Ktor routes - сверка Android API и backend routes.
- `.\gradlew.bat :app:testDebugUnitTest --continue` - успешно.
- `.\gradlew.bat :app:assembleDebug` - успешно, но с предупреждением о fallback signing.
- `.\gradlew.bat :app:lintDebug --continue` - упало: 46 errors, 163 warnings.
- `cd backend; .\gradlew.bat test --continue` - успешно.
- `docker --version; docker compose -f backend/docker-compose.yml config` - успешно, показало небезопасные default-секреты.
- `docker compose -f backend/docker-compose.server.yml config` - упало из-за обязательных env vars, например `POSTGRES_PASSWORD is missing a value`.
- `adb devices` - не выполнено: `adb` не найден, поэтому connected Android tests не запускались.
- `git status --short` / проверка `.git` - корень не является git-репозиторием в текущем workspace, поэтому tracked/untracked состояние проверить нельзя.

Ограничения:

- Динамическое ручное прохождение всех экранов на устройстве не выполнялось, потому что `adb` недоступен.
- Docker `up` с реальным backend не запускался, чтобы не менять состояние локальной БД/volume; проверялся `docker compose config`.
- Один ранний PowerShell-поиск по glob-паттернам был некорректно процитирован и упал; затем те же проверки были выполнены целевыми `rg`/`Get-Content` командами.

## 3. Критические проблемы P0

### P0-1. Android lint gate падает с реальными runtime/API ошибками

**Зона:** Android / CI/CD / Quality  
**Файлы:**

- `app/build/intermediates/lint_intermediate_text_report/debug/lintReportDebug/lint-results-debug.txt`
- `app/src/main/java/ru/yasno/app/notifications/NotificationSyncWorker.kt`
- `app/src/main/java/ru/yasno/app/data/remote/ApiMappers.kt`
- `app/src/main/java/ru/yasno/app/data/events/EventsRepositoryImpl.kt`
- `app/src/main/java/ru/yasno/app/ui/screen/messages/ChatViewModel.kt`
- `app/src/main/java/ru/yasno/app/ui/screen/messages/MessagesScreen.kt`
- `app/src/main/java/ru/yasno/app/ui/components/SocialContentCards.kt`
- `app/src/main/java/ru/yasno/app/YasnoApp.kt`
- `app/src/main/AndroidManifest.xml`
- `.github/workflows/pr-checks.yml`
- `.github/workflows/build-and-test.yml`

**Что найдено:**  
Команда `.\gradlew.bat :app:lintDebug --continue` завершилась ошибкой: 46 errors и 163 warnings. Основные error-группы:

- `MissingPermission`: `NotificationSyncWorker.kt:118` вызывает `NotificationManagerCompat.from(applicationContext).notify(...)` без явной проверки runtime permission / обработки `SecurityException`.
- `NewApi`: массовое использование `java.time.Instant`, `LocalDateTime`, `LocalDate`, `LocalTime`, `ZoneId`, `DateTimeFormatter` при `minSdk 24`; lint считает API 26 обязательным, а core library desugaring/guard не подтверждены.
- `NewApi`: `YasnoApp.kt:40` использует `PackageInfo.longVersionCode`, требующий API 28 при `minSdk 24`.
- `AppLinkUrlError`: `AndroidManifest.xml:56` - intent-filter для App Links не проходит lint.

**Почему это проблема:**  
CI workflows запускают `./gradlew lintDebug --continue` и release workflow запускает lint для release. Текущий проект имеет красный quality gate и потенциальные runtime-crash сценарии на API 24-25/Android 13+.

**Как проявляется для пользователя или системы:**  
На устройствах ниже API 26 возможны падения при форматировании дат/времени и работе с сообщениями/уведомлениями. На Android 13+ background notification sync может упасть или не показать уведомление при отклоненном permission. CI/PR/release pipeline блокируется lint-ошибками.

**Ожидаемое поведение:**  
`lintDebug` и release lint должны проходить; все API выше `minSdk` должны быть обернуты проверками, заменены совместимыми API или включено корректное desugaring; notification permission должен проверяться непосредственно перед notify.

**Фактическое поведение:**  
Lint падает. Часть кода использует API 26/28 без видимой защиты, а notification worker не проходит permission-check.

**Рекомендация по исправлению:**  
Разобрать lint errors как release blocker: добавить/проверить core library desugaring для `java.time` или заменить форматирование на совместимый слой; заменить `longVersionCode` на API-safe branch; добавить explicit permission guard/SecurityException handling для notification worker; исправить App Links intent filters и assetlinks.

**Статус:** Обнаружено, не исправлено.

### P0-2. Backend игнорирует query-параметры списка мероприятий

**Зона:** Backend / API contract / Android  
**Файлы:**

- `backend/src/main/kotlin/ru/yasno/api/routes/EventRoutes.kt`
- `app/src/main/java/ru/yasno/app/data/remote/YasnoApi.kt`
- `app/src/main/java/ru/yasno/app/data/events/EventsRepositoryImpl.kt`
- `app/src/main/java/ru/yasno/app/ui/screen/events/EventCatalogViewModel.kt`
- `app/src/main/java/ru/yasno/app/ui/screen/sno/SnoDetailViewModel.kt`

**Что найдено:**  
Android вызывает `GET api/v1/events` с `@Query("status")`, `@Query("category")`, `@Query("is_online")`, `@Query("sno_id")`, `@Query("q")`, `@Query("page")`, `@Query("size")`. Backend route `/api/v1/events` читает эти значения через `call.parameters[...]`, а не через `call.request.queryParameters[...]`.

**Почему это проблема:**  
В Ktor route parameters и query parameters - разные источники. Для `/events?category=conference&page=1` значения не гарантированно попадут в `call.parameters`. С высокой вероятностью фильтры/поиск/pagination backend не применяются.

**Как проявляется для пользователя или системы:**  
Каталог мероприятий, поиск, фильтры по категории/online/status и список мероприятий конкретного СНО могут показывать неотфильтрованные первые 20 событий. UI выглядит рабочим, но backend возвращает не тот набор.

**Ожидаемое поведение:**  
Backend должен читать query через `call.request.queryParameters`, применять фильтры и пагинацию, а Android должен получать ровно запрошенный slice.

**Фактическое поведение:**  
Backend route передает в `EventRepository.findAll` значения из `call.parameters`, что ломает контракт с Retrofit `@Query`.

**Рекомендация по исправлению:**  
Перевести чтение `status/category/is_online/sno_id/q/page/size` на `call.request.queryParameters`; добавить backend route tests на каждый query filter и Android contract test/mock-server case.

**Статус:** Обнаружено, не исправлено.

### P0-3. История активности недоступна из-за несовпадения scopeType в Android и backend

**Зона:** Android / Backend / API contract / Navigation  
**Файлы:**

- `app/src/main/java/ru/yasno/app/ui/navigation/Routes.kt`
- `app/src/main/java/ru/yasno/app/data/remote/YasnoApi.kt`
- `app/src/main/java/ru/yasno/app/data/social/SocialRepositoryImpl.kt`
- `backend/src/main/kotlin/ru/yasno/api/routes/SocialRoutes.kt`

**Что найдено:**  
Android routes формируют activity scope как `USER`, `SNO`, `EVENT`. Retrofit вызывает `GET api/v1/{scopeType}/{scopeId}/activity`. Backend generic route принимает только `users`, `sno`, `events`; все остальные значения дают `Activity scope not found`.

**Почему это проблема:**  
Это прямое несовпадение client-server contract. Экран истории активности выглядит подключенным, но для пользователя/СНО/мероприятия Android отправляет path, который backend не принимает.

**Как проявляется для пользователя или системы:**  
Переход в историю активности пользователя, СНО или мероприятия получает 404/ошибку вместо данных. Пользователь видит пустой/ошибочный экран при наличии backend-данных.

**Ожидаемое поведение:**  
Обе стороны должны использовать единые path-сегменты: либо Android передает `users/sno/events`, либо backend принимает `USER/SNO/EVENT` и нормализует.

**Фактическое поведение:**  
Android: `activity/USER/{id}` -> API `/api/v1/USER/{id}/activity`; backend разрешает только `/api/v1/users/{id}/activity`, `/api/v1/sno/{id}/activity`, `/api/v1/events/{id}/activity`.

**Рекомендация по исправлению:**  
Зафиксировать один canonical scope contract и покрыть его tests: route-generation unit test на Android и Ktor route tests для всех scope types.

**Статус:** Обнаружено, не исправлено.

### P0-4. Backend может стартовать с публично известными JWT/DB secret defaults

**Зона:** Backend / Security / Docker / Config  
**Файлы:**

- `backend/src/main/kotlin/ru/yasno/api/auth/JwtConfig.kt`
- `backend/src/main/resources/application.yaml`
- `backend/build.gradle.kts`
- `backend/docker-compose.yml`
- `backend/docker-compose.public.yml`
- `backend/docker-compose.dev.yml`
- `backend/run-dev.bat`

**Что найдено:**  
`JwtConfig` берет `JWT_SECRET` из env, а если его нет - из `application.yaml`, где указан `dev-secret-key-at-least-32-chars-long!!`. Docker dev/public compose используют fallback `change-me-in-production-min-32-chars!!`; database password defaults включают `yasno_secret`. `docker compose -f backend/docker-compose.yml config` подтвердил раскрытие этих значений в итоговой конфигурации.

**Почему это проблема:**  
Если такой compose/application config попадет в публичный или staging/prod запуск без env override, любой знающий default secret сможет подписать валидный JWT. DB password также предсказуем.

**Как проявляется для пользователя или системы:**  
Атакующий может подделать access token с нужным `sub`/`role`, получить доступ к защищенным routes, читать/менять данные пользователей, СНО, мероприятий, чатов.

**Ожидаемое поведение:**  
Production-like backend должен падать при отсутствии сильного `JWT_SECRET`/DB password; dev defaults должны быть жестко отделены от public/server compose и явно непригодны для публикации.

**Фактическое поведение:**  
Несколько путей запуска имеют рабочие fallback-секреты.

**Рекомендация по исправлению:**  
Разделить dev-only и server profiles; в public/server compose использовать `${JWT_SECRET:?required}` и `${DATABASE_PASSWORD:?required}`; в runtime проверять, что secret не равен известным defaults и имеет достаточную entropy/length.

**Статус:** Обнаружено, не исправлено.

### P0-5. Password reset токены попадают в логи по умолчанию

**Зона:** Backend / Security / Auth / Logging  
**Файлы:**

- `backend/src/main/kotlin/ru/yasno/api/service/EmailService.kt`
- `backend/src/main/kotlin/ru/yasno/api/plugins/CallLogging.kt`
- `backend/docker-compose.server.yml`
- `backend/src/main/kotlin/ru/yasno/api/service/PasswordResetService.kt`

**Что найдено:**  
`EmailServices.fromEnvironment()` по умолчанию выбирает `LoggingEmailService`, если `MAIL_DELIVERY_MODE` не равен `smtp`. `LoggingEmailService` пишет полный password reset link в info-log. `docker-compose.server.yml` задает `MAIL_DELIVERY_MODE: ${MAIL_DELIVERY_MODE:-logging}`. Кроме того, `CallLogging` пишет полный `call.request.uri`, то есть query string с reset token для routes вида validate-by-token тоже может попасть в access logs.

**Почему это проблема:**  
Password reset token является credential. Логи часто доступны шире, чем mailbox пользователя: CI artifacts, container logs, centralized logging, server support.

**Как проявляется для пользователя или системы:**  
Любой, кто читает backend logs, может получить reset ссылку и сменить пароль в пределах TTL.

**Ожидаемое поведение:**  
Reset token не должен логироваться в явном виде. Logging email mode допустим только как local dev, с явным opt-in и redaction.

**Фактическое поведение:**  
Default server compose использует logging mode; reset link печатается полностью.

**Рекомендация по исправлению:**  
Сделать SMTP/реальный delivery обязательным для server profile; redacted logging (`token=***`), убрать query из call logging или маскировать sensitive params; добавить тест/скан на отсутствие reset token в logs.

**Статус:** Обнаружено, не исправлено.

## 4. Высокий приоритет P1

### P1-1. Release/staging сборки могут быть подписаны debug key без явного fail-fast

**Зона:** Android / Release / CI/CD / Security  
**Файлы:**

- `app/build.gradle.kts`
- `.github/workflows/release.yml`

**Что найдено:**  
`releaseOrDebugSigning = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")`; `staging` и `release` используют этот signingConfig. Локальные команды `assembleDebug`/tests показывали предупреждение о fallback на debug signing при отсутствии release keystore.

**Почему это проблема:**  
Release artifact может быть собран с debug key и выглядеть валидной release-сборкой. Это ломает обновления, Play/App Links/cert fingerprint и может маскировать misconfiguration.

**Как проявляется для пользователя или системы:**  
Установленная release-версия не обновляется поверх предыдущей, App Links fingerprint не совпадает, distribution получает непригодный APK/AAB.

**Ожидаемое поведение:**  
Release должен падать без release keystore. Debug fallback допустим только для debug/local non-release variant.

**Фактическое поведение:**  
Release/staging имеют silent fallback path.

**Рекомендация по исправлению:**  
Fail-fast для `release`; для `staging` явно решить policy. Добавить Gradle check, который запрещает debug signing для release artifacts.

**Статус:** Обнаружено, не исправлено.

### P1-2. Backend Gradle-проект почти не покрыт CI

**Зона:** Backend / CI/CD / Quality  
**Файлы:**

- `.github/workflows/pr-checks.yml`
- `.github/workflows/build-and-test.yml`
- `.github/workflows/release.yml`
- `.github/workflows/e2e-tests.yml`
- `backend/build.gradle.kts`

**Что найдено:**  
Workflows запускают root `./gradlew` для Android tasks (`testDebugUnitTest`, `lintDebug`, `assembleDebug`, `testReleaseUnitTest`). Backend находится в отдельном Gradle-проекте `backend`, но workflow steps с `cd backend; ./gradlew test/build` не найдены.

**Почему это проблема:**  
Изменения backend routes, repositories, DTO, schema и security могут попасть в main/release без backend tests/build.

**Как проявляется для пользователя или системы:**  
Android может быть зеленым, но backend endpoint не компилируется, падает или меняет контракт.

**Ожидаемое поведение:**  
PR/release CI должен отдельно собирать и тестировать backend, а также проверять Docker compose config для server profile.

**Фактическое поведение:**  
Локально `cd backend; .\gradlew.bat test --continue` проходит, но CI этого не делает.

**Рекомендация по исправлению:**  
Добавить backend jobs: `cd backend && ./gradlew test build`, Docker image build/config, route contract tests.

**Статус:** Обнаружено, не исправлено.

### P1-3. Создание СНО собирает category/tags в UI, но backend их не сохраняет

**Зона:** Android / Backend / API contract / Product  
**Файлы:**

- `app/src/main/java/ru/yasno/app/ui/screen/create/CreateSnoScreen.kt`
- `app/src/main/java/ru/yasno/app/ui/screen/create/CreateSnoViewModel.kt`
- `app/src/main/java/ru/yasno/app/domain/sno/CreateSnoUseCase.kt`
- `app/src/main/java/ru/yasno/app/data/sno/SnoRepositoryImpl.kt`
- `app/src/main/java/ru/yasno/app/data/remote/YasnoApi.kt`
- `backend/src/main/kotlin/ru/yasno/api/model/Dto.kt`
- `backend/src/main/kotlin/ru/yasno/api/repository/SnoRepository.kt`

**Что найдено:**  
Create SNO UI содержит поля `category` и `tagsInput`; ViewModel передает их в `CreateSnoInput`; use case создает domain `Sno(category=...)`. Но `SnoRepositoryImpl.createSno()` отправляет `CreateSnoRequest(fullName, description, universityId, profileImageUrl)`. Android DTO и backend DTO не имеют `category`/`tags`; backend schema для СНО также не хранит tags/category как create contract.

**Почему это проблема:**  
Пользователь вводит данные, UI выглядит полноценным, но часть данных молча теряется.

**Как проявляется для пользователя или системы:**  
После создания СНО тематика/теги не отображаются в деталях и фильтрах; список категорий СНО пустой или неполный.

**Ожидаемое поведение:**  
Либо поля должны быть удалены/скрыты до backend-поддержки, либо contract/schema/repository должны сохранять category/tags.

**Фактическое поведение:**  
Данные собираются на клиенте и отбрасываются при отправке.

**Рекомендация по исправлению:**  
Синхронизировать product decision: добавить поля в backend DTO/table/mappers/API или убрать поля из UI. Добавить contract test на CreateSnoRequest.

**Статус:** Обнаружено, не исправлено.

### P1-4. Заявки на мероприятия создаются как PENDING, но нет полноценного Android-сценария рассмотрения

**Зона:** Android / Backend / Events / Product  
**Файлы:**

- `backend/src/main/kotlin/ru/yasno/api/repository/ApplicationRepository.kt`
- `backend/src/main/kotlin/ru/yasno/api/routes/EventRoutes.kt`
- `app/src/main/java/ru/yasno/app/data/remote/YasnoApi.kt`
- `app/src/main/java/ru/yasno/app/data/events/EventsRepositoryImpl.kt`
- `app/src/main/java/ru/yasno/app/domain/events/EventDetailUseCases.kt`
- `app/src/main/java/ru/yasno/app/ui/screen/events/EventDetailScreen.kt`

**Что найдено:**  
Backend `ApplicationRepository.create` всегда создает заявку со статусом `PENDING`; backend имеет `GET /events/{eventId}/applications` и `PUT /applications/{id}/status`. Android `YasnoApi` содержит создание/отмену заявки, но не содержит endpoints для списка заявок мероприятия и изменения статуса. `EventsRepositoryImpl.registerForEvent` после POST сразу вызывает `sessionStateStore.markEventRegistered(eventId)`.

**Почему это проблема:**  
Процесс регистрации выглядит для участника как завершенная регистрация, хотя backend-модель требует рассмотрение заявки. Организатору/ответственному нечем массово approve/reject заявки с Android-клиента.

**Как проявляется для пользователя или системы:**  
Участник считает себя зарегистрированным, хотя заявка в `PENDING`; организатор не видит/не обрабатывает заявки на мероприятие; вместимость считается по `PENDING + APPROVED`, что может блокировать реальные регистрации.

**Ожидаемое поведение:**  
UI должен различать `pending/approved/rejected`, а organizer UI должен иметь экран заявок с approve/reject.

**Фактическое поведение:**  
Client-side state превращает successful POST в "registered", а backend review endpoints не выведены в Android API/UI.

**Рекомендация по исправлению:**  
Добавить ApplicationStatus в Android domain/UI, список заявок мероприятия и actions approve/reject для ответственных; синхронизировать labels и counters.

**Статус:** Обнаружено, не исправлено.

### P1-5. Google auth route зарегистрирован, но всегда возвращает 501 — исправлено

**Зона:** Backend / Android / Auth / Product  
**Файлы:**

- `backend/src/main/kotlin/ru/yasno/api/routes/AuthRoutes.kt`
- `backend/src/main/kotlin/ru/yasno/api/model/Dto.kt`
- `app/src/main/java/ru/yasno/app/data/remote/AuthRequestPolicy.kt`
- `app/src/main/res/values/strings.xml`
- `backend/src/main/kotlin/ru/yasno/api/service/GoogleAuthService.kt`
- `app/src/main/java/ru/yasno/app/ui/screen/auth/LoginScreen.kt`
- `app/src/main/java/ru/yasno/app/auth/LoginViewModel.kt`

**Что найдено:**  
Было: backend имел `POST /api/v1/auth/google`, но внутри TODO и ответ `HttpStatusCode.NotImplemented`. Android `AuthRequestPolicy` уже считал `/api/v1/auth/google` unauthenticated route, а resources содержали строки Google/Facebook login без активного Retrofit метода/полного UI-сценария.

**Почему это проблема:**  
API выглядит как часть auth contract, но не работает. Это создает ложное ожидание у frontend/product/QA.

**Как проявляется для пользователя или системы:**  
Если Google login будет включен кнопкой/feature flag, пользователь получит 501 вместо авторизации.

**Ожидаемое поведение:**  
Либо endpoint скрыт/удален до реализации, либо полностью реализована проверка Google ID token и Android client flow.

**Фактическое поведение:**  
Исправлено: route принимает `{ "id_token": "..." }`, проверяет Google ID token через `GoogleIdTokenVerifier`, находит/создает/безопасно привязывает пользователя и возвращает обычный `AuthResponse`. Android получает ID token через Credential Manager, отправляет его через Retrofit и сохраняет access/refresh tokens тем же путем, что email login/register.

**Рекомендация по исправлению:**  
Выполнено: реализованы backend verification, nullable `users.google_sub` с уникальным индексом, safe-linking policy, Retrofit method, repository/ViewModel/UI flow и тесты. Реальные OAuth client IDs остаются только в `GOOGLE_CLIENT_IDS` на backend и `GOOGLE_WEB_CLIENT_ID` в `local.properties`/env Android build.

**Статус:** Исправлено локально; backend `test`, Android `:app:testDebugUnitTest` и `:app:assembleDebug` проходят. Public E2E с реальным Google token требует HTTPS/tunnel и настроенных OAuth client IDs.

### P1-6. Backend изменяет схему БД на старте без версионированных миграций

**Зона:** Backend / Database / Operations  
**Файлы:**

- `backend/src/main/kotlin/ru/yasno/api/config/DatabaseConfig.kt`
- `backend/src/main/resources/db/migration/V1__current_schema.sql`
- `backend/DOCKER_SERVER_MIGRATION.md`

**Что найдено:**  
Исправлено: runtime schema sync удален из startup path. Перед подключением Exposed backend запускает Flyway migrations из `db/migration`; текущая схема зафиксирована в `V1__current_schema.sql`, а baseline для существующей БД включается только явным `DATABASE_BASELINE_ON_MIGRATE=true`.

**Почему это проблема:**  
Авто-синхронизация схемы плохо контролирует порядок, rollback, data migration и review. Production DB может получить несовместимые изменения без явной миграции.

**Как проявляется для пользователя или системы:**  
После deploy schema drift может привести к ошибкам runtime, неатомарным изменениям таблиц, блокировкам или невозможности rollback.

**Ожидаемое поведение:**  
Версионированные миграции с явным порядком, проверкой и rollback policy.

**Фактическое поведение:**  
Flyway выполняет версионированные миграции до подключения Exposed. `SchemaUtils.createMissingTablesAndColumns(...)` и ручные compat-`ALTER` из startup удалены.

**Рекомендация по исправлению:**  
Выполнено: добавлен Flyway, Docker больше не монтирует `init.sql`, dev seed вынесен в отдельный manual SQL, а server runbook описывает backup и one-time baseline для существующей БД.

**Статус:** Исправлено локально; требуется production rollout с backup/schema review и одноразовым baseline-флагом для уже существующей БД.

### P1-7. Upload route принимает файл целиком до size validation и не проверяет размеры WEBP/GIF

**Зона:** Backend / Uploads / Security / Reliability  
**Файлы:**

- `backend/src/main/kotlin/ru/yasno/api/routes/UploadRoutes.kt`
- `backend/src/main/kotlin/ru/yasno/api/repository/UploadedImageRepository.kt`

**Что найдено:**  
`receiveMultipart().readAllParts()` читает все части; file stream копируется в `uploadsDir`, и только после записи проверяется `outputFile.length() in 1..maxImageBytes`. Для `webp`/`gif` `readImageDimensions` возвращает `null to null`, то есть dimension limit не применяется.

**Почему это проблема:**  
Большой multipart может занять память/диск до отказа. WEBP/GIF могут быть огромными по пикселям и пройти без dimension check.

**Как проявляется для пользователя или системы:**  
Злоумышленник или ошибочный клиент может перегрузить storage/memory; backend будет занят записью и cleanup уже после факта.

**Ожидаемое поведение:**  
Streaming validation с лимитом bytes во время чтения, reject oversized upload до полной записи, dimension validation для всех разрешенных типов или запрет типов без проверки.

**Фактическое поведение:**  
Проверка происходит после записи, а WEBP/GIF не проверяются по размерам.

**Рекомендация по исправлению:**  
Переписать upload на streaming copy with byte cap; добавить request/body limits на Ktor/proxy; валидировать magic bytes/MIME/dimensions для всех типов.

**Статус:** Обнаружено, не исправлено.

### P1-8. Android fallback хранит токены и DB passphrase в plain SharedPreferences

**Зона:** Android / Security / Storage  
**Файлы:**

- `app/src/main/java/ru/yasno/app/auth/EncryptedTokenStorage.kt`
- `app/src/main/java/ru/yasno/app/data/local/DatabasePassphraseProvider.kt`

**Что найдено:**  
Если `EncryptedSharedPreferences` недоступен, код логирует warning и переключается на обычный `context.getSharedPreferences(...)`. Это касается access/refresh токенов и SQLCipher passphrase.

**Почему это проблема:**  
Fallback снижает уровень защиты без fail-fast. На части устройств/эмуляторов/сломанных keystore токены и ключ БД сохраняются в plain app prefs.

**Как проявляется для пользователя или системы:**  
При компрометации backup/root/debug extraction можно получить refresh token и ключ к локальной базе.

**Ожидаемое поведение:**  
Для release - fail closed или secure alternative; plain fallback только в debug/test с явной telemetry/flag.

**Фактическое поведение:**  
Fallback включен в production code path.

**Рекомендация по исправлению:**  
Разделить debug/release policy: в release не сохранять токены при недоступной crypto; добавить метрику/ошибку и tests.

**Статус:** Обнаружено, не исправлено.

### P1-9. CORS разрешает credentials и HTTP scheme для configured hosts

**Зона:** Backend / Security / CORS  
**Файлы:**

- `backend/src/main/kotlin/ru/yasno/api/plugins/Cors.kt`
- `backend/src/main/resources/application.yaml`
- `backend/docker-compose.yml`
- `backend/docker-compose.public.yml`

**Что найдено:**  
`allowCredentials = true`. Для каждого configured host вызывается `allowHost(host, schemes = listOf("http", "https"))`.

**Почему это проблема:**  
Если host production-домена разрешен и по `http`, браузерный клиент на insecure origin может отправлять credentialed requests. Это расширяет attack surface.

**Как проявляется для пользователя или системы:**  
Web/admin/frontend integration может случайно работать с credentials через HTTP origin; MITM/локальные сети получают больше возможностей.

**Ожидаемое поведение:**  
Production hosts должны разрешаться только по `https`; `http` только для localhost/dev hosts.

**Фактическое поведение:**  
Все configured hosts получают и `http`, и `https`.

**Рекомендация по исправлению:**  
Разнести dev/prod CORS; явно парсить scheme из env или разрешать HTTP только для localhost.

**Статус:** Обнаружено, не исправлено.

### P1-10. Локальная Android-конфигурация указывает на временный trycloudflare host

**Зона:** Android / Environment / Reproducibility / Security  
**Файлы:**

- `local.properties`
- `app/build.gradle.kts`
- `docs/SERVER_CONNECTIVITY_HISTORY.md`

**Что найдено:**  
В workspace есть `local.properties` с `YASNO_API_BASE_URL=https://spots-exploration-secretary-blocked.trycloudflare.com/` и `YASNO_AUTH_MODE=remote`. Debug build берет `API_BASE_URL` из `local.properties`.

**Почему это проблема:**  
Quick tunnel URL временный и неканонический. Debug-сборка может ходить в чужой/устаревший/недоступный endpoint. Так как `.git` отсутствует, невозможно проверить, tracked ли этот файл.

**Как проявляется для пользователя или системы:**  
QA/dev build внезапно теряет backend или отправляет реальные токены/данные в неправильный host.

**Ожидаемое поведение:**  
Локальные overrides не должны попадать в общий workspace/commit; canonical default должен быть `https://api.yasno.ru/`, quick tunnel только явно и временно.

**Фактическое поведение:**  
Текущий workspace debug API URL указывает на trycloudflare.

**Рекомендация по исправлению:**  
Проверить `.gitignore`/tracked state; убрать конкретный URL из shared config; добавить build-time warning/fail для non-canonical public tunnel, если это не explicit dev flag.

**Статус:** Обнаружено, не исправлено.

### P1-11. Частичные ошибки загрузки превращаются в пустые блоки UI

**Зона:** Android / State management / UX / Error handling  
**Файлы:**

- `app/src/main/java/ru/yasno/app/domain/home/HomeFeedUseCases.kt`
- `app/src/main/java/ru/yasno/app/domain/profile/ProfileUseCases.kt`
- `app/src/main/java/ru/yasno/app/domain/search/SearchContentUseCases.kt`
- `app/src/main/java/ru/yasno/app/domain/sno/SnoDetailUseCases.kt`
- `app/src/main/java/ru/yasno/app/ui/screen/home/HomeViewModel.kt`
- `app/src/main/java/ru/yasno/app/ui/screen/profile/ProfileViewModel.kt`

**Что найдено:**  
Несколько use case используют `getOrNull()` / `getOrDefault(emptyList())` для независимых backend calls. Ошибка social feed, user search, SNO events или profile relation blocks может превратиться в пустой список, если другая часть данных загрузилась.

**Почему это проблема:**  
UI показывает "нет данных", хотя фактически произошла ошибка сети/контракта/авторизации. Это маскирует broken integrations.

**Как проявляется для пользователя или системы:**  
Профиль, поиск, главная или СНО выглядят пустыми; retry/error не появляется или появляется только частично.

**Ожидаемое поведение:**  
Для каждого независимого блока должен быть явный `Loading/Error/Empty/Success` или aggregated partial error.

**Фактическое поведение:**  
Ошибки некоторых blocks проглатываются и заменяются empty state.

**Рекомендация по исправлению:**  
Ввести block-level UI state/error для feed/profile/search/SNO detail; добавить tests на partial failure.

**Статус:** Обнаружено, не исправлено.

### P1-12. Android App Links заявлены, но assetlinks/fingerprint configuration неполная

**Зона:** Android / Backend / Deep links / Release  
**Файлы:**

- `app/src/main/AndroidManifest.xml`
- `backend/src/main/resources/application.yaml`
- `backend/src/main/kotlin/ru/yasno/api/plugins/Routing.kt`
- `backend/docker-compose.server.yml`

**Что найдено:**  
Manifest содержит `android:autoVerify="true"`, но lint выдает `AppLinkUrlError`. Backend config имеет пустые `android.assetlinks.releaseSha256` и `debugSha256`; server compose также допускает empty defaults.

**Почему это проблема:**  
Deep links выглядят настроенными, но Android App Links verification может не пройти.

**Как проявляется для пользователя или системы:**  
Ссылки `https://api.yasno.ru/...` или `https://yasno.ru/...` могут открываться в браузере/chooser, а не напрямую в приложении; notification/deep link сценарии нестабильны.

**Ожидаемое поведение:**  
Valid intent filters + доступный `/.well-known/assetlinks.json` с release/debug package и SHA-256 fingerprints.

**Фактическое поведение:**  
Lint error и пустые fingerprints по умолчанию.

**Рекомендация по исправлению:**  
Исправить manifest data tags, сделать release SHA обязательным для server profile, добавить integration check `curl /.well-known/assetlinks.json`.

**Статус:** Обнаружено, не исправлено.

## 5. Средний приоритет P2

### P2-1. StubAuthRepository остается runtime-selectable

**Зона:** Android / Auth / Architecture  
**Файлы:**

- `app/src/main/java/ru/yasno/app/auth/AuthModule.kt`
- `app/src/main/java/ru/yasno/app/auth/StubAuthRepository.kt`
- `app/build.gradle.kts`
- `local.properties`

**Что найдено:**  
Auth implementation выбирается через `BuildConfig.AUTH_REPOSITORY_MODE`. Значение `"stub"` подключает `StubAuthRepository`, который хранит пользователей/пароли в памяти и генерирует `stub_token_*`.

**Почему это проблема:**  
В production-like сборку можно случайно включить fake auth. Это ломает backend integration и security assumptions.

**Как проявляется для пользователя или системы:**  
Пользователь авторизуется локально, но backend API с таким токеном не работает; QA получает ложные результаты.

**Ожидаемое поведение:**  
Stub auth только в debug/test source set или под явным compile-time guard, невозможен в release.

**Фактическое поведение:**  
Режим выбирается строкой из env/local properties.

**Рекомендация по исправлению:**  
Запретить `AUTH_REPOSITORY_MODE=stub` для staging/release; перенести stub в debug/test или добавить Gradle validation.

**Статус:** Обнаружено, не исправлено.

### P2-2. Domain repository interfaces содержат default methods с UnsupportedOperationException

**Зона:** Android / Architecture / Testability  
**Файлы:**

- `app/src/main/java/ru/yasno/app/domain/events/EventsRepository.kt`
- `app/src/main/java/ru/yasno/app/domain/sno/SnoRepository.kt`
- `app/src/main/java/ru/yasno/app/domain/social/SocialRepository.kt`
- `app/src/main/java/ru/yasno/app/domain/profile/PublicProfileRepository.kt`

**Что найдено:**  
Интерфейсы domain repositories имеют default implementations, возвращающие `Result.failure(UnsupportedOperationException(...))`. В `SocialRepository` также есть default upload metadata path.

**Почему это проблема:**  
Интерфейс выглядит расширенным, но реализация может забыть override и получить runtime failure только при достижении сценария. Это снижает контрактную строгость.

**Как проявляется для пользователя или системы:**  
Новый use case может вызвать метод, который компилируется, но всегда возвращает "not implemented".

**Ожидаемое поведение:**  
Методы, требуемые production use cases, должны быть abstract и обязательно реализованы; default only для действительно optional behavior с явной документацией.

**Фактическое поведение:**  
Много default failures в основных domain contracts.

**Рекомендация по исправлению:**  
Сделать production methods abstract; fake/test repos реализовать явно; добавить tests, которые проходят по всем injected repositories.

**Статус:** Обнаружено, не исправлено.

### P2-3. SampleData находится в main source set

**Зона:** Android / Dead code / Product risk  
**Файлы:**

- `app/src/main/java/ru/yasno/app/data/SampleData.kt`
- `app/src/main/java/ru/yasno/app/ui/screen/home/HomeScreenPreview.kt`
- `app/src/main/java/ru/yasno/app/ui/screen/events/EventDetailScreenPreview.kt`
- `app/src/main/java/ru/yasno/app/ui/screen/sno/SnoScreenPreviews.kt`
- `app/src/main/java/ru/yasno/app/ui/screen/profile/ProfileScreenPreview.kt`

**Что найдено:**  
`SampleData.kt` содержит комментарий, что это UI placeholder data for screens not connected to backend. Текущие активные ссылки выглядят preview-only, но файл лежит в `main`.

**Почему это проблема:**  
Preview/sample данные легко случайно использовать в runtime коде. Документация также до сих пор местами утверждает, что приложение работает на SampleData.

**Как проявляется для пользователя или системы:**  
При будущих изменениях экран может снова начать показывать sample данные вместо backend/cache.

**Ожидаемое поведение:**  
Sample data должен жить в preview/debug/test source set или быть явно изолирован.

**Фактическое поведение:**  
SampleData доступен production code.

**Рекомендация по исправлению:**  
Перенести в debug/preview package или заменить previews fixture factories.

**Статус:** Обнаружено, не исправлено.

### P2-4. `architecture/skeleton` содержит старые параллельные реализации

**Зона:** Architecture / Dead code / Documentation  
**Файлы:**

- `architecture/skeleton/**`
- `architecture/skeleton/core/network/api/EventsApi.kt`
- `architecture/skeleton/feature/sno/viewmodel/SnoManagementViewModel.kt`
- `architecture/skeleton/feature/profile/ui/ProfileScreen.kt`
- `architecture/skeleton/core/network/di/NetworkModule.kt`

**Что найдено:**  
В skeleton лежит старый/целевой код с Firebase/MockK/TODO/placeholder и альтернативными API/feature implementations. Он не является активным Gradle source set, но повторяет сущности текущего приложения.

**Почему это проблема:**  
Разработчики и аудит могут перепутать активную реализацию с skeleton; поиск по репозиторию дает ложные TODO/mock/stub findings.

**Как проявляется для пользователя или системы:**  
Новые изменения могут быть внесены в неактивные файлы или старые выводы попадут в roadmap как текущие дефекты.

**Ожидаемое поведение:**  
Skeleton должен быть явно архивирован/помечен или удален после стабилизации реальной реализации.

**Фактическое поведение:**  
Старые реализации продолжают жить рядом с production code.

**Рекомендация по исправлению:**  
Решить ownership: перенести в отдельный архив docs, удалить из code search или снабдить README/исключениями tooling.

**Статус:** Обнаружено, не исправлено.

### P2-5. Debug network security разрешает cleartext и user certificates глобально

**Зона:** Android / Security / Debug builds  
**Файлы:**

- `app/src/debug/res/xml/network_security_config.xml`
- `app/src/main/res/xml/network_security_config.xml`
- `app/build.gradle.kts`

**Что найдено:**  
Debug network security config содержит `<base-config cleartextTrafficPermitted="true">` и trust anchors `system` + `user`. Lint также выдал warnings `AcceptsUserCertificates` и `InsecureBaseConfiguration`.

**Почему это проблема:**  
Даже если это debug-only, такие builds часто используются QA и могут передавать реальные credentials. User CAs и cleartext упрощают MITM.

**Как проявляется для пользователя или системы:**  
Debug/QA build может отправлять токены на HTTP host или через доверенный пользовательский CA.

**Ожидаемое поведение:**  
Cleartext/user CAs ограничены конкретными localhost/dev domains; remote public hosts используют HTTPS/pinning.

**Фактическое поведение:**  
Debug base-config глобально ослаблен.

**Рекомендация по исправлению:**  
Сузить debug exception до `localhost`, `10.0.2.2`, LAN dev hosts; запретить user CAs для public API.

**Статус:** Обнаружено, не исправлено.

### P2-6. Debug HTTP BODY logging может раскрывать Authorization и payload

**Зона:** Android / Security / Logging  
**Файлы:**

- `app/src/main/java/ru/yasno/app/data/remote/NetworkModule.kt`

**Что найдено:**  
В debug builds подключается `HttpLoggingInterceptor.Level.BODY`. Redaction для `Authorization`, refresh tokens, password reset payloads не настроен.

**Почему это проблема:**  
BODY/headers logs могут содержать JWT, email/password, reset token, личные сообщения, профили.

**Как проявляется для пользователя или системы:**  
Логи debug/QA устройства или CI могут раскрыть sensitive data.

**Ожидаемое поведение:**  
Sensitive headers/body fields должны редактироваться или логирование должно быть ограничено.

**Фактическое поведение:**  
Debug logging включен на BODY без redaction.

**Рекомендация по исправлению:**  
Добавить `redactHeader("Authorization")`, не логировать auth/password/chat bodies, или включать BODY только explicit local flag.

**Статус:** Обнаружено, не исправлено.

### P2-7. Chat read receipt count использует strict greater и может недосчитать прочтения

**Зона:** Backend / Chat / Data consistency  
**Файлы:**

- `backend/src/main/kotlin/ru/yasno/api/repository/ChatRepository.kt`

**Что найдено:**  
`markRead` сохраняет `lastReadAt` как `createdAt` выбранного сообщения. `readByCount(chatId, messageCreatedAt)` считает пользователей, у которых `ChatReadStates.lastReadAt greater messageCreatedAt`.

**Почему это проблема:**  
Пользователь, прочитавший ровно это сообщение, имеет `lastReadAt == messageCreatedAt` и не попадет в `readByCount`.

**Как проявляется для пользователя или системы:**  
Счетчик прочтений сообщения может быть меньше фактического, особенно для последнего прочитанного сообщения.

**Ожидаемое поведение:**  
Read receipt должен учитывать `lastReadAt >= messageCreatedAt` или сравнивать порядок сообщений/ID.

**Фактическое поведение:**  
Используется strict `greater`.

**Рекомендация по исправлению:**  
Изменить условие на greater-or-equal или хранить/сравнивать lastReadMessageId/order; добавить repository test.

**Статус:** Обнаружено, не исправлено.

### P2-8. Индикатор realtime-чата может быть true при polling fallback

**Зона:** Android / Chat / State management  
**Файлы:**

- `app/src/main/java/ru/yasno/app/data/chat/ChatRepositoryImpl.kt`
- `app/src/main/java/ru/yasno/app/ui/screen/messages/ChatViewModel.kt`

**Что найдено:**  
`ChatRepositoryImpl.observeEvents` при ошибке WebSocket делает `.catch { ... pollEvents(cursor).collect { emit(it) } }`. ViewModel выставляет `isRealtimeConnected = true` в `.onStart` и снова true при событиях.

**Почему это проблема:**  
UI не различает WebSocket и polling fallback. Индикатор realtime вводит пользователя/QA в заблуждение.

**Как проявляется для пользователя или системы:**  
При падении WebSocket события продолжают приходить polling-ом, но UI может показывать realtime connected.

**Ожидаемое поведение:**  
Состояние transport должно отражать `websocket/polling/disconnected`.

**Фактическое поведение:**  
Flow событий не несет информацию о transport; ViewModel выставляет boolean оптимистично.

**Рекомендация по исправлению:**  
Вернуть из repository transport state или отдельный Flow connection status; покрыть fallback test.

**Статус:** Обнаружено, не исправлено.

### P2-9. Room debug fallbackToDestructiveMigration может скрывать проблемы миграций

**Зона:** Android / Database / Testing  
**Файлы:**

- `app/src/main/java/ru/yasno/app/data/local/DatabaseModule.kt`
- `app/src/main/java/ru/yasno/app/data/local/YasnoDatabase.kt`
- `app/src/main/java/ru/yasno/app/data/local/DatabaseMigrations.kt`
- `app/schemas/ru.yasno.app.data.local.YasnoDatabase/**`

**Что найдено:**  
Room database version 10 использует SQLCipher и migrations, но builder включает `.apply { if (BuildConfig.DEBUG) fallbackToDestructiveMigration() }`.

**Почему это проблема:**  
Debug/QA builds могут уничтожать локальную БД вместо выявления миграционной ошибки. Это маскирует проблемы до release.

**Как проявляется для пользователя или системы:**  
На debug данные пропадают при schema mismatch; migration tests могут не покрыть реальный upgrade path.

**Ожидаемое поведение:**  
Даже debug должен по умолчанию выполнять migrations; destructive fallback только explicit dev reset.

**Фактическое поведение:**  
Debug source path разрешает destructive migration.

**Рекомендация по исправлению:**  
Сделать fallback opt-in через dev flag; расширить migration tests.

**Статус:** Обнаружено, не исправлено.

### P2-10. Профиль содержит education-поля как read model, но edit contract их не поддерживает

**Зона:** Android / Backend / Product / API contract  
**Файлы:**

- `app/src/main/java/ru/yasno/app/domain/profile/UserProfile.kt`
- `app/src/main/java/ru/yasno/app/ui/screen/profile/ProfileScreen.kt`
- `app/src/main/java/ru/yasno/app/data/remote/YasnoApi.kt`
- `backend/src/main/kotlin/ru/yasno/api/model/Dto.kt`
- `backend/src/main/kotlin/ru/yasno/api/repository/UserRepository.kt`

**Что найдено:**  
Backend `UserResponse` содержит `university_id/university_name/profile_description`, но update request поддерживает имя/фамилию/отчество/profile_description/avatar/social links, не faculty/specialty/year. Android profile previews/domain имеют `faculty`, `specialty`, `yearOfStudy`, но реальная update-логика не сохраняет эти поля.

**Почему это проблема:**  
Product expectations вокруг личного кабинета/публичного профиля могут расходиться с backend contract.

**Как проявляется для пользователя или системы:**  
Поля образования видны/ожидаются в макетах/документации, но не являются редактируемыми/персистентными.

**Ожидаемое поведение:**  
Явно read-only fields или полноценный update contract.

**Фактическое поведение:**  
Модель и previews шире, чем backend persistence.

**Рекомендация по исправлению:**  
Согласовать product contract и убрать fake/edit expectations или добавить backend поля/migrations/update UI.

**Статус:** Обнаружено, не исправлено.

### P2-11. Формальные product roles и технические роли используют разные словари

**Зона:** Android / Backend / Authorization / Product rules  
**Файлы:**

- `app/src/main/java/ru/yasno/app/domain/sno/SnoRole.kt`
- `app/src/main/java/ru/yasno/app/data/remote/ApiMappers.kt`
- `backend/src/main/kotlin/ru/yasno/api/model/Tables.kt`
- `backend/src/main/kotlin/ru/yasno/api/repository/SnoRepository.kt`
- `docs/product/ROLES_AND_PERMISSIONS.md`

**Что найдено:**  
В product context используются owner/admin/participant/subscriber; в Android/backend встречаются `LEADER`, `MEMBER`, `CHAIRMAN`, `DEPUTY`, `SECRETARY`, `SNO_OWNER`, `ADMIN`. Часть маппинга нормализует роли, но словари фрагментированы.

**Почему это проблема:**  
Authorization/UI checks легко рассинхронизировать. Новая роль может быть добавлена в один слой и не распознана в другом.

**Как проявляется для пользователя или системы:**  
Кнопки управления СНО/мероприятиями могут появляться не тем пользователям или скрываться у владельца/админа.

**Ожидаемое поведение:**  
Единый role enum/contract и явная матрица permissions.

**Фактическое поведение:**  
Несколько naming systems сосуществуют.

**Рекомендация по исправлению:**  
Ввести canonical role vocabulary на API boundary и contract tests для permissions.

**Статус:** Обнаружено, не исправлено.

## 6. Низкий приоритет P3 / технический долг

### P3-1. Документация местами устарела и противоречит текущему коду

**Зона:** Documentation / Architecture  
**Файлы:**

- `docs/UI_AUDIT_FOR_DESIGNER.md`
- `backend/API.md`
- `CODE_REVIEW.md`
- `ANDROID_RELEASE_AUDIT.md`
- `docs/product/ROADMAP.md`
- `docs/product/BUSINESS_RULES.md`
- `docs/product/API_CONTRACTS.md`

**Что найдено:**  
Документы одновременно утверждают старые stub/sample состояния и новые реализованные flows. Например, старые документы говорят, что события/СНО работают на SampleData, что subscriptions local-only, что chat MVP не имеет unread/realtime/moderation; текущий код уже имеет remote repositories, backend subscriptions, chat events/read state/moderation.

**Почему это проблема:**  
Документация вводит в заблуждение QA, product и новых разработчиков.

**Как проявляется для пользователя или системы:**  
Исправления могут планироваться по устаревшим проблемам, а реальные текущие дефекты будут пропущены.

**Ожидаемое поведение:**  
Документация должна быть помечена как historical или актуализирована.

**Фактическое поведение:**  
Старые и новые утверждения смешаны.

**Рекомендация по исправлению:**  
Разделить `current-state` и `archive`; обновить API/roadmap/business docs после contract fixes.

**Статус:** Обнаружено, не исправлено.

### P3-2. Много unused resources и устаревших строк

**Зона:** Android / Resources / Technical debt  
**Файлы:**

- `app/src/main/res/values/strings.xml`
- `app/build/intermediates/lint_intermediate_text_report/debug/lintReportDebug/lint-results-debug.txt`

**Что найдено:**  
Lint показывает множество `UnusedResources`: auth error strings, Google/Facebook buttons, profile strings, chat errors, create SNO pending strings, etc.

**Почему это проблема:**  
Ресурсы создают шум и могут отражать старые/неподключенные UI-сценарии.

**Как проявляется для пользователя или системы:**  
Разработчик может принять строку за активный сценарий; локализация/поддержка дороже.

**Ожидаемое поведение:**  
Неиспользуемые ресурсы удалены или помечены как planned/kept.

**Фактическое поведение:**  
Unused resources остаются.

**Рекомендация по исправлению:**  
После стабилизации flows очистить strings или добавить suppress только для сознательно сохраненных ресурсов.

**Статус:** Обнаружено, не исправлено.

### P3-3. В `app/` лежат generated/log artifacts

**Зона:** Repository hygiene  
**Файлы:**

- `app/gradle-info.out.log`
- `app/gradle-info2.out.log`
- `app/gradle-test.out.log`
- `app/datarepo-test.out.log`
- `app/*.err.log`

**Что найдено:**  
В Android module root лежат `.out.log`/`.err.log` файлы, включая большие `gradle-info*.out.log`.

**Почему это проблема:**  
Логи засоряют репозиторий, могут содержать local paths/env и усложняют поиск.

**Как проявляется для пользователя или системы:**  
Аудит/grep выдает лишние результаты; repository size растет.

**Ожидаемое поведение:**  
Generated logs не должны храниться в source tree.

**Фактическое поведение:**  
Логи лежат рядом с build.gradle.

**Рекомендация по исправлению:**  
Проверить tracked state, удалить/заигнорировать log artifacts после отдельного разрешения на cleanup.

**Статус:** Обнаружено, не исправлено.

### P3-4. Workspace не содержит `.git`, нельзя проверить tracked/untracked state

**Зона:** Repository / Audit limitation  
**Файлы:**

- `.git`
- `local.properties`
- `PROBLEM.md`

**Что найдено:**  
`Test-Path .git` возвращает false; `git status` невозможен.

**Почему это проблема:**  
Нельзя достоверно сказать, какие найденные локальные файлы реально попадут в commit: `local.properties`, logs, generated artifacts.

**Как проявляется для пользователя или системы:**  
Часть security/repository hygiene findings требует ручной проверки в настоящем git checkout.

**Ожидаемое поведение:**  
Аудит выполняется в git workspace с доступной историей/ignore state.

**Фактическое поведение:**  
Git metadata отсутствует.

**Рекомендация по исправлению:**  
Повторить `git status --ignored --short` в реальном checkout или восстановить `.git`.

**Статус:** Обнаружено, не исправлено.

### P3-5. В UI есть no-op callback в кабинете СНО

**Зона:** Android / UI / Product polish  
**Файлы:**

- `app/src/main/java/ru/yasno/app/ui/screen/sno/cabinet/SnoCabinetScreen.kt`

**Что найдено:**  
Поиск маркеров показал `AssistChip(onClick = {}, ...)` в кабинете СНО.

**Почему это проблема:**  
Элемент выглядит интерактивным, но ничего не делает.

**Как проявляется для пользователя или системы:**  
Пользователь нажимает chip и не получает результата.

**Ожидаемое поведение:**  
Если chip интерактивный - должен быть handler; если декоративный - использовать неинтерактивный компонент.

**Фактическое поведение:**  
Callback пустой.

**Рекомендация по исправлению:**  
Проверить UX intent и заменить на non-clickable label или подключить действие.

**Статус:** Обнаружено, не исправлено.

### P3-6. Release observability зависит от пустого Sentry DSN и fallback logging

**Зона:** Android / Observability  
**Файлы:**

- `app/src/main/AndroidManifest.xml`
- `app/src/main/java/ru/yasno/app/YasnoApp.kt`
- `app/src/main/java/ru/yasno/app/logging/ReleaseTree.kt`
- `app/build.gradle.kts`

**Что найдено:**  
Manifest отключает Sentry auto-init, DSN приходит через `BuildConfig.SENTRY_DSN`; если DSN пустой, release использует fallback logging. Lint также предупреждает `LogNotTimber` в `ReleaseTree.kt`.

**Почему это проблема:**  
Release crashes/errors могут не попадать в crash diagnostics, если env не настроен.

**Как проявляется для пользователя или системы:**  
Production incident сложнее расследовать.

**Ожидаемое поведение:**  
Release pipeline должен требовать Sentry DSN или осознанно отключать crash reporting с явной отметкой.

**Фактическое поведение:**  
Пустой DSN является допустимым.

**Рекомендация по исправлению:**  
Добавить release build validation для `SENTRY_DSN` или документированный no-Sentry режим.

**Статус:** Обнаружено, не исправлено.

### P3-7. Stale comments и preview placeholders остаются в main code

**Зона:** Android / Code hygiene  
**Файлы:**

- `app/src/main/java/ru/yasno/app/ui/screen/create/CreateEventScreen.kt`
- `app/src/main/java/ru/yasno/app/ui/screen/auth/RegisterScreen.kt`
- `app/src/main/java/ru/yasno/app/data/SampleData.kt`

**Что найдено:**  
В активных файлах встречаются комментарии `Image stub`, `Avatar placeholder`, а также preview/sample infrastructure.

**Почему это проблема:**  
Часть комментариев уже может быть устаревшей и мешает отличать реальные заглушки от завершенной реализации.

**Как проявляется для пользователя или системы:**  
Аудит и code review тратят время на ложные markers.

**Ожидаемое поведение:**  
Комментарии отражают фактический статус.

**Фактическое поведение:**  
Старые placeholder labels остались.

**Рекомендация по исправлению:**  
После функциональных исправлений провести cleanup комментариев/preview-only naming.

**Статус:** Обнаружено, не исправлено.

## 7. Неподключенные или фиктивные сценарии

| Сценарий | Где в UI/коде найден | Что должно работать | Что реально работает | Связанный backend | Приоритет |
|---|---|---|---|---|---|
| Фильтры и пагинация каталога мероприятий | `EventCatalogViewModel`, `YasnoApi.getEvents(@Query...)` | Backend применяет `status/category/is_online/sno_id/q/page/size` | Route читает `call.parameters`, фильтры могут игнорироваться | `GET /api/v1/events` | P0 |
| История активности пользователя/СНО/мероприятия | `Routes.userActivity/snoActivity/eventActivity`, `YasnoApi.getActivity` | Открывается activity feed для scope | Android отправляет `USER/SNO/EVENT`, backend принимает `users/sno/events` | `GET /api/v1/{scopeType}/{scopeId}/activity` | P0 |
| Создание СНО с тематикой и тегами | `CreateSnoScreen`, `CreateSnoViewModel`, `CreateSnoUseCase` | Category/tags сохраняются и используются в списке/деталях | Category/tags не попадают в request/backend DTO | `POST /api/v1/sno` | P1 |
| Рассмотрение заявок на мероприятие | Event detail registration, backend application routes | Организатор видит заявки и approve/reject | Android умеет только создать/удалить свою заявку; review endpoints не обернуты | `GET /events/{id}/applications`, `PUT /applications/{id}/status` | P1 |
| Статус регистрации на мероприятие | `EventsRepositoryImpl.registerForEvent`, UI labels | Различаются `PENDING/APPROVED/REJECTED` | После POST заявка помечается локально как registered | `ApplicationRepository.create` возвращает `PENDING` | P1 |
| Google login | `AuthRoutes.post("/google")`, Credential Manager UI flow | Google ID token проверяется, пользователь входит | Исправлено: backend проверяет token и Android отправляет ID token через Retrofit | `POST /api/v1/auth/google` | P1 |
| Password reset email delivery | `EmailServices.fromEnvironment` | Reset link отправляется пользователю безопасно | По умолчанию link логируется | password reset service/routes | P0 |
| Chat realtime indicator | `ChatRepositoryImpl.observeEvents`, `ChatViewModel.isRealtimeConnected` | UI показывает реальный transport status | При WebSocket failure polling может выглядеть как realtime | chat websocket/events polling | P2 |
| Android App Links | Manifest autoVerify + backend assetlinks | Ссылки автоматически открывают приложение | Lint error, assetlinks fingerprints пустые по умолчанию | `/.well-known/assetlinks.json` | P1 |
| Preview/sample content | `SampleData`, preview files | Только isolated preview/test fixtures | SampleData в main source set | нет | P2 |

## 8. Расхождения Android и Backend

| Сущность/API | Android ожидает | Backend реализует | Расхождение | Файлы | Приоритет |
|---|---|---|---|---|---|
| `GET /api/v1/events` | Query params через Retrofit `@Query` | Чтение через `call.parameters` | Фильтры/пагинация не совпадают | `YasnoApi.kt`, `EventRoutes.kt` | P0 |
| Activity scope | `USER`, `SNO`, `EVENT` в path | `users`, `sno`, `events` | 404 для generic activity | `Routes.kt`, `YasnoApi.kt`, `SocialRoutes.kt` | P0 |
| `CreateSnoRequest` | UI/domain имеют `category`, `tagsInput` | DTO содержит `full_name`, `description`, `university_id`, `profile_image_url` | Поля теряются | `CreateSnoUseCase.kt`, `SnoRepositoryImpl.kt`, `Dto.kt` | P1 |
| Event applications | Client считает POST успешной регистрацией | Backend создает `PENDING` application | Нет явного pending/approved UI | `EventsRepositoryImpl.kt`, `ApplicationRepository.kt` | P1 |
| Event application management | Нет Android endpoints для list/status | Backend endpoints есть | Backend-функция не выведена в UI | `YasnoApi.kt`, `EventRoutes.kt` | P1 |
| Google auth | Route allowlisted как unauthenticated; strings есть | Backend проверяет Google ID token и возвращает `AuthResponse` | Исправлено: contract активен, секреты задаются через env/local properties | `AuthRequestPolicy.kt`, `AuthRoutes.kt`, `GoogleAuthService.kt`, `LoginScreen.kt` | P1 |
| App Links | Manifest `autoVerify=true` | Assetlinks SHA пустые по умолчанию | Verification не гарантирован | `AndroidManifest.xml`, `Routing.kt`, `application.yaml` | P1 |
| Profile education fields | Domain/previews содержат faculty/specialty/year | Backend update не поддерживает эти поля | Product model шире persistence contract | `UserProfile.kt`, `YasnoApi.kt`, `Dto.kt` | P2 |
| Role vocabulary | UI/product ожидает owner/admin/participant/subscriber | Код использует LEADER/MEMBER/CHAIRMAN/DEPUTY/SECRETARY/ADMIN | Риск ошибок permission mapping | `SnoRole.kt`, `SnoRepository.kt`, docs | P2 |
| Chat read receipts | UI ожидает корректный `readByCount` | Backend считает `lastReadAt > messageCreatedAt` | Недосчет exact-read cases | `ChatRepository.kt` | P2 |

## 9. Двойные реализации и мертвый код

| Что дублируется/не используется | Файлы | Почему похоже на старую реализацию | Риск | Рекомендация |
|---|---|---|---|---|
| Skeleton architecture code | `architecture/skeleton/**` | Альтернативные API/DI/ViewModel/UI с TODO/Firebase/mock | Разработчик меняет неактивный код | Архивировать/удалить/исключить из code search |
| Sample data | `app/src/main/java/ru/yasno/app/data/SampleData.kt` | Комментарий говорит заменить после backend integration | Случайное runtime использование fake data | Перенести в preview/debug/test |
| Default repository failures | `EventsRepository.kt`, `SnoRepository.kt`, `SocialRepository.kt`, `PublicProfileRepository.kt` | Production interface методы имеют "not implemented" defaults | Runtime failure вместо compile error | Сделать методы abstract |
| Старые docs о stub/sample | `docs/UI_AUDIT_FOR_DESIGNER.md`, `ANDROID_RELEASE_AUDIT.md` | Описывают состояние до remote integration | Неверный roadmap/QA scope | Пометить historical/update |
| Log artifacts | `app/*.out.log`, `app/*.err.log` | Generated outputs лежат в source tree | Шум, возможные local leaks | Удалить после отдельного cleanup approval |
| Unused resources | `app/src/main/res/values/strings.xml` | Lint показывает десятки unused strings | Старые UI сценарии выглядят активными | Очистить или suppress с reason |
| Old Facebook auth resources | `strings.xml` | Facebook social login strings без активного flow | Может выглядеть как готовый сценарий | Не добавлять UI до отдельной реализации |

## 10. Заглушки, TODO, mock, fake, placeholder

| Маркер | Файл | Контекст | Почему проблема | Приоритет |
|---|---|---|---|---|
| stub | `app/src/main/java/ru/yasno/app/auth/StubAuthRepository.kt` | In-memory auth, `stub_token_*` | Может быть включен build config | P2 |
| not implemented / unsupported | `app/src/main/java/ru/yasno/app/domain/events/EventsRepository.kt` | Default methods возвращают `UnsupportedOperationException` | Runtime failure вместо обязательной реализации | P2 |
| not implemented / unsupported | `app/src/main/java/ru/yasno/app/domain/sno/SnoRepository.kt` | Default methods для update/cabinet/audit/member actions | Скрытые незавершенные paths | P2 |
| not implemented / unsupported | `app/src/main/java/ru/yasno/app/domain/social/SocialRepository.kt` | Default methods для reactions/comment reactions | Сценарий может компилироваться и падать | P2 |
| not implemented | `app/src/main/java/ru/yasno/app/domain/profile/PublicProfileRepository.kt` | `searchUsers` default failure | Search users зависит от override | P2 |
| sample / placeholder | `app/src/main/java/ru/yasno/app/data/SampleData.kt` | "UI placeholder data..." | Main source set содержит fake data | P2 |
| placeholder | `app/src/main/java/ru/yasno/app/ui/screen/auth/RegisterScreen.kt` | Avatar placeholder | Не обязательно дефект, но marker незавершенного UX | P3 |
| stub | `app/src/main/java/ru/yasno/app/ui/screen/create/CreateEventScreen.kt` | Комментарий `Image stub` | Комментарий может быть устаревшим | P3 |
| TODO | `architecture/skeleton/feature/sno/viewmodel/SnoManagementViewModel.kt` | `observePendingRequests` TODO | Неактивный skeleton, но шумит в аудите | P3 |
| hardcoded secret | `backend/src/main/resources/application.yaml` | `yasno_secret`, dev JWT secret | Опасно при неправильном deployment | P0 |
| temporary | `local.properties`, `docs/SERVER_CONNECTIVITY_HISTORY.md` | trycloudflare quick tunnel | Невоспроизводимый API host | P1 |
| fallback | `app/src/main/java/ru/yasno/app/auth/EncryptedTokenStorage.kt` | Plain SharedPreferences fallback | Security downgrade | P1 |
| fallback | `app/src/main/java/ru/yasno/app/data/local/DatabasePassphraseProvider.kt` | Plain DB passphrase prefs fallback | Security downgrade | P1 |

## 11. Проблемы безопасности

- P0: JWT secret имеет известные fallback values в `application.yaml`, Gradle run config и Docker compose.
- P0: DB password defaults `yasno_secret` в backend configs/compose.
- P0: Password reset links/tokens логируются через `LoggingEmailService`; request URI logging может раскрывать token в query.
- P1: Release/staging могут быть подписаны debug key при отсутствии release keystore.
- P1: Upload route пишет файл до size validation и не проверяет dimensions для WEBP/GIF.
- P1: CORS разрешает `allowCredentials=true` и `http` scheme для configured hosts.
- P1: Android token storage и SQLCipher passphrase fallback сохраняют secrets в plain SharedPreferences.
- P1: `local.properties` текущего workspace указывает на transient public tunnel.
- P2: Debug network security глобально разрешает cleartext и user CAs.
- P2: Debug OkHttp logging на `BODY` без redaction может раскрывать Authorization/payload.
- P2: Stub auth остается selectable через build config.
- P1/P2: App Links fingerprints пустые по умолчанию; deep link trust не гарантирован.

## 12. Проблемы сборки, окружения и CI/CD

Запущенные команды:

| Команда | Результат | Комментарий |
|---|---|---|
| `.\gradlew.bat :app:testDebugUnitTest --continue` | PASS | Android unit tests прошли |
| `.\gradlew.bat :app:assembleDebug` | PASS | Debug APK собирается; было предупреждение про release keystore/debug signing fallback |
| `.\gradlew.bat :app:lintDebug --continue` | FAIL | 46 errors, 163 warnings |
| `cd backend; .\gradlew.bat test --continue` | PASS | Backend tests прошли локально |
| `docker compose -f backend/docker-compose.yml config` | PASS | Config валиден, но раскрывает default secrets |
| `docker compose -f backend/docker-compose.server.yml config` | FAIL | Ожидаемо требует env, например `POSTGRES_PASSWORD is missing a value` |
| `adb devices` | FAIL | `adb` не найден; connected Android tests не запускались |
| `git status --short` | FAIL | Workspace без `.git`; нельзя проверить tracked/untracked |

Ключевые build/CI проблемы:

- `lintDebug` сейчас красный и должен блокировать PR/release.
- CI не запускает backend Gradle tests/build.
- Connected tests локально не проверены из-за отсутствия `adb`.
- Release signing имеет fallback на debug signing.
- Docker server compose корректно требует env, но dev/public compose имеют небезопасные defaults.
- Production-like VPS имеет только `1GB` RAM, `30GB` storage и `1 vCPU`; Gradle/Docker build, тяжелые backup/compress jobs, массовые миграции и неограниченные списки/uploads нельзя выполнять без отдельного ресурсного плана.

## 13. Несоответствия документации и кода

| Документация заявляет | В коде фактически | Файлы/разделы | Риск | Рекомендация |
|---|---|---|---|---|
| События/СНО работают на SampleData/stub | Основные repositories уже remote/cache, SampleData preview-only | `docs/UI_AUDIT_FOR_DESIGNER.md`, `SampleData.kt` | QA считает backend не подключенным | Пометить документ historical |
| SNO subscriptions local-only | Backend и Android имеют subscription endpoints/repositories | `docs/product/BUSINESS_RULES.md`, `SnoRoutes.kt`, `SnoRepositoryImpl.kt` | Неверные product decisions | Обновить business rules |
| Chat MVP не имеет unread/realtime/moderation | Код содержит unread count/read state/events/moderation reports | `docs/product/ROADMAP.md`, `ChatRoutes.kt`, `ChatRepository.kt` | Старый roadmap | Разделить done/not done |
| Profile education fields not fake-saved | Частично верно: update не поддерживает faculty/specialty/year; domain/previews шире | `docs/product/API_CONTRACTS.md`, `YasnoApi.kt`, `Dto.kt` | Неясный product contract | Зафиксировать read-only или добавить persistence |
| Hardcoded JWT secret проблема | Все еще актуально через defaults | `backend/API.md`, `security/SECURITY_SWEEP.md`, `JwtConfig.kt` | Может казаться уже решенным | Оставить как open security finding |
| Refresh token/access token старые риски | Текущий `Security.kt` уже различает token type | `CODE_REVIEW.md`, `Security.kt` | Документ может указывать на исправленное | Обновить/закрыть старые пункты |
| Docs говорят о плановых avatar/upload ограничениях | Upload уже есть, но имеет другие security gaps | `docs/product/DECISIONS_CHANGELOG.md`, `UploadRoutes.kt` | Исправляются не те проблемы | Актуализировать upload docs |
| Architecture docs описывают skeleton/target layers | Активный проект проще: root Android module + separate backend | `architecture/**`, `settings.gradle.kts`, `backend/settings.gradle.kts` | Новые разработчики путают active/skeleton | Добавить current architecture index |

## 14. Рекомендуемый порядок исправления

1. Разблокировать P0 security: убрать production-capable default JWT/DB secrets, запретить logging password reset tokens, маскировать sensitive query params.
2. Разблокировать Android quality gate: исправить 46 lint errors, особенно `MissingPermission`, `NewApi`, App Links.
3. Исправить P0 API mismatches: query params для `/events` и activity scope contract.
4. Синхронизировать event application flow: pending/approved/rejected, organizer review UI/API, counters/capacity semantics.
5. Синхронизировать Create SNO contract: либо убрать category/tags из UI, либо добавить backend persistence.
6. Зафиксировать lightweight deployment как обязательный режим для слабого VPS: prebuilt image, `--no-build` на сервере, memory limits, bounded jobs, контроль диска и логов.
7. Усилить release/CI: fail-fast release signing, backend test/build jobs, Docker server config check.
8. Закрыть high security debt: upload limits, CORS scheme policy, encrypted storage fallback policy, debug logging/network restrictions.
9. Убрать compile-time/runtime ambiguity: stub auth, default `UnsupportedOperationException` repository methods, SampleData main source.
10. Обновить документацию после фактических исправлений, разделив historical notes и current state.
11. Провести hygiene cleanup: unused resources, log artifacts, stale comments, skeleton archival.

Связанные группы:

- P0-1 и P1-12 связаны через App Links lint/assetlinks.
- P1-4 зависит от event application backend routes и Android domain model.
- P1-3 зависит от backend DTO/schema/mappers и Android create SNO UI.
- P0-4, P0-5, P1-8, P1-9, P2-5, P2-6 образуют общий security hardening block.
- P2-1, P2-2, P2-3, P2-4 связаны с удалением fake/legacy paths.

## 15. Итоговый чек-лист

- [ ] Исправить `lintDebug` errors: permissions, NewApi/desugaring, App Links.
- [ ] Синхронизировать `/api/v1/events` query params между Android и backend.
- [ ] Синхронизировать activity scope contract (`USER/SNO/EVENT` vs `users/sno/events`).
- [ ] Убрать production-capable default JWT/DB secrets.
- [ ] Запретить логирование password reset links/tokens.
- [ ] Исправить release/staging signing fail-fast.
- [ ] Добавить backend tests/build в CI.
- [ ] Подключить или убрать category/tags при создании СНО.
- [ ] Реализовать Android-сценарий рассмотрения заявок на мероприятия.
- [ ] Разделить pending/approved/rejected registration state в UI.
- [ ] Убрать/реализовать Google auth ghost endpoint.
- [x] Ввести безопасные versioned backend migrations.
- [ ] Усилить upload validation и streaming limits.
- [ ] Запретить plain SharedPreferences fallback для secrets в release.
- [ ] Ограничить CORS HTTP scheme только dev hosts.
- [ ] Ограничить debug network security и redaction HTTP logs.
- [ ] Исключить stub auth из release/staging.
- [ ] Убрать default `UnsupportedOperationException` из production repository contracts.
- [ ] Перенести `SampleData` из main source set.
- [ ] Архивировать или удалить `architecture/skeleton`.
- [ ] Исправить chat read receipt count.
- [ ] Разделить WebSocket/polling connection state в chat UI.
- [ ] Убрать destructive Room migration fallback из обычного debug path.
- [ ] Актуализировать документацию current-state vs historical.
- [ ] Удалить generated log artifacts после проверки tracked state.
- [ ] Очистить unused resources или добавить осознанные suppressions.
- [ ] Повторить connected Android tests на машине с `adb`/эмулятором.
- [ ] Для VPS с `1GB` RAM / `30GB` storage / `1 vCPU` оставить только prebuilt-image deploy и запретить server-side Gradle/Docker build.
- [ ] Добавить эксплуатационный контроль слабого VPS: memory/disk/log usage, backup size, bounded pagination/uploads, план swap/upgrade перед production-нагрузкой.

## 16. VPS deployment findings 2026-04-30

### P0/P1. VPS имеет критически малый ресурсный профиль

**Зона:** VPS / Docker / Backend deployment  
**Факты:** серверный тариф фактически слабый: `1GB` ОЗУ, `30GB` внутренней памяти и `1` виртуальное CPU-ядро. На ОС это наблюдается как около `890MiB` доступной RAM без swap; после старта `postgres`, `api` и `nginx` остается небольшой запас памяти. Предыдущий deploy завис на серверной сборке backend.  
**Почему это важно:** это не просто неудобство деплоя, а постоянное эксплуатационное ограничение. На таком VPS нельзя безопасно выполнять Gradle build, Docker image build, тяжелые schema/data migrations, массовое сжатие backup/upload-файлов, параллельные maintenance jobs, неограниченные выборки, большие uploads или verbose logging без риска OOM, CPU starvation, заполнения диска и кратких/длинных простоев.  
**Решение:** deploy переведен на lightweight prebuilt-image flow: backend собирается локально, передается как `api-image.tar`, на VPS выполняется только `docker load` и `docker compose up --no-build`. `docker-compose.server.yml` дополнительно ограничивает память контейнеров: PostgreSQL `192m`, API `384m`, Nginx `64m`; API получает ограниченный JVM heap через `JAVA_TOOL_OPTIONS`.  
**Оставшиеся требования:** сборки и тяжелые проверки должны оставаться вне VPS; backups/logs/uploads нужно контролировать по размеру; list endpoints должны иметь bounded pagination; upload processing должен быть ограничен по размеру и памяти; перед production-нагрузкой нужен swap/upgrade или перенос на более сильный сервер.  
**Статус:** Deployment flow исправлен, но ресурсное ограничение VPS остается открытым production-риск-фактором.

### P0. HTTPS для ЯСНО API заблокирован занятым портом `443`

**Зона:** VPS / Nginx / TLS  
**Факты:** public `443/tcp` занят существующим `amnezia-xray`. По принятому решению этот сервис и порт `443` не трогаются.  
**Решение:** ближайший восстановительный контур поднят через Nginx на public `80/tcp`; TLS вынесен в отдельный этап.  
**Риск:** Android production/staging нельзя переводить на plain HTTP. Для production нужен HTTPS через Cloudflare proxy/tunnel, перенос `443` в окно обслуживания или другой TLS-маршрут. Debug временно указывает на `http://31.207.45.134/`, а staging/release принудительно возвращаются к `https://api.yasno.ru/`.  
**Статус:** Блокер открыт.

### P0. Backend и PostgreSQL не должны быть открыты наружу

**Зона:** Docker / Security  
**Факты:** после деплоя `8080` и `5432` закрыты снаружи, Nginx публикует только `80`. `docker compose ps` показывает `api` как `8080/tcp` internal и `postgres` как `5432/tcp` internal.  
**Решение:** server compose не публикует host ports для API и PostgreSQL.  
**Статус:** Исправлено и проверено.

### P1. Backend использует Flyway, но production baseline еще не выполнен

**Зона:** Backend / PostgreSQL / Migrations  
**Факты:** runtime schema sync удален из backend-кода, текущая схема зафиксирована в Flyway `V1__current_schema.sql`, а Docker init SQL больше не монтируется.  
**Риск:** существующая non-empty БД на VPS должна получить `flyway_schema_history` только после backup/schema review; без этого первый deploy новой версии остановится на Flyway validation.  
**Решение:** выполнить lightweight rollout: backup, проверка схемы, одноразовый `DATABASE_BASELINE_ON_MIGRATE=true`, успешный старт API, затем вернуть флаг в `false`.  
**Статус:** Код исправлен; production baseline/deploy остается эксплуатационным шагом.

### P1. Uploads и БД восстановлены, но metadata/files требуют сверки

**Зона:** Uploads / PostgreSQL / API contract  
**Факты:** volume `yasno_server_uploads` содержит файлы `/uploads/images/...`, статическая отдача через Nginx работает. При этом `uploaded_images` содержит `0` строк.  
**Риск:** часть файлов может быть legacy uploads без metadata; будущая логика дедупликации/валидации может их не видеть.  
**Решение:** провести отдельную сверку ссылок из `users`, `posts`, `events`, `snos` с фактическими файлами в volume.  
**Статус:** Открыто.

### P1. Nginx отдает краткие `502` во время restart API

**Зона:** Nginx / Runtime stability  
**Факты:** во время `docker compose restart api` health через Nginx кратковременно возвращает `502`, после healthcheck API восстанавливается.  
**Риск:** пользователи могут увидеть краткую ошибку при ручном restart без rolling strategy.  
**Решение:** для текущего слабого VPS это допустимый простой; zero-downtime deploy нужно проектировать отдельно.  
**Статус:** Открыто как эксплуатационный риск.
