# ЯСНО — Current Runtime and Target Architecture

## Статус документа

Этот документ разделяет:

- **Current runtime architecture** — то, что подтверждено активным кодом и сборкой
- **Target modular architecture** — целевая reference-схема из [`architecture/skeleton`](D:/StudioProjects/SSS-main-V2/architecture/skeleton)
- **Legacy migration context** — исторические и миграционные артефакты, которые не являются текущим runtime

### Источники истины для current-state

- [`settings.gradle.kts`](D:/StudioProjects/SSS-main-V2/settings.gradle.kts)
- [`app/build.gradle.kts`](D:/StudioProjects/SSS-main-V2/app/build.gradle.kts)
- [`app/src/main/java`](D:/StudioProjects/SSS-main-V2/app/src/main/java)
- [`backend/API.md`](D:/StudioProjects/SSS-main-V2/backend/API.md)
- [`backend/src/main/kotlin/ru/yasno/api`](D:/StudioProjects/SSS-main-V2/backend/src/main/kotlin/ru/yasno/api)

Если информация не подтверждается этими файлами, она считается target-only, legacy, либо помечается как:

- `Не найдено в проекте`
- `Требует уточнения`
- `Предположение, требует проверки`

## 1. Current Runtime Architecture

### 1.1 Module graph

Фактически активен один Android Gradle-модуль:

- `:app` в [`settings.gradle.kts`](D:/StudioProjects/SSS-main-V2/settings.gradle.kts)

Вывод:

- текущий Android runtime является **single-module** приложением
- `architecture/skeleton` не подключен к активной сборке

### 1.2 Runtime stack

Текущий Android runtime стек подтвержден [`app/build.gradle.kts`](D:/StudioProjects/SSS-main-V2/app/build.gradle.kts) и [`gradle/libs.versions.toml`](D:/StudioProjects/SSS-main-V2/gradle/libs.versions.toml):

- Kotlin
- Jetpack Compose
- Hilt
- Retrofit + OkHttp + Moshi
- Room + SQLCipher
- Coroutines / Flow
- EncryptedSharedPreferences
- SharedPreferences

### 1.3 Android runtime structure

Ключевые runtime-пакеты находятся в [`app/src/main/java/ru/yasno/app`](D:/StudioProjects/SSS-main-V2/app/src/main/java/ru/yasno/app):

- `auth` — auth contracts и реализации, включая [`RemoteAuthRepository.kt`](D:/StudioProjects/SSS-main-V2/app/src/main/java/ru/yasno/app/auth/RemoteAuthRepository.kt)
- `data` — repository, модели, remote/local integration
- `data/local` — Room entities, DAOs, preferences
- `data/remote` — Retrofit API и mappers
- `ui/navigation` — routes и `NavHost`
- `ui/screen/*` — Compose screens и ViewModel по feature-областям

### 1.4 DI and runtime entry points

Текущие Hilt entry points и modules:

- [`YasnoApp.kt`](D:/StudioProjects/SSS-main-V2/app/src/main/java/ru/yasno/app/YasnoApp.kt)
- [`AuthModule.kt`](D:/StudioProjects/SSS-main-V2/app/src/main/java/ru/yasno/app/auth/AuthModule.kt)
- [`NetworkModule.kt`](D:/StudioProjects/SSS-main-V2/app/src/main/java/ru/yasno/app/data/remote/NetworkModule.kt)
- [`DatabaseModule.kt`](D:/StudioProjects/SSS-main-V2/app/src/main/java/ru/yasno/app/data/local/DatabaseModule.kt)

Фактические свойства current runtime:

- auth implementation выбирается через `BuildConfig.AUTH_REPOSITORY_MODE`
- remote auth implementation по умолчанию — [`RemoteAuthRepository.kt`](D:/StudioProjects/SSS-main-V2/app/src/main/java/ru/yasno/app/auth/RemoteAuthRepository.kt)
- Retrofit клиент получает base URL из `BuildConfig.API_BASE_URL`

### 1.5 Runtime navigation

Навигация реализована через:

- [`Routes.kt`](D:/StudioProjects/SSS-main-V2/app/src/main/java/ru/yasno/app/ui/navigation/Routes.kt)
- [`YasnoNavHost.kt`](D:/StudioProjects/SSS-main-V2/app/src/main/java/ru/yasno/app/ui/navigation/YasnoNavHost.kt)
- [`LaunchViewModel.kt`](D:/StudioProjects/SSS-main-V2/app/src/main/java/ru/yasno/app/ui/navigation/LaunchViewModel.kt)

Подтверждено в current runtime:

- onboarding / login / home launch matrix
- deep links для `event`, `sno`, `profile`
- auth gating для protected navigation paths

### 1.6 Network and backend integration

Текущий runtime использует собственный backend API:

- Retrofit contract: [`YasnoApi.kt`](D:/StudioProjects/SSS-main-V2/app/src/main/java/ru/yasno/app/data/remote/YasnoApi.kt)
- auth integration: [`RemoteAuthRepository.kt`](D:/StudioProjects/SSS-main-V2/app/src/main/java/ru/yasno/app/auth/RemoteAuthRepository.kt)
- feature data access: [`DataRepository.kt`](D:/StudioProjects/SSS-main-V2/app/src/main/java/ru/yasno/app/data/DataRepository.kt)

Current runtime использует backend для:

- login / register / refresh / logout
- profile load / update
- events list / detail / register / unregister / create
- sno list / detail / join / leave / create / duplicate check
- notifications list / read / delete

### 1.7 Local storage and cache

Текущий runtime local layer:

- Room DB: [`YasnoDatabase.kt`](D:/StudioProjects/SSS-main-V2/app/src/main/java/ru/yasno/app/data/local/YasnoDatabase.kt)
- SQLCipher setup: [`DatabaseModule.kt`](D:/StudioProjects/SSS-main-V2/app/src/main/java/ru/yasno/app/data/local/DatabaseModule.kt)
- preferences: [`PreferencesManager.kt`](D:/StudioProjects/SSS-main-V2/app/src/main/java/ru/yasno/app/data/local/PreferencesManager.kt)
- token storage: [`EncryptedTokenStorage.kt`](D:/StudioProjects/SSS-main-V2/app/src/main/java/ru/yasno/app/auth/EncryptedTokenStorage.kt)

Фактически кэшируются и сохраняются:

- события
- СНО
- registrations на события
- memberships в СНО
- reminders
- notifications
- onboarding flag и UI settings

### 1.8 Current architectural shape

Текущий runtime архитектурно ближе всего к:

- MVVM
- repository-centric single-module app

При этом в current runtime:

- **не найден отдельный active domain/use-case слой**
- ViewModel работают напрямую с repository и preferences
- часть business orchestration сосредоточена в [`DataRepository.kt`](D:/StudioProjects/SSS-main-V2/app/src/main/java/ru/yasno/app/data/DataRepository.kt)

Это означает:

- current runtime не является полной реализацией target Clean Architecture
- `architecture/skeleton` остается reference-ориентиром, а не описанием текущей структуры

### 1.9 Current runtime components that are not active

Не найдено в проекте как активный runtime-компонент:

- Firebase Auth
- Firestore runtime access
- FCM runtime service в active app module
- Firebase App Check
- WorkManager-based offline queue orchestration
- TokenRefreshInterceptor в текущем `OkHttpClient`
- активная многомодульная feature/core Gradle-структура

Требует уточнения:

- production release observability beyond debug Timber logging
- полноценный release crash reporting pipeline

Предположение, требует проверки:

- часть security/hardening рекомендаций может быть задокументирована, но не полностью замкнута operationally в production окружении

## 2. Target Modular Architecture (Reference Only)

### 2.1 Назначение target-схемы

[`architecture/skeleton`](D:/StudioProjects/SSS-main-V2/architecture/skeleton) содержит reference-структуру для будущего перехода к modular MVVM / Clean Architecture.

Это **не active runtime**.

### 2.2 Что находится в skeleton

Подтвержденные reference-директории:

- `feature/*`
- `core/common`
- `core/data`
- `core/database`
- `core/domain`
- `core/network`

Основание: [`architecture/skeleton`](D:/StudioProjects/SSS-main-V2/architecture/skeleton)

### 2.3 Что означает target-only

К target-only относятся:

- feature/core modular structure
- repository interfaces в `core/domain`
- use cases в `core/domain/usecase`
- data/network/database separation как отдельные physical modules
- dependency rules вида `feature -> core:domain`

Эти правила нельзя считать действующим описанием runtime, пока они не отражены в активной Gradle-сборке и runtime-коде.

### 2.4 Что в target-схеме не следует читать как current-state

Нельзя считать current runtime следующими утверждениями:

- Firebase как primary backend
- Firestore bridge как основной путь выполнения
- `StubAuthRepository` и `SampleData` как current default architecture
- FCM/service как активная runtime-подсистема
- WorkManager queue как уже внедренный runtime-механизм
- acceptance checklists, описывающие будущую целевую зрелость приложения

## 3. Legacy Migration Context

### 3.1 Migration tooling

Папка [`migration`](D:/StudioProjects/SSS-main-V2/migration) сохраняется как legacy migration tooling.

Она относится к:

- Firestore → PostgreSQL migration scripts
- migration runbooks
- одноразовым или служебным операциям переноса данных

### 3.2 Что legacy не означает

Наличие migration tooling не означает, что:

- Firebase участвует в текущем runtime
- Android клиент зависит от Firebase SDK для production flows
- Firestore является источником истины для текущего приложения

## 4. Current vs Target Summary

| Область | Current runtime | Target / reference |
|--------|------------------|--------------------|
| Module graph | один модуль `:app` | feature/core multimodule |
| Data access | repository-centric runtime in `app` | repository interfaces + use cases + split data modules |
| Backend | собственный Ktor API | тот же backend, но через более чистые boundaries |
| Firebase | не используется в runtime | legacy context only |
| Navigation | active Compose NavHost in `app` | future modular navigation split |
| Tests | contract tests + smoke test | более широкий unit/UI/integration coverage |

## 5. Документы и файлы, которые следует использовать как current-state reference

- [`README.md`](D:/StudioProjects/SSS-main-V2/README.md)
- [`settings.gradle.kts`](D:/StudioProjects/SSS-main-V2/settings.gradle.kts)
- [`app/build.gradle.kts`](D:/StudioProjects/SSS-main-V2/app/build.gradle.kts)
- [`app/src/main/java`](D:/StudioProjects/SSS-main-V2/app/src/main/java)
- [`backend/API.md`](D:/StudioProjects/SSS-main-V2/backend/API.md)
- [`backend/src/main/kotlin/ru/yasno/api`](D:/StudioProjects/SSS-main-V2/backend/src/main/kotlin/ru/yasno/api)

## 6. Документы и файлы, которые следует использовать только как target/reference

- [`architecture/skeleton`](D:/StudioProjects/SSS-main-V2/architecture/skeleton)
- исторические части дипломной документации
- legacy migration материалы, если задача не связана с переносом данных

## 7. Ограничения документа

- Этот документ не меняет target-архитектуру и не отменяет ее.
- Этот документ не фиксирует новый runtime design; он только отделяет текущую архитектуру от reference-материалов.
- Если текущий runtime изменится, source of truth остается за активным кодом и сборкой, а не за target-only артефактами.
