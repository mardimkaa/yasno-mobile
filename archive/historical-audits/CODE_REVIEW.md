# Code Review Report — ЯСНО (SSS) Project

> **Date**: 2026-03-19
> **Scope**: Full codebase — Android skeleton, Ktor backend, migration scripts
> **Focus**: Security, Architecture, Test coverage, Performance, Readability

---

## 1. Краткий вывод

Архитектура проекта в целом грамотная: Clean Architecture на Android (domain → data → feature), Ktor + Exposed на бэкенде, ETL-пайплайн с dry-run. Однако обнаружены **4 CRITICAL**, **11 HIGH** и множество MEDIUM-проблем, блокирующих merge в production. Главные паттерны проблем:

1. **Отсутствие авторизации** на бэкенде — JWT аутентификация есть, но проверки "кто может делать что" нет на большинстве эндпоинтов (IDOR, privilege escalation)
2. **SQL injection** через LIKE-запрос в EventRepository
3. **Placeholder-заглушки** в certificate pinning и JWT secrets
4. **Утечки корутин** в ViewModel'ях и проглатывание CancellationException

---

## 2. Checklist

### CRITICAL (Must fix before merge)

| # | File | Line(s) | Issue | Fix |
|---|------|---------|-------|-----|
| C1 | `backend/.../repository/EventRepository.kt` | 28-32 | **SQL injection** — `like "%${it.lowercase()}%"` interpolates user input into SQL | Use parameterized LIKE with escaped wildcards (see fix below) |
| C2 | `backend/.../routes/EventRoutes.kt` | 62-79 | **No authorization** on PUT/DELETE events — any user can modify/delete any event | Add organizer ownership check |
| C3 | `backend/.../resources/application.yaml` | 19 | **Hardcoded JWT secret** `"change-me-in-production..."` — forgeable tokens if env var unset | Fail startup if `JWT_SECRET` env var is missing |
| C4 | `skeleton/.../viewmodel/EventsListViewModel.kt` | 67-74 | **Coroutine leak** — `refresh()`/`retry()` launch new collectors without cancelling previous | Store and cancel Job before re-launching |

### HIGH

| # | File | Line(s) | Issue |
|---|------|---------|-------|
| H1 | `backend/.../plugins/Security.kt` | 18-25 | Refresh tokens accepted as access tokens — no `type` claim check |
| H2 | `backend/.../routes/AuthRoutes.kt` | 106-113 | Refresh rotation incomplete — no new refresh token issued |
| H3 | `backend/.../routes/EventRoutes.kt` | 101-118 | No authorization on application listing and status change |
| H4 | `backend/.../routes/SnoRoutes.kt` | 48-60 | No authorization on membership status change |
| H5 | `backend/.../routes/NotificationRoutes.kt` | 23-46 | IDOR — any user can read/delete any notification |
| H6 | `backend/.../plugins/Cors.kt` | 16 | `anyHost()` with no production guard |
| H7 | `skeleton/.../repository/AuthRepositoryImpl.kt` | 81, 131 | Empty string saved as access token when Firebase returns null |
| H8 | `skeleton/.../repository/EventRepositoryImpl.kt` | 30-36 | N+1 query anti-pattern — `getTagNames()` per entity in Flow.map |
| H9 | `skeleton/.../repository/EventRepositoryImpl.kt` | 74 | Search filters silently discarded (`filters?.let { null }`) |
| H10 | `skeleton/.../di/RepositoryModule.kt` | — | Missing `NotificationRepository` binding → Hilt compile failure |
| H11 | `skeleton/.../data/sync/DeltaSyncWorker.kt` | 87 | Catches `CancellationException` → worker can't be cancelled |

### MEDIUM

| # | File | Line(s) | Issue |
|---|------|---------|-------|
| ~~M1~~ | ~~`NetworkModule.kt` / `network_security_config.xml`~~ | ~~61-62 / 33-34~~ | ~~Placeholder certificate pin hashes~~ **FIXED** — real SPKI SHA-256 pins (ISRG Root X1, GlobalSign Root R4) now in place |
| M2 | `backend/.../config/DatabaseConfig.kt` | 44 | DB URL logged (may contain credentials) |
| M3 | `backend/.../auth/JwtConfig.kt` | 16, 31-37 | Same HMAC secret for access and refresh tokens |
| M4 | `backend/.../repository/SnoRepository.kt` | 59-65 | N+1 COUNT queries in `toSnoDto()` |
| M5 | `skeleton/.../repository/UserRepositoryImpl.kt` | 45 | `uploadAvatar` returns hardcoded fake URL |
| M6 | `skeleton/.../di/DataModule.kt` | 43-56 | `EncryptedSharedPreferences` crash on broken Keystore — no fallback |
| M7 | `skeleton/.../database/di/DatabaseModule.kt` | 65 | `fallbackToDestructiveMigration` with no build-type guard |
| M8 | `skeleton/.../viewmodel/AuthViewModel.kt` | 87-116 | Duplicated admin login code |
| M9 | `skeleton/.../viewmodel/AuthViewModel.kt` | 29-30 | Channel events can be lost in Compose |
| M10 | `migration/scripts/etl_firestore_to_pg.py` | CLI | Encryption key visible in `/proc/cmdline` |
| M11 | `backend/.../routes/UserRoutes.kt` | 41 | "leader" role can update any user (privilege escalation) |

---

## 3. Concrete Fixes

### Fix C1: SQL injection in EventRepository.kt

```diff
--- a/backend/src/main/kotlin/ru/yasno/api/repository/EventRepository.kt
+++ b/backend/src/main/kotlin/ru/yasno/api/repository/EventRepository.kt
@@ -25,9 +25,12 @@
     fun findAll(query: String?, ...): List<EventDto> = transaction {
         var condition: Op<Boolean> = Op.TRUE

-        query?.takeIf { it.isNotBlank() }?.let {
-            condition = condition and
-                (Events.title.lowerCase() like "%${it.lowercase()}%")
+        query?.takeIf { it.isNotBlank() }?.let { q ->
+            val escaped = q.lowercase()
+                .replace("\\", "\\\\")
+                .replace("%", "\\%")
+                .replace("_", "\\_")
+            condition = condition and (Events.title.lowerCase() like "%${escaped}%")
         }
```

### Fix C2: Authorization on event routes

```diff
--- a/backend/src/main/kotlin/ru/yasno/api/routes/EventRoutes.kt
+++ b/backend/src/main/kotlin/ru/yasno/api/routes/EventRoutes.kt
@@ -60,6 +60,11 @@
             put("/{id}") {
                 val principal = call.principal<JWTPrincipal>()!!
                 val eventId = call.parameters["id"]!!.let(UUID::fromString)
+                val existing = eventRepository.findById(eventId)
+                    ?: return@put call.respond(HttpStatusCode.NotFound)
+                if (existing.organizerId != principal.userId && principal.role != "admin") {
+                    return@put call.respond(HttpStatusCode.Forbidden, "Not the event organizer")
+                }
                 val request = call.receive<UpdateEventRequest>()
                 val updated = eventRepository.update(eventId, request)
```

### Fix C3: Fail on missing JWT secret

```diff
--- a/backend/src/main/resources/application.yaml
+++ b/backend/src/main/resources/application.yaml
@@ -16,7 +16,7 @@
 jwt:
   issuer: "yasno-api"
   audience: "yasno-mobile"
-  secret: "change-me-in-production-min-32-chars!!"
+  secret: ${JWT_SECRET}   # REQUIRED — no default; app fails to start if unset
   accessTokenExpiry: 3600000
```

```diff
--- a/backend/src/main/kotlin/ru/yasno/api/auth/JwtConfig.kt
+++ b/backend/src/main/kotlin/ru/yasno/api/auth/JwtConfig.kt
@@ -10,6 +10,9 @@
     val audience = config.property("jwt.audience").getString()
     val secret = config.property("jwt.secret").getString()

+    require(secret.length >= 32 && secret != "change-me-in-production-min-32-chars!!") {
+        "JWT_SECRET must be set to a strong secret (≥32 chars)"
+    }
     private val algorithm = Algorithm.HMAC256(secret)
```

### Fix C4: Coroutine leak in EventsListViewModel

```diff
--- a/skeleton/feature/events/viewmodel/EventsListViewModel.kt
+++ b/skeleton/feature/events/viewmodel/EventsListViewModel.kt
@@ -18,6 +18,7 @@
 class EventsListViewModel @Inject constructor(
     private val repository: EventRepository,
 ) : ViewModel() {
+    private var collectionJob: Job? = null

     private val _state = MutableStateFlow(EventsListUiState())
     val state: StateFlow<EventsListUiState> = _state.asStateFlow()
@@ -24,7 +25,8 @@
     init { loadEvents() }

     private fun loadEvents() {
-        viewModelScope.launch {
+        collectionJob?.cancel()
+        collectionJob = viewModelScope.launch {
             _state.update { it.copy(isLoading = true) }
             repository.observeApprovedEvents()
```

### Fix H1: Reject refresh tokens as access tokens

```diff
--- a/backend/src/main/kotlin/ru/yasno/api/plugins/Security.kt
+++ b/backend/src/main/kotlin/ru/yasno/api/plugins/Security.kt
@@ -18,6 +18,7 @@
             validate { credential ->
                 val sub = credential.payload.subject
                 val aud = credential.payload.audience
+                val type = credential.payload.getClaim("type")?.asString()
-                if (sub != null && aud.contains(jwtConfig.audience)) {
+                if (sub != null && aud.contains(jwtConfig.audience) && type != "refresh") {
                     JWTPrincipal(credential.payload)
                 } else null
```

### Fix H2: Complete refresh token rotation

```diff
--- a/backend/src/main/kotlin/ru/yasno/api/routes/AuthRoutes.kt
+++ b/backend/src/main/kotlin/ru/yasno/api/routes/AuthRoutes.kt
@@ -106,6 +106,11 @@
             refreshTokenRepo.delete(stored.id)

             val newAccess = jwtConfig.generateAccessToken(stored.userId, role)
-            call.respond(TokenResponse(accessToken = newAccess, refreshToken = ""))
+            val newRefresh = jwtConfig.generateRefreshToken(stored.userId)
+            refreshTokenRepo.save(RefreshToken(
+                userId = stored.userId,
+                token = newRefresh,
+                expiresAt = Clock.System.now().plus(30.days),
+            ))
+            call.respond(TokenResponse(accessToken = newAccess, refreshToken = newRefresh))
```

### Fix H7: Don't save empty access token

```diff
--- a/skeleton/core/data/repository/AuthRepositoryImpl.kt
+++ b/skeleton/core/data/repository/AuthRepositoryImpl.kt
@@ -78,7 +78,9 @@
             val tokenResult = user.getIdToken(true).await()
-            tokenStorage.saveAccessToken(tokenResult.token ?: "")
+            val token = tokenResult.token
+            if (token.isNullOrBlank()) return Result.failure(IllegalStateException("Firebase returned null token"))
+            tokenStorage.saveAccessToken(token)
```

### Fix H11: Don't catch CancellationException

```diff
--- a/skeleton/core/data/sync/DeltaSyncWorker.kt
+++ b/skeleton/core/data/sync/DeltaSyncWorker.kt
@@ -84,6 +84,7 @@
             return Result.success(outputData)

+        } catch (e: CancellationException) {
+            throw e
         } catch (e: Exception) {
             Timber.e(e, "Delta sync failed")
```

---

## 4. Test Coverage Gaps

| Area | Status | Missing |
|------|--------|---------|
| `EventRepositoryImpl` | **Zero tests** | Observe, search, create, update paths |
| `EventsListViewModel` | **Zero tests** | All state transitions, refresh, error |
| `UserRepositoryImpl` | **Zero tests** | Upload avatar, profile update |
| `SnoRepositoryImpl` | **Zero tests** | CRUD operations |
| `ApplicationRepositoryImpl` | **Zero tests** | CRUD operations |
| Backend routes | **Zero tests** | All authorization checks, input validation |
| Backend repositories | **Zero tests** | SQL queries, error handling |
| `DeltaSyncWorkerTest` | Partial | MAX_RETRIES path, null body, CancellationException |
| `AuthViewModelTest` | Partial | Admin login, registration failure, double-tap |
| Migration ETL | **Zero tests** | Batching, checkpoints, validation, encryption |

**Recommendation**: Minimum before merge — add unit tests for all backend route authorization logic and the two zero-coverage Android ViewModels.

---

## 5. Risks & Mitigations

| # | Risk | Impact | Mitigation |
|---|------|--------|------------|
| R1 | Missing backend authorization → IDOR/privilege escalation in production | **Critical** | Add ownership checks to all mutation endpoints before merge |
| R2 | SQL injection in search → DB compromise | **Critical** | Parameterize LIKE query (Fix C1) |
| R3 | Hardcoded JWT secret ships to production | **Critical** | Fail startup on missing env var (Fix C3) |
| ~~R4~~ | ~~Certificate pin placeholders → no pinning or app DoS~~ | ~~**High**~~ | **FIXED** — real pins deployed; see `network_security_config.xml` and `CertificatePinningTest.kt` |
| R5 | Coroutine leaks → memory pressure, duplicate API calls | **High** | Cancel previous Job on refresh (Fix C4) |
| R6 | Zero backend test coverage → regressions after fixes | **High** | Add integration tests with Ktor `testApplication` |
| R7 | `anyHost()` CORS → cross-origin attacks | **High** | Restrict to app domain in production config |
| R8 | EncryptedSharedPreferences crash on broken Keystore | **Medium** | Wrap in try-catch, fallback to regular prefs with warning |

---

## Verdict

**BLOCK MERGE** until C1-C4 and H1-H2 are resolved. The remaining HIGH/MEDIUM items should be tracked as follow-up tasks within the same sprint.
