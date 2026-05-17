# ЯСНО — Build Guide

## Prerequisites

| Tool | Version | Check |
|------|---------|-------|
| JDK | 17+ | `java -version` |
| Android SDK | API 35 | `sdkmanager --list` |
| Gradle | 8.7+ (wrapper) | `./gradlew --version` |

## First-Time Setup

```bash
# 1. Clone & enter project
git clone <repo-url> && cd SSS

# 2. Copy local.properties template
cp local.properties.example local.properties
# Edit local.properties: set sdk.dir to your Android SDK path

# 3. Verify Gradle resolves all dependencies
./gradlew --no-daemon dependencies
```

## Build Commands

```bash
# Debug APK (no signing required)
./gradlew :app:assembleDebug

# Staging APK (R8 minified, release-signed)
./gradlew :app:assembleStagingRelease

# Release AAB (for Play Store)
./gradlew :app:bundleRelease

# Release APK (for internal QA / manual install)
./gradlew :app:assembleRelease
```

## Quality Checks

```bash
# Static analysis (same as CI)
./gradlew ktlintCheck detekt

# Unit tests
./gradlew testDebugUnitTest

# Instrumented tests (requires emulator/device)
./gradlew connectedDebugAndroidTest

# All checks (mirrors PR pipeline)
./gradlew ktlintCheck detekt testDebugUnitTest assembleDebug
```

## Signing for Release

### Local Development

Edit `local.properties`:
```properties
KEYSTORE_PATH=path/to/release.jks
KEYSTORE_PASSWORD=your-store-password
KEY_ALIAS=yasno-release
KEY_PASSWORD=your-key-password
```

### CI/CD (GitHub Actions)

Secrets are loaded from environment variables. See `ci/GITHUB_SECRETS.md` for setup.

## Backend (Ktor)

```bash
cd backend

# Запуск PostgreSQL + API в Docker
docker compose up -d

# Только PostgreSQL в Docker, API локально
docker compose up -d postgres
export DATABASE_URL=jdbc:postgresql://localhost:5432/yasno
export DATABASE_USER=yasno
export DATABASE_PASSWORD=change-me
export JWT_SECRET=your-secret-at-least-32-characters-long!!
./gradlew run
# API на http://localhost:8080, health check: GET /health

# Пересборка Docker-образа
docker compose build api
docker compose up -d

# Остановка
docker compose down        # контейнеры
docker compose down -v     # контейнеры + данные PostgreSQL
```

Подробнее об эндпоинтах: [`backend/API.md`](../backend/API.md).

## Build Variants

| Вариант | Команда | R8 | Подпись | Суффикс пакета |
|---------|---------|-----|---------|---------------|
| debug | `assembleDebug` | Нет | debug keystore | `.debug` |
| staging | `assembleStagingRelease` | Да | release keystore | `.staging` |
| release | `assembleRelease` / `bundleRelease` | Да | release keystore | — |

## Troubleshooting

| Issue | Fix |
|-------|-----|
| `SDK location not found` | Set `sdk.dir` in `local.properties` |
| `Could not resolve dependency` | Run `./gradlew --refresh-dependencies` |
| Signing fails on CI | Check env vars: `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` |
| R8 crash | Check `app/proguard-rules.pro` for missing `-keep` rules |
| Backend: `Connection refused` | Убедитесь, что PostgreSQL запущен: `docker compose up -d postgres` |
| Backend: `JWT_SECRET must be set` | Установите переменную: `export JWT_SECRET=...` (>= 32 символа) |
| Docker: port 5432 in use | Остановите локальный PostgreSQL: `brew services stop postgresql` / `sudo systemctl stop postgresql` |
