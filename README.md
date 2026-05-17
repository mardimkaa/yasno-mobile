# ЯСНО — мобильная платформа студенческих научных обществ

Android-приложение и Ktor-бэкенд для работы с СНО, мероприятиями, заявками и пользовательским профилем.

## Current Architecture

Текущий runtime подтвержден кодом в [`settings.gradle.kts`](D:/StudioProjects/SSS-main-V2/settings.gradle.kts), [`app/build.gradle.kts`](D:/StudioProjects/SSS-main-V2/app/build.gradle.kts), [`app/src/main/java`](D:/StudioProjects/SSS-main-V2/app/src/main/java), [`backend/API.md`](D:/StudioProjects/SSS-main-V2/backend/API.md) и [`backend/src/main/kotlin/ru/yasno/api`](D:/StudioProjects/SSS-main-V2/backend/src/main/kotlin/ru/yasno/api).

- Android runtime: backend-first single-module приложение `:app`
- Package-level architecture внутри `:app`: `domain/*`, `data/*`, `ui/*`, `core/*`
- Presentation: Compose screens + ViewModel; для критичных сценариев используется схема `ViewModel -> UseCase -> Repository interface`
- DI: Hilt
- Network: Retrofit + OkHttp + Moshi
- Local storage: Room + SQLCipher, EncryptedSharedPreferences, SharedPreferences
- Settings/onboarding: `SettingsRepository`, используется в runtime из [`app/src/main/java`](D:/StudioProjects/SSS-main-V2/app/src/main/java)
- Backend: Ktor, Exposed ORM, PostgreSQL, JWT
- Firebase: не используется в runtime; сохранен только legacy migration tooling в [`migration`](D:/StudioProjects/SSS-main-V2/migration)

## Target Architecture / Reference

Целевая модульная архитектура находится в [`architecture/skeleton`](D:/StudioProjects/SSS-main-V2/architecture/skeleton). Это reference-структура, а не активный runtime-код.

- `architecture/skeleton` не подключен к текущей Gradle-сборке
- target-схема нужна как ориентир для будущего перехода к feature/core modularization
- target-документация не должна использоваться как источник истины для текущего поведения приложения без сверки с runtime-кодом

## Стек

| Слой | Технологии |
|------|-----------|
| Android runtime | Kotlin, Jetpack Compose, Hilt, Room + SQLCipher, Coroutines/Flow |
| Backend | Kotlin, Ktor, Exposed ORM, PostgreSQL, JWT |
| CI/CD | GitHub Actions, Fastlane, Google Play |
| Безопасность | EncryptedSharedPreferences, Network Security Config, Certificate Pinning, R8/ProGuard |

## Структура репозитория

```text
SSS/
├── app/                        # Android-приложение, единственный активный Gradle-модуль
├── architecture/
│   ├── ARCHITECTURE.md         # Current-state + target/reference архитектурная документация
│   └── skeleton/               # Target/reference модульная структура, не active runtime
├── backend/                    # Ktor REST API + PostgreSQL
│   ├── docker-compose.yml      # PostgreSQL + API в контейнерах
│   └── src/                    # Kotlin-серверный код
├── ci/                         # Конфигурация CI/CD и гайды
├── data_model/                 # DDL, ERD, JSON-схемы, PII-матрица
├── fastlane/                   # Автоматизация сборки и деплоя
├── migration/                  # Legacy migration tooling: Firestore → PostgreSQL
├── security/                   # Отчет по безопасности
├── .github/workflows/          # GitHub Actions workflows
└── gradle/libs.versions.toml   # Каталог версий зависимостей
```

## Источники истины для current-state

- Gradle module graph и build configuration:
  - [`settings.gradle.kts`](D:/StudioProjects/SSS-main-V2/settings.gradle.kts)
  - [`app/build.gradle.kts`](D:/StudioProjects/SSS-main-V2/app/build.gradle.kts)
- Android runtime implementation:
  - [`app/src/main/java`](D:/StudioProjects/SSS-main-V2/app/src/main/java)
- Backend contract и runtime API:
  - [`backend/API.md`](D:/StudioProjects/SSS-main-V2/backend/API.md)
  - [`backend/src/main/kotlin/ru/yasno/api`](D:/StudioProjects/SSS-main-V2/backend/src/main/kotlin/ru/yasno/api)

## Быстрый старт

### Требования

| Инструмент | Версия |
|-----------|--------|
| JDK | 17+ |
| Android SDK | API 35 |
| Gradle | 8.7+ через wrapper |
| Docker + Compose | для backend |

### Android-приложение

```bash
# 1. Клонировать и настроить
git clone <repo-url> && cd SSS
cp local.properties.example local.properties
# Указать sdk.dir в local.properties

# 2. Собрать
./gradlew :app:assembleDebug

# 3. Тесты
./gradlew testDebugUnitTest

# 4. Статический анализ
./gradlew ktlintCheck detekt
```

### Backend

```bash
cd backend

# 1. Запустить PostgreSQL + API через Docker
docker compose up -d

# 2. Или запустить только PostgreSQL и API локально
docker compose up -d postgres
./gradlew run

# API доступен на http://localhost:8080
# Health check: GET http://localhost:8080/health
```

### Android debug подключение к backend

`YASNO_API_BASE_URL` задаётся в `local.properties` и используется как debug override для `BuildConfig.API_BASE_URL`. Если значение локальное (`http://10.*`, `127.*`, `172.16-31.*`, `192.168.*`), staging/release остаются на `https://api.yasno.ru/`.

`GOOGLE_WEB_CLIENT_ID` также задаётся в `local.properties`. Если значение пустое, Google login button скрыта; реальные OAuth client IDs не коммитятся.

| Сценарий | Значение |
|----------|----------|
| Эмулятор Android | `http://10.0.2.2:8080/` |
| USB + `adb reverse tcp:8080 tcp:8080` | `http://127.0.0.1:8080/` |
| Физическое устройство в текущей Wi‑Fi/LAN сети | `http://192.168.0.236:8081/` |

Для LAN-сценария backend должен отвечать локально на `http://localhost:8080/health`, а с телефона в той же сети должен открываться `http://192.168.0.236:8081/health`. Cleartext HTTP для LAN разрешён только в debug `network_security_config`; staging/release остаются на HTTPS/public host.

Переменные окружения для backend:

| Переменная | По умолчанию | Описание |
|-----------|-------------|----------|
| `DATABASE_URL` | `jdbc:postgresql://localhost:5432/yasno` | JDBC URL |
| `DATABASE_USER` | `yasno` | Пользователь БД |
| `DATABASE_PASSWORD` | — | Пароль БД, обязателен в production |
| `JWT_SECRET` | — | Секрет подписи JWT, обязателен в production |
| `PORT` | `8080` | Порт сервера |

## Документация

| Документ | Назначение |
|----------|------------|
| [Архитектура](D:/StudioProjects/SSS-main-V2/architecture/ARCHITECTURE.md) | Current runtime architecture и target/reference architecture |
| [Product Docs](D:/StudioProjects/SSS-main-V2/docs/product/README.md) | Живая продуктовая логика: сущности, роли, state machine, процессы и roadmap |
| [Backend API](D:/StudioProjects/SSS-main-V2/backend/API.md) | Эндпоинты, DTO, аутентификация |
| [Сборка](D:/StudioProjects/SSS-main-V2/ci/BUILD_GUIDE.md) | Команды сборки, подпись, troubleshooting |
| [CI/CD и секреты](D:/StudioProjects/SSS-main-V2/ci/GITHUB_SECRETS.md) | Настройка GitHub Secrets и workflows |
| [Smoke-тесты](D:/StudioProjects/SSS-main-V2/ci/SMOKE_TEST_CHECKLIST.md) | Автоматические и ручные чеклисты |
| [Data Model](D:/StudioProjects/SSS-main-V2/data_model/DATA_MODEL.md) | ERD, таблицы, PII-матрица |
| [Миграция](D:/StudioProjects/SSS-main-V2/migration/RUNBOOK.md) | Legacy migration runbook |
| [Безопасность](D:/StudioProjects/SSS-main-V2/security/SECURITY_SWEEP.md) | STRIDE, рекомендации, аудит |
| [Code Review](D:/StudioProjects/SSS-main-V2/CODE_REVIEW.md) | Найденные проблемы и исправления |
| [Release Audit](D:/StudioProjects/SSS-main-V2/ANDROID_RELEASE_AUDIT.md) | Аудит Android-релиза |

## Текущее состояние

- Android runtime использует собственный backend API для auth, profile, events, SNO, notifications и text-only SNO chat MVP.
- `architecture/skeleton` и его Clean Architecture артефакты остаются target/reference-only.
- Legacy Firestore/Firebase migration scripts сохранены только в `migration/` и не участвуют в runtime.

## Лицензия

Проект разработан в рамках дипломной работы. Условия использования требуют уточнения.
