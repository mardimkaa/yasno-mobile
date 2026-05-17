# Техническая документация проекта Yasno

Документ описывает фактическое состояние проекта по исходному коду, Gradle-конфигурации, Android manifest, ресурсам и тестам. Существующие файлы документации, офисные документы и каталоги документации не использовались как источник.

## 1. Что представляет собой проект

Yasno состоит из двух связанных частей:

- Android-клиент: Gradle-модуль `:app`, пакет `ru.yasno.app`.
- Backend: отдельный Gradle-проект в каталоге `backend`, пакет `ru.yasno.api`.

Корневой Android build подключает только `:app` через `settings.gradle.kts`. Серверная часть имеет собственные `backend/settings.gradle.kts` и `backend/build.gradle.kts`, поэтому backend не является subproject корневой Android-сборки. Связь между клиентом и сервером проходит через HTTP/WebSocket API: Android описывает контракт в `app/src/main/java/ru/yasno/app/data/remote/YasnoApi.kt`, backend реализует соответствующие группы маршрутов в `backend/src/main/kotlin/ru/yasno/api/routes`.

Основные предметные области:

- `auth`: логин, регистрация, refresh token, logout, смена и восстановление пароля.
- `users/profile`: текущий пользователь, публичные профили, поиск пользователей, профильные события и заявки.
- `events`: каталог мероприятий, детальная карточка, создание/редактирование, регистрации, ответственные, приглашения.
- `SNO`: научные студенческие объединения, подписки, членство, роли, кабинет, аудит, управление участниками.
- `social`: лента, стены пользователей/SNO, посты, комментарии, реакции, репосты, activity, moderation.
- `chat`: список чатов, direct chat, SNO chat, сообщения, вложения, read state, events, WebSocket.
- `notifications`: список уведомлений, unread count, mark-read/delete, локальная синхронизация.
- `uploads`: загрузка изображений, SHA-256 дедупликация, локальный и серверный upload cache.
- `moderation`: жалобы, moderation cases, hide/restore/close-no-action.

Ключевые источники в коде:

- `settings.gradle.kts`
- `build.gradle.kts`
- `gradle/libs.versions.toml`
- `app/build.gradle.kts`
- `app/src/main/AndroidManifest.xml`
- `app/src/main/java/ru/yasno/app`
- `backend/build.gradle.kts`
- `backend/src/main/kotlin/ru/yasno/api`

## 2. Сборка и окружение

### 2.1 Android build

Android-приложение находится в `app`. Корневой проект называется `yasno-android`, а Android namespace/application id равны `ru.yasno.app`.

Платформенные версии берутся из `gradle/libs.versions.toml`:

- Android Gradle Plugin: `8.7.3`.
- Kotlin: `2.1.0`.
- KSP: `2.1.0-1.0.29`.
- JVM target: `17`.
- `compileSdk`: `35`.
- `targetSdk`: `35`.
- `minSdk`: `24`.

`app/build.gradle.kts` включает плагины:

- `com.android.application`
- `org.jetbrains.kotlin.android`
- `org.jetbrains.kotlin.plugin.compose`
- `com.google.devtools.ksp`
- `com.google.dagger.hilt.android`

Включены:

- Jetpack Compose (`buildFeatures.compose = true`);
- `BuildConfig`;
- Room schema export через KSP argument `room.schemaLocation`;
- unit tests with Android resources;
- packaging excludes для некоторых `META-INF` ресурсов.

### 2.2 Android build types

В `app/build.gradle.kts` определены три build type:

- `debug`
  - `applicationIdSuffix = ".debug"`;
  - `versionNameSuffix = "-debug"`;
  - debuggable;
  - minify выключен;
  - `API_BASE_URL` берет фактически настроенный URL;
  - `ENABLE_LEAK_CANARY = true`.

- `staging`
  - наследуется от `debug`, но принудительно `isDebuggable = false`;
  - `applicationIdSuffix = ".staging"`;
  - `versionNameSuffix = "-staging"`;
  - minify и resource shrink включены;
  - release signing, если есть keystore, иначе debug signing;
  - локальные debug API URL заменяются на публичный `https://api.yasno.ru/`;
  - `ENABLE_LEAK_CANARY = false`.

- `release`
  - debuggable выключен;
  - minify и resource shrink включены;
  - release signing, если есть keystore, иначе debug signing;
  - локальные debug API URL заменяются на публичный `https://api.yasno.ru/`;
  - `ENABLE_LEAK_CANARY = false`.

Версия приложения по умолчанию:

- `versionCode = 1`;
- `versionName = "0.1.0"`.

CI может переопределить версию через Gradle properties `versionCode` и `versionName`.

### 2.3 Android BuildConfig и секреты

`app/build.gradle.kts` загружает секреты из переменных окружения или `local.properties`.

Используемые значения:

- `YASNO_API_BASE_URL`: базовый URL API, по умолчанию `https://api.yasno.ru/`.
- `YASNO_AUTH_MODE`: режим auth repository, по умолчанию `remote`.
- `SENTRY_DSN`: DSN для Sentry.
- `RELEASE_KEYSTORE_PATH` / `KEYSTORE_PATH`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`: release signing.

Сгенерированные поля:

- `BuildConfig.API_BASE_URL`;
- `BuildConfig.AUTH_REPOSITORY_MODE`;
- `BuildConfig.SENTRY_DSN`;
- `BuildConfig.ENABLE_LEAK_CANARY`.

`AUTH_REPOSITORY_MODE` влияет на DI в `AuthModule`: значение `stub` выбирает `StubAuthRepository`, остальные значения выбирают `RemoteAuthRepository`.

### 2.4 Основные Android-зависимости

По `gradle/libs.versions.toml` и `app/build.gradle.kts` приложение использует:

- Compose BOM `2024.12.01`;
- Material 3, Compose Navigation, Activity Compose, lifecycle runtime/viewmodel compose;
- Hilt `2.53.1`;
- Retrofit `2.11.0`;
- OkHttp `4.12.0`;
- Moshi `1.15.2`;
- Kotlin coroutines `1.9.0`;
- Room `2.6.1`;
- SQLCipher `4.5.4`;
- AndroidX Security Crypto `1.1.0-alpha06`;
- WorkManager `2.10.0`;
- Coil `2.7.0`;
- Timber `5.0.1`;
- Sentry Android `7.18.0`;
- LeakCanary `2.14` только для debug.

Тестовый стек:

- JUnit 4;
- Truth;
- MockK;
- kotlinx-coroutines-test;
- Turbine;
- MockWebServer;
- AndroidX Test Runner;
- Espresso;
- Hilt testing;
- WorkManager testing;
- Room testing.

### 2.5 Backend build

Backend находится в `backend` и собирается отдельно. `backend/build.gradle.kts` применяет:

- Kotlin JVM;
- Ktor plugin;
- Kotlin serialization plugin.

Application main class:

- `ru.yasno.api.ApplicationKt`

Группа и версия:

- `group = "ru.yasno"`;
- `version = "0.1.0"`.

Backend использует:

- Ktor Server Core/Netty;
- Ktor content negotiation и kotlinx serialization JSON;
- Ktor auth и JWT auth;
- Ktor status pages;
- Ktor CORS;
- Ktor call logging;
- Ktor YAML config;
- Ktor WebSockets;
- Ktor Conditional Headers;
- Exposed Core/DAO/JDBC/Java Time;
- PostgreSQL driver;
- HikariCP;
- BCrypt;
- Jakarta Mail;
- Logback.

### 2.6 Backend environment variables

При локальном запуске через Gradle task `run` backend выставляет дефолты для:

- `DATABASE_URL`: `jdbc:postgresql://localhost:5432/yasno`;
- `DATABASE_USER`: `yasno`;
- `DATABASE_PASSWORD`: `yasno_secret`;
- `JWT_SECRET`: `dev-secret-key-at-least-32-chars-long!!`;
- `PUBLIC_API_HOST`: `api.yasno.ru`;
- `RESET_PASSWORD_BASE_URL`: `https://api.yasno.ru`;
- `CORS_ALLOWED_HOSTS`: `api.yasno.ru`;
- `PORT`: `8080`.

В runtime код также читает:

- `ANDROID_ASSETLINKS_RELEASE_PACKAGE`;
- `ANDROID_ASSETLINKS_RELEASE_SHA256`;
- `ANDROID_ASSETLINKS_DEBUG_PACKAGE`;
- `ANDROID_ASSETLINKS_DEBUG_SHA256`;
- upload-related переменные в upload routes;
- SMTP/password-reset параметры через сервисы восстановления пароля и email.

## 3. Android-приложение

### 3.1 Точка входа и жизненный цикл

`app/src/main/AndroidManifest.xml` объявляет:

- `android:name=".YasnoApp"`;
- одну activity `MainActivity`;
- `launchMode="singleTop"`;
- `windowSoftInputMode="adjustResize"`;
- launcher intent filter;
- deep link intent filters для `yasno://...` и `https://api.yasno.ru/...` / `https://yasno.ru/...`;
- permissions `INTERNET`, `ACCESS_NETWORK_STATE`, `POST_NOTIFICATIONS` для API 33+;
- optional camera features;
- backup disabled;
- network security config;
- Sentry auto-init disabled in manifest;
- WorkManager default initializer removed, потому что используется Hilt worker factory.

`YasnoApp`:

- помечен `@HiltAndroidApp`;
- реализует `ImageLoaderFactory`;
- реализует `Configuration.Provider` для WorkManager;
- внедряет `HiltWorkerFactory`;
- в debug сажает `Timber.DebugTree`;
- в release при наличии DSN инициализирует Sentry и `SentryTimberTree`;
- в release без DSN использует `ReleaseTree`;
- планирует `NotificationSyncScheduler.schedule(this)`;
- планирует `UploadCachePruneScheduler.schedule(this)`;
- настраивает Coil ImageLoader с memory cache, disk cache и отдельным OkHttp cache для изображений.

`MainActivity`:

- помечена `@AndroidEntryPoint`;
- внедряет `AuthRepository` и `SettingsRepository`;
- включает edge-to-edge;
- запрашивает `POST_NOTIFICATIONS` на Android 13+ только если push notifications включены в настройках;
- вычисляет `WindowWidthSizeClass`;
- читает theme mode через `settingsRepository.observeThemeMode()`;
- выбирает светлую/темную/системную тему;
- запускает `YasnoTheme` и `YasnoNavHost`.

### 3.2 UI stack

UI построен на Jetpack Compose. Основные каталоги:

- `app/src/main/java/ru/yasno/app/ui/screen/auth`
- `app/src/main/java/ru/yasno/app/ui/screen/home`
- `app/src/main/java/ru/yasno/app/ui/screen/events`
- `app/src/main/java/ru/yasno/app/ui/screen/create`
- `app/src/main/java/ru/yasno/app/ui/screen/sno`
- `app/src/main/java/ru/yasno/app/ui/screen/sno/cabinet`
- `app/src/main/java/ru/yasno/app/ui/screen/profile`
- `app/src/main/java/ru/yasno/app/ui/screen/messages`
- `app/src/main/java/ru/yasno/app/ui/screen/social`
- `app/src/main/java/ru/yasno/app/ui/screen/notifications`
- `app/src/main/java/ru/yasno/app/ui/screen/search`
- `app/src/main/java/ru/yasno/app/ui/screen/activity`
- `app/src/main/java/ru/yasno/app/ui/screen/moderation`
- `app/src/main/java/ru/yasno/app/ui/screen/onboarding`

Переиспользуемые компоненты находятся в:

- `app/src/main/java/ru/yasno/app/ui/components`
- `app/src/main/java/ru/yasno/app/ui/components/post`
- `app/src/main/java/ru/yasno/app/ui/theme`
- `app/src/main/java/ru/yasno/app/ui/preview`

Состояние экранов обычно выражается data class `*UiState`, а одноразовые события выражаются `*UiEffect`, `*Event`, `SharedFlow` или `Channel`.

### 3.3 Navigation

Навигация централизована в:

- `app/src/main/java/ru/yasno/app/ui/navigation/Routes.kt`
- `app/src/main/java/ru/yasno/app/ui/navigation/YasnoNavHost.kt`
- `app/src/main/java/ru/yasno/app/ui/navigation/LaunchViewModel.kt`

Примечание по пакетам: физический путь `ui/navigation`, но package declaration у `Routes` и `YasnoNavHost` равен `ru.yasno.app.core.navigation`.

Основные routes:

- `onboarding`
- `login`
- `register`
- `forgot_password`
- `reset-password?token={token}`
- `home`
- `events`
- `messages?peerUserId={peerUserId}`
- `chat/{chatId}`
- `event/{eventId}`
- `post/{postId}?focusComments={focusComments}`
- `post/{postId}/media?index={index}`
- `sno_list`
- `sno/{snoId}`
- `sno/{snoId}/cabinet?tab={tab}`
- `sno/{snoId}/audit`
- `sno/{snoId}/members`
- `sno/{snoId}/people?tab={tab}`
- `profile`
- `profile/events`
- `profile/edit`
- `settings`
- `user/{userId}/public`
- `change_password`
- `search?query={query}&tab={tab}&snoId={snoId}`
- `notifications`
- `activity/{scopeType}/{scopeId}?title={title}`
- `moderation/cases/{caseId}`
- `create_event?snoId={snoId}&eventId={eventId}`
- `create_post?targetType={targetType}&targetId={targetId}&attachedEventId={attachedEventId}`
- `post/{postId}/edit`
- `post/{postId}/repost`
- `post/{postId}/reactions`
- `create_sno`

`Routes` содержит factory-функции, которые URL-encode аргументы:

- `eventDetail(eventId)`
- `messages(peerUserId)`
- `postDetail(postId, focusComments)`
- `postMedia(postId, index)`
- `chat(chatId)`
- `snoDetail(snoId)`
- `snoCabinet(snoId, tab)`
- `snoAudit(snoId)`
- `snoPeople(snoId, tab)`
- `moderationCase(caseId)`
- `activityHistory(scopeType, scopeId, title)`
- `publicProfile(userId)`
- `search(query, tab, snoId)`
- `createEvent(snoId, eventId)`
- `createPost(targetType, targetId, attachedEventId)`
- `resetPassword(token)`

Deep links поддерживаются для:

- events;
- posts;
- chats;
- SNO;
- profile;
- profile events;
- public profile;
- moderation cases;
- password reset.

Поддерживаемые схемы:

- custom scheme `yasno://...`;
- web links `https://api.yasno.ru/...`;
- legacy web links `https://yasno.ru/...`.

`YasnoNavHost`:

- вычисляет стартовый экран через `LaunchViewModel`;
- хранит `pendingDeepLink`, если deep link требует авторизацию;
- после успешной авторизации replay pending route;
- при `AuthEvent` чистит badges и переводит пользователя на `login`;
- обновляет notification/chat badges при смене auth state/current destination;
- использует bottom navigation bar на compact/medium и navigation rail на expanded width;
- показывает основные tab items: feed, messages, SNO, profile;
- использует `SavedStateHandle` result keys для transient сообщений между экранами.

### 3.4 MVVM и state management

ViewModel-классы помечены `@HiltViewModel` и получают зависимости через constructor injection.

Типовой паттерн:

- private `MutableStateFlow(UiState())`;
- public immutable `StateFlow`;
- optional `MutableSharedFlow<UiEffect>` или `Channel<Event>` для одноразовых событий;
- операции выполняются в `viewModelScope.launch`;
- UI вызывает методы ViewModel, а не repository напрямую.

Примеры:

- `LoginViewModel`: `LoginUiState`, `LoginUiEffect`, `MutableSharedFlow`.
- `RegisterViewModel`: `RegisterUiState`.
- `ResetPasswordConfirmViewModel`: `ResetPasswordConfirmUiState`, `ResetPasswordTokenState`.
- `HomeViewModel`: `HomeUiState`, load/filter/feed operations.
- `EventCatalogViewModel`: catalog state and filters.
- `EventDetailViewModel`: `EventDetailUiState`, `EventDetailUiEffect`.
- `CreateEventViewModel`: `CreateEventUiState`, navigation events, upload job.
- `SnoListViewModel`: SNO catalog state.
- `SnoDetailViewModel`: `SnoDetailUiState`, `SnoDetailUiEffect`.
- `SnoMembersManagementViewModel`: management state/effects.
- `SnoCabinetViewModel`: cabinet summary/edit state.
- `ProfileViewModel`, `PublicProfileViewModel`, `EditProfileViewModel`, `SettingsViewModel`, `ChangePasswordViewModel`.
- `MessagesViewModel`, `ChatViewModel`.
- `CreatePostViewModel`, `PostDetailViewModel`, `EditPostViewModel`, `PostMediaViewerViewModel`.
- `NotificationsViewModel`.
- `SearchViewModel`.
- `ModerationCaseViewModel`.
- `ActivityHistoryViewModel`.
- `NotificationBadgeViewModel`, `ChatBadgeViewModel`.

### 3.5 Domain layer

Domain layer расположен в `app/src/main/java/ru/yasno/app/domain`. Он содержит repository-контракты, use cases и domain models. Android framework зависимости здесь не нужны.

Основные repository-интерфейсы:

- `EventsRepository`
- `SnoRepository`
- `UniversityRepository`
- `NotificationsRepository`
- `PublicProfileRepository`
- `SettingsRepository`
- `UserRelationsRepository`
- `SocialRepository`
- `ChatRepository`

Основные группы use cases:

- Events:
  - `CreateEventUseCase`
  - `LoadEventForEditUseCase`
  - `UpdateEventUseCase`
  - `UploadEventImageUseCase`
  - `LoadEventDetailUseCase`
  - `RegisterForEventUseCase`
  - `ToggleEventReminderUseCase`
  - `LoadEventResponsibleCandidatesUseCase`
  - `InviteEventResponsibleUseCase`
  - `ReorderEventResponsiblesUseCase`
  - `HideEventFromWallUseCase`
  - `RestoreEventToWallUseCase`
  - `DeleteEventUseCase`

- SNO:
  - `FilterSnoListUseCase`
  - `CreateSnoUseCase`
  - `CheckSnoNameAvailabilityUseCase`
  - `LoadSnoDetailUseCase`
  - `JoinSnoUseCase`
  - `LeaveSnoUseCase`
  - `SubscribeToSnoUseCase`
  - `UnsubscribeFromSnoUseCase`
  - `LoadSnoMembershipsUseCase`
  - `UpdateSnoMembershipStatusUseCase`
  - `UpdateSnoMemberRoleUseCase`
  - `RemoveSnoMemberUseCase`
  - `TransferSnoOwnershipUseCase`

- Profile:
  - `LoadProfileDataUseCase`
  - `UpdateProfileUseCase`
  - `AcceptEventResponsibilityInviteUseCase`
  - `DeclineEventResponsibilityInviteUseCase`

- Social:
  - `LoadFeedPageUseCase`
  - `LoadUserWallUseCase`
  - `LoadSnoWallUseCase`
  - `LoadSnoPostsUseCase`
  - `LoadUserPostsUseCase`
  - `CreateSnoPostUseCase`
  - `CreatePersonalPostUseCase`
  - `UploadPostMediaUseCase`
  - `TogglePostReactionUseCase`
  - `LoadPostCommentsUseCase`
  - `CreatePostCommentUseCase`
  - `TogglePostCommentReactionUseCase`
  - `DeletePostCommentUseCase`
  - `UpdatePostCommentUseCase`
  - `PinSnoPostUseCase`
  - `UnpinSnoPostUseCase`
  - `RepostPostUseCase`
  - `LoadPostUseCase`
  - `HidePostUseCase`
  - `DeletePostUseCase`
  - `RestorePostUseCase`
  - `ReportContentUseCase`
  - `LoadModerationCaseUseCase`
  - `HideModerationCaseUseCase`
  - `RestoreModerationCaseUseCase`
  - `CloseModerationCaseNoActionUseCase`
  - `LoadActivityUseCase`

- Chat:
  - `LoadChatsUseCase`
  - `StartDirectChatUseCase`
  - `LoadChatMessagesUseCase`
  - `SendChatMessageUseCase`
  - `ObserveChatEventsUseCase`
  - `LoadChatEventsUseCase`
  - `LoadChatUnreadCountUseCase`
  - `MarkChatReadUseCase`
  - `UpdateChatMessageUseCase`
  - `DeleteChatMessageUseCase`
  - `ReportChatMessageUseCase`

- Notifications:
  - `LoadNotificationsPageUseCase`
  - `LoadUnreadNotificationCountUseCase`
  - `MarkNotificationReadUseCase`
  - `MarkAllNotificationsReadUseCase`
  - `DeleteNotificationUseCase`
  - `DeleteAllNotificationsUseCase`

- Search/Home/University:
  - `LoadSearchContentUseCase`
  - `SearchContentUseCase`
  - `LoadHomeFeedUseCase`
  - `FilterHomeFeedUseCase`
  - `LoadUniversitiesUseCase`
  - `CreateUniversityUseCase`

Domain models включают:

- `Event`, `EventResponsible`, `EventResponsibilityInvite`, `MyEvents`;
- `Sno`, `PublicSnoMember`, `SnoSubscriber`, `SnoCabinetSummary`, `SnoRelationSnapshot`;
- `UserProfile`, `PublicUserSearchResult`;
- `SocialPost`, `PostComment`, `FeedItem`, `WallItem`, `ActivityEntry`, `AuditEntry`, `ModerationCase`, `CursorPage`;
- `ChatSummary`, `ChatMessage`, `ChatAttachment`, `ChatReadState`, `ChatEvent`;
- `AppNotification`, `NotificationStatusFilter`;
- `University`;
- `Contact`, `SocialLink`.

Важный принцип: UI работает с domain/UI моделями, а не с API DTO напрямую. Преобразования выполняются в data layer через mapper-функции.

### 3.6 Data layer и dependency injection

Data layer расположен в `app/src/main/java/ru/yasno/app/data`.

Основные реализации repository:

- `EventsRepositoryImpl`
- `SnoRepositoryImpl`
- `UniversityRepositoryImpl`
- `NotificationsRepositoryImpl`
- `PublicProfileRepositoryImpl`
- `SettingsRepositoryImpl`
- `UserRelationsRepositoryImpl`
- `SocialRepositoryImpl`
- `ChatRepositoryImpl`

DI bindings находятся в `RepositoriesModule`, установленном в `SingletonComponent`. Все repository implementations привязаны к domain interfaces через `@Binds @Singleton`.

Отдельные DI modules:

- `AuthModule`: выбирает `RemoteAuthRepository` или `StubAuthRepository`, предоставляет `TokenStorage`.
- `NetworkModule`: предоставляет Moshi, OkHttp, RefreshTokenApi, Retrofit, YasnoApi.
- `DatabaseModule`: создает SQLCipher Room database и DAO.
- `EventImageUploadModule`: связывает upload abstractions для событий и media draft store.

### 3.7 Network layer

Network layer расположен в:

- `app/src/main/java/ru/yasno/app/data/remote/YasnoApi.kt`
- `NetworkModule.kt`
- `AuthHeaderInterceptor.kt`
- `TokenRefreshAuthenticator.kt`
- `RefreshTokenApi.kt`
- `AuthRequestPolicy.kt`
- `ApiMappers.kt`
- `ConflictMappers.kt`
- `ServerAssetUrlResolver.kt`

`NetworkModule`:

- создает `Moshi` с `KotlinJsonAdapterFactory`;
- создает основной `OkHttpClient`;
- включает timeout 30 секунд на connect/read;
- включает HTTP cache 50 MiB;
- добавляет `AuthHeaderInterceptor`;
- добавляет `TokenRefreshAuthenticator`;
- в debug добавляет `HttpLoggingInterceptor` с `BODY`;
- создает отдельный refresh client без auth interceptor/authenticator;
- создает Retrofit с `BuildConfig.API_BASE_URL` и Moshi converter.

`AuthRequestPolicy` считает не требующими Authorization:

- `/api/v1/auth/login`
- `/api/v1/auth/register`
- `/api/v1/auth/refresh`
- `/api/v1/auth/password/reset`
- `/api/v1/auth/password/reset/validate`
- `/api/v1/auth/password/reset/confirm`
- `/api/v1/auth/google`

Все остальные paths требуют Bearer token.

`AuthHeaderInterceptor`:

- проверяет policy;
- не перезаписывает уже выставленный `Authorization`;
- берет access token из `TokenStorage`;
- добавляет header `Authorization: Bearer <token>`.

`TokenRefreshAuthenticator`:

- срабатывает на auth-required запросах;
- ограничивает количество попыток через response chain count;
- берет refresh token из `TokenStorage`;
- синхронизирует refresh через lock;
- если другой запрос уже обновил access token, переиспользует новый token;
- вызывает `RefreshTokenApi.refresh`;
- сохраняет новый access token и новый refresh token, если сервер его вернул;
- при 401/403 во время refresh чистит session и эмитит `AuthEvent.SessionExpired`;
- при сетевых/5xx ошибках пробрасывает `IOException`, чтобы запрос мог быть повторен согласно политике OkHttp.

`ServerAssetUrlResolver`:

- нормализует `/uploads/...` ссылки в отображаемые абсолютные URL через origin `API_BASE_URL`;
- превращает абсолютные upload URL обратно в portable path `/uploads/...` для отправки на сервер.

### 3.8 API contract на Android

`YasnoApi` содержит Retrofit methods и DTO для всех major API groups:

- Auth:
  - login/register/refresh/change password/password reset/logout.
- Users:
  - current user;
  - update user;
  - applications;
  - my events;
  - user search;
  - public profile;
  - user posts/wall;
  - personal posts;
  - memberships/subscriptions.
- Universities:
  - list/create.
- Events:
  - list/detail/create/update/delete;
  - responsible candidates/invites/reorder;
  - apply/cancel application.
- Social:
  - feed;
  - post reactions;
  - comments;
  - reposts;
  - hide/restore;
  - moderation reports/cases;
  - activity.
- Chat:
  - chat list;
  - direct chat;
  - messages;
  - chat events;
  - unread count;
  - read state;
  - send/update/delete message;
  - mark read.
- Uploads:
  - multipart image upload;
  - probe image by SHA-256.
- SNO:
  - list/detail/update;
  - upcoming events;
  - cabinet summary;
  - audit;
  - posts/wall;
  - create;
  - membership/subscription;
  - members/subscribers;
  - check name;
  - membership management;
  - transfer ownership.
- Notifications:
  - list;
  - mark read;
  - mark all read;
  - delete one/all;
  - unread count.

Pagination styles:

- `PaginatedResponse<T>` uses page/size for events catalog.
- `CursorPageResponse<T>` uses `cursor`, `limit`, `nextCursor`, `hasMore` for feed/wall/comments/chat/events/notifications/activity.

Version-conflict endpoints pass `expected_version` on update/delete operations for posts/comments/chat messages/events where optimistic concurrency matters.

### 3.9 Local storage

Room database:

- class: `YasnoDatabase`;
- file name: `yasno_cache.db`;
- version: `10`;
- `exportSchema = true`;
- encrypted with SQLCipher via `SupportFactory`.

Passphrase:

- provided by `DatabasePassphraseProvider`;
- generated per installation;
- stored in EncryptedSharedPreferences with Android Keystore when available;
- falls back to plain SharedPreferences with warning if encrypted storage is unavailable.

Registered entities:

- `EventCacheEntity`
- `SnoCacheEntity`
- `EventRegistrationEntity`
- `SnoMembershipEntity`
- `EventReminderEntity`
- `NotificationEntity`
- `ChatSummaryEntity`
- `ChatMessageEntity`
- `ChatAttachmentEntity`
- `ChatReadStateEntity`
- `ChatEventCursorEntity`
- `ProfileCacheEntity`
- `PublicProfileCacheEntity`
- `PostCacheEntity`
- `WallCacheEntity`
- `CommentCacheEntity`
- `CommentsPageCacheEntity`
- `UploadedImageCacheEntity`

DAO groups:

- `EventCacheDao`
- `SnoCacheDao`
- `EventRegistrationDao`
- `SnoMembershipDao`
- `EventReminderDao`
- `NotificationDao`
- `ChatDao`
- `ProfileCacheDao`
- `PublicProfileCacheDao`
- `PostCacheDao`
- `WallCacheDao`
- `CommentCacheDao`
- `UploadedImageCacheDao`

Migrations:

- `MIGRATION_3_4`
- `MIGRATION_4_5`
- `MIGRATION_5_6`
- `MIGRATION_6_7`
- `MIGRATION_7_8`
- `MIGRATION_8_9`
- `MIGRATION_9_10`

В debug дополнительно включен `fallbackToDestructiveMigration()`.

### 3.10 Preferences and settings

`PreferencesManager` использует `SharedPreferences` file `yasno_prefs` для несекретных настроек:

- onboarding completed;
- theme mode: `0 = system`, `1 = light`, `2 = dark`;
- push notifications enabled;
- email notifications enabled;
- subscribed SNO ids per user.

При `clear()` сохраняются:

- onboarding flag;
- theme mode;
- subscribed SNO ids.

Токены не хранятся в `PreferencesManager`; для них используется `EncryptedTokenStorage`.

### 3.11 Auth flow на клиенте

Auth contract находится в `AuthRepository`.

Операции:

- `login(email, password)`;
- `register(email, password, firstName, lastName, middleName)`;
- `logout()`;
- `isLoggedIn()`;
- `updateProfile(profile)`;
- `refreshCurrentUser()`;
- `changePassword(currentPassword, newPassword)`;
- `requestPasswordReset(email)`;
- `validatePasswordResetToken(token)`;
- `confirmPasswordReset(token, newPassword)`.

Состояние:

- `authState: StateFlow<AuthState>`;
- `authEvents: SharedFlow<AuthEvent>`.

События:

- `ExplicitLogout`;
- `SessionExpired`.

`AuthStateHolder` является центральным holder для auth state/events, а `RemoteAuthRepository` связывает backend API, token storage и state updates.

`EncryptedTokenStorage`:

- хранит access/refresh tokens;
- использует `EncryptedSharedPreferences` и `MasterKey`;
- при недоступности encrypted storage логирует warning и использует fallback preferences.

### 3.12 Cache strategy

Клиент использует generic cache envelope `Resource<T>`:

- `Loading`;
- `Cached(value, stale, fetchedAt)`;
- `Fresh(value, fetchedAt)`;
- `Error(throwable, cached)`.

`staleWhileRevalidate` реализует standard read flow:

1. прочитать cache;
2. если cache есть, emit `Cached`;
3. если cache нет, emit `Loading`;
4. выполнить network fetch;
5. при updated data сохранить cache и emit `Fresh`;
6. при 304/not modified обновить freshness и emit `Fresh`;
7. при ошибке emit `Error` с последним cached value, если он был;
8. cancellation не проглатывается.

Этот подход позволяет UI показывать старые данные при сетевой ошибке и не сбрасывать экран в пустое состояние.

### 3.13 Upload pipeline

Загрузка изображений построена вокруг `SmartImageUploader`.

Supported upload scopes:

- `ProfileAvatar`;
- `SnoAvatar`;
- `EventCover`;
- `PostMedia`;
- `ChatMedia`.

Pipeline:

1. `MediaAttachmentProcessor` подготавливает изображение локально: resize/compress/temp file/SHA-256.
2. `UploadCacheRepository` проверяет локальный cache `sha256 -> server URL`.
3. Если локальный cache hit найден, сеть не используется.
4. Если локального hit нет, клиент вызывает `GET /api/v1/uploads/images/{sha256}`.
5. Если сервер уже знает этот hash, клиент сохраняет server result локально.
6. Если server probe не дал hit, клиент делает multipart `POST /api/v1/uploads/images` с file part и `sha256`.
7. После upload result сохраняется в local upload cache.
8. Временный processed file удаляется в `finally`.

`UploadCachePruneWorker` раз в сутки удаляет upload cache entries старше 30 дней. WorkManager constraints: сеть не нужна, батарея не должна быть low.

### 3.14 Notifications and background work

`NotificationSyncScheduler` планирует:

- periodic work каждые 15 минут с network connected constraint;
- one-time immediate work с тем же constraint.

`NotificationSyncWorker`:

- не работает, если push notifications disabled;
- грузит session state;
- пропускает sync для anonymous user;
- запрашивает unread notifications через API;
- сохраняет уведомления в Room, сохраняя shown state;
- показывает только unread и ранее не показанные уведомления;
- на Android 13+ проверяет runtime notification permission;
- создает notification channel `yasno_system_notifications`;
- строит deep link intents:
  - `yasno://chat/{id}`;
  - `yasno://event/{id}`;
  - `yasno://sno/{id}`;
  - fallback profile.

Badges в навигации обслуживаются:

- `NotificationBadgeViewModel`;
- `ChatBadgeViewModel`.

### 3.15 Logging and diagnostics

В debug:

- `Timber.DebugTree`;
- startup log содержит versionName, versionCode, apiBase, authMode;
- OkHttp BODY logging включен.

В release:

- если `SENTRY_DSN` задан, инициализируется Sentry;
- Timber пишет в `SentryTimberTree`;
- если DSN пустой, используется `ReleaseTree`;
- manifest дополнительно отключает Sentry auto-init providers, чтобы SDK не стартовал без явной настройки.

## 4. Backend

### 4.1 Backend startup pipeline

Точка входа:

- `backend/src/main/kotlin/ru/yasno/api/Application.kt`

`Application.module()` вызывает:

1. `configureDatabaseAndMigrate()`;
2. `configureSerialization()`;
3. `configureWebSockets()`;
4. `configureSecurity()`;
5. `configureStatusPages()`;
6. `configureCors()`;
7. `configureCallLogging()`;
8. `configureCaching()`;
9. `configureRouting()`.

Порядок важен:

- БД и схема поднимаются до маршрутов.
- Security устанавливает JWT provider.
- StatusPages централизует ошибки.
- CORS/caching/logging устанавливаются до обработки запросов.
- Routing регистрирует system routes, static uploads и API v1.

### 4.2 Routing

`configureRouting()` регистрирует:

- `GET /health`;
- `GET /.well-known/assetlinks.json`;
- `staticFiles("/uploads", resolveUploadsRoot())`;
- `authRoutes()`;
- `userRoutes()`;
- `eventRoutes()`;
- `universityRoutes()`;
- `snoRoutes()`;
- `uploadRoutes()`;
- `notificationRoutes()`;
- `socialRoutes()`;
- `chatRoutes()`.

Все основные API endpoints, кроме части auth/system/static, находятся под `/api/v1`.

### 4.3 Security and JWT

Security на backend реализована в:

- `plugins/Security.kt`
- `auth/JwtConfig.kt`

`JwtConfig` читает:

- `JWT_SECRET` или config `jwt.secret`;
- `jwt.issuer`;
- `jwt.audience`;
- `jwt.realm`;
- `jwt.accessTokenExpireMs`;
- `jwt.refreshTokenExpireMs`.

Access token:

- issuer/audience из config;
- subject = userId;
- claim `type = access`;
- claim `role = <role>`;
- expires at через access token TTL.

Refresh token:

- issuer/audience из config;
- subject = userId;
- JWT ID = random UUID;
- claim `type = refresh`;
- expires at через refresh token TTL.

JWT authentication provider:

- name: `auth-jwt`;
- проверяет subject;
- проверяет audience;
- отвергает token с `type = refresh`;
- при challenge бросает `AuthenticationException`.

Extension properties:

- `JWTPrincipal.userId`;
- `JWTPrincipal.role`, default `"student"`.

### 4.4 Backend database

Database config находится в `config/DatabaseConfig.kt`.

Runtime:

- читает `DATABASE_URL`, `DATABASE_USER`, `DATABASE_PASSWORD`;
- создает `HikariDataSource`;
- подключает Exposed `Database.connect(dataSource)`;
- использует transaction isolation `TRANSACTION_REPEATABLE_READ`;
- `isAutoCommit = false`;
- maximum pool size из config `database.maxPoolSize`.

Startup schema sync:

- `SchemaUtils.createMissingTablesAndColumns(...)`;
- затем `ensureChatSchemaCompat()`;
- затем seed/repair operations:
  - `UniversityRepository.ensurePopularSeeded()`;
  - `EventResponsibilityRepository.ensurePrimaryResponsibilities()`.

`ensureChatSchemaCompat()`:

- добавляет в `chats` колонки `type`, `direct_user_a_id`, `direct_user_b_id`, если их нет;
- снимает NOT NULL с `chats.sno_id`;
- нормализует пустой/null `type` в `SNO`;
- создает unique index на direct pair;
- создает index на `type, updated_at`.

### 4.5 Backend database tables

Exposed tables определены в `model/Tables.kt`.

Auth/users:

- `Users`
  - id, email, password hash, ФИО, role, university, profile description, image, social links, active flag, timestamps.
- `RefreshTokens`
  - user, token, expires at.
- `PasswordResetTokens`
  - user, token hash, expiration, consumed timestamp, request ip/user-agent.

Directories and SNO:

- `Universities`
  - id, name, city, status.
- `Snos`
  - full name, description, university, head, profile image, social links, pinned post, timestamps.
- `SnoMembers`
  - sno, user, position, status, created at.
- `SnoSubscriptions`
  - sno, user, created at.

Events:

- `Events`
  - title, description, start/end date time, location/online link, organizer, SNO, category, tags, type/status/approval, archive flag, registration deadline, banner, max participants, version, responsibilities version, visibility, moderation/delete fields, timestamps.
- `EventApplications`
  - user, event, status.
- `EventResponsibilities`
  - event, SNO, user, contribution order.
- `EventResponsibilityInvites`
  - event, SNO, inviter, invitee, status, message, timestamps.

Notifications:

- `Notifications`
  - user, type, title, body, payload, read state, target type/id, actor, dedupe key, created at.

Social:

- `Posts`
  - author, optional SNO, body, attached event, repost source, visibility, hidden/deleted metadata, version, pinned timestamp, timestamps.
- `PostMedia`
  - post, URL, MIME type, SHA-256, size, dimensions, sort order.
- `PostReactions`
  - post, user, type.
- `PostComments`
  - post, author, body, visibility, version, timestamps.
- `PostCommentReactions`
  - comment, user, type.
- `FeedItems`
  - recipient, source, item/target, actor, SNO/event/post links, summary, payload, visibility, rank time, dedupe key.
- `ActivityEntries`
  - scope type/id, actor, type, target, visibility, payload, created at.
- `AuditEntries`
  - actor, action, target, before/after JSON, metadata.

Chats:

- `Chats`
  - id, type, optional SNO, direct pair, title, timestamps.
- `ChatMessages`
  - chat, author, body, clientMessageId, version, visibility/delete fields, timestamps.
- `ChatMessageAttachments`
  - message, URL, MIME type, dimensions, sort order.
- `ChatReadStates`
  - chat/user composite key, last read message/time.
- `ChatEvents`
  - chat, type, actor, optional message, payload, created at.

Moderation/uploads:

- `ModerationCases`
  - target, scope, status, reason, creator, version, timestamps.
- `ModerationActions`
  - case, actor, action type, reason, comment.
- `UploadedImages`
  - SHA-256, URL, MIME type, size, dimensions, creator, created/last used timestamps.

### 4.6 Backend API groups

Auth routes under `/api/v1/auth`:

- `POST /login`
- `POST /register`
- `POST /google`
- `POST /refresh`
- authenticated `POST /password/change`
- `POST /password/reset`
- `GET /password/reset/validate`
- `POST /password/reset/confirm`
- authenticated `POST /logout`

User routes under `/api/v1/users`:

- `GET /me`
- `GET /me/events`
- `GET /search`
- `GET /{id}/public`
- `GET /{id}`
- `PUT /{id}`
- `PUT /{id}/avatar`
- `DELETE /{id}/avatar`
- `GET /me/applications`
- `GET /me/memberships`
- `GET /me/sno-subscriptions`

Event routes under `/api/v1`:

- `GET /events`
- `GET /events/{id}`
- `POST /events`
- `PUT /events/{id}`
- `DELETE /events/{id}`
- `POST /events/{eventId}/applications`
- `GET /events/{eventId}/applications`
- `DELETE /events/{eventId}/applications/me`
- `PUT /applications/{id}/status`
- `GET /events/{eventId}/responsibles`
- `GET /events/{eventId}/responsible-candidates`
- `POST /events/{eventId}/responsibility-invites`
- `POST /events/{eventId}/responsibility-invites/{inviteId}/accept`
- `POST /events/{eventId}/responsibility-invites/{inviteId}/decline`
- `POST /events/{eventId}/responsibles/reorder`

SNO routes under `/api/v1/sno`:

- `GET /`
- `POST /`
- `GET /{id}`
- `PUT /{id}`
- `POST /{id}/subscription`
- `DELETE /{id}/subscription`
- `GET /{id}/subscribers`
- `GET /{id}/members`
- `GET /{id}/upcoming-events`
- `GET /{id}/cabinet/summary`
- `GET /{id}/audit`
- `GET /check`
- `GET /{id}/memberships`
- `POST /{id}/membership`
- `DELETE /{id}/membership`
- `PUT /membership/{id}/status`
- `PUT /membership/{id}/role`
- `DELETE /membership/{id}`
- `PUT /{snoId}/members/{userId}/status`
- `PUT /{snoId}/members/{userId}/role`
- `DELETE /{snoId}/members/{userId}`
- `PUT /{snoId}/owner`
- `POST /{id}/transfer-ownership`

Social routes under `/api/v1`:

- `GET /feed`
- `GET /users/{id}/posts`
- `GET /users/{id}/wall`
- `POST /users/me/posts`
- `GET /sno/{id}/posts`
- `GET /sno/{id}/wall`
- `POST /sno/{id}/posts`
- `GET /posts/{id}`
- `POST /posts/{id}/reaction`
- `DELETE /posts/{id}/reaction`
- `GET /posts/{id}/reactions`
- `GET /posts/{id}/comments`
- `GET /posts/{id}/activity`
- `POST /posts/{id}/comments`
- `POST /comments/{commentId}/reaction`
- `DELETE /posts/{postId}/comments/{commentId}`
- `POST /posts/{id}/reposts`
- `PUT /posts/{id}`
- `DELETE /posts/{id}`
- `PUT /sno/{snoId}/posts/{postId}/pin`
- `DELETE /sno/{snoId}/posts/{postId}/pin`
- `PUT /posts/{postId}/comments/{commentId}`
- `POST /posts/{id}/hide`
- `POST /posts/{id}/restore`
- `POST /events/{id}/hide-from-wall`
- `POST /events/{id}/restore-to-wall`
- `GET /events/{id}/activity`
- `GET /{scopeType}/{scopeId}/activity`
- `POST /moderation/reports/{targetType}/{targetId}`
- `GET /moderation/cases`
- `GET /moderation/cases/{id}`
- `POST /moderation/cases/{id}/hide`
- `POST /moderation/cases/{id}/restore`
- `POST /moderation/cases/{id}/close-no-action`

Chat routes under `/api/v1/chats`:

- `GET /unread-count`
- `GET /events`
- `webSocket /ws`
- `POST /direct`
- `GET /{id}/messages`
- `GET /{id}/read-state`
- `POST /{id}/messages`
- `PUT /{chatId}/messages/{messageId}`
- `DELETE /{chatId}/messages/{messageId}`
- `PUT /{id}/read`

Notification routes under `/api/v1/notifications`:

- `GET /`
- `GET /unread-count`
- `PUT /{id}/read`
- `PUT /read-all`
- `DELETE /{id}`
- `DELETE /`

Upload routes under `/api/v1/uploads`:

- `GET /images/{sha256}`
- `POST /images`

University routes under `/api/v1/universities`:

- list/create endpoints implemented in `UniversityRoutes.kt`, protected by `auth-jwt`.

System/static:

- `GET /health`
- `GET /.well-known/assetlinks.json`
- `GET /uploads/...` static files.

### 4.7 Backend repositories and services

Backend repository layer расположен в `backend/src/main/kotlin/ru/yasno/api/repository`.

Основные repositories:

- `UserRepository`
- `RefreshTokenRepository`
- `PasswordResetTokenRepository`
- `UniversityRepository`
- `SnoRepository`
- `ApplicationRepository`
- `EventRepository`
- `EventResponsibilityRepository`
- `NotificationRepository`
- `PostRepository`
- `FeedRepository`
- `WallRepository`
- `ActivityRepository`
- `AuditRepository`
- `ModerationRepository`
- `ChatRepository`
- `UploadedImageRepository`

Сервисы:

- `PasswordResetService`
- `EmailService`

Важные правила на сервере:

- большинство routes работают внутри `authenticate("auth-jwt")`;
- routes получают `userId` из JWT principal;
- repository методы проверяют права видимости/редактирования/модерации;
- для редактируемых сущностей используется `version`/`expectedVersion`;
- moderation actions и activity/audit entries пишутся рядом с бизнес-операциями;
- uploads дедуплицируются по SHA-256.

### 4.8 Error handling на backend

Централизованная обработка ошибок находится в `plugins/StatusPages.kt`.

Маппинг:

- `IllegalArgumentException` -> HTTP 400;
- malformed request body / JSON / missing fields -> HTTP 400;
- `AuthenticationException` -> HTTP 401;
- `AuthorizationException` -> HTTP 403;
- `NotFoundException` -> HTTP 404;
- `ConflictException` -> HTTP 409;
- `VersionConflictException` -> HTTP 409 with `ConflictResponse`;
- `GoneException` -> HTTP 410;
- unexpected `Throwable` -> HTTP 500.

Обычный error body:

- `ErrorResponse(error: String)`

Version conflict body:

- `ConflictResponse`
  - `entityType`
  - `entityId`
  - `expectedVersion`
  - `actualVersion`
  - `serverUpdatedAt`
  - `serverUpdatedBy`
  - `conflictingFields`
  - `message`

На Android readable mapping реализован в `RepositoryErrors.kt`:

- 400 -> `Некорректный запрос` или backend message;
- 401 -> `Требуется повторная авторизация`;
- 403 -> `Недостаточно прав`;
- 404 -> `Данные не найдены`;
- 409 -> `Конфликт данных`;
- other -> `Ошибка сервера (<code>)`;
- `IOException` -> `Не удалось связаться с сервером`.

### 4.9 Backend caching and ETag

`plugins/CachingPlugin.kt` устанавливает `ConditionalHeaders` и предоставляет helper `respondWithCache`.

`respondWithCache`:

- вычисляет weak ETag через SHA-1 от стабильного seed;
- читает incoming `If-None-Match`;
- выставляет `Cache-Control: private, max-age=<ttl>`;
- если ETag совпал, отвечает `304 Not Modified`;
- иначе выставляет ETag и отвечает body.

TTL constants:

- `FEED_S = 30`
- `WALL_S = 30`
- `PROFILE_S = 5 * 60`
- `SNO_DETAIL_S = 5 * 60`
- `SNO_LIST_S = 5 * 60`
- `EVENT_S = 60`
- `EVENT_CATALOG_S = 60`
- `UNIVERSITY_S = 60 * 60`
- `COMMENTS_S = 30`

Этот механизм согласуется с клиентским `staleWhileRevalidate` и `Resource`.

### 4.10 Backend CORS and app links

`configureCors()`:

- разрешает GET/POST/PUT/DELETE/OPTIONS;
- разрешает headers `Authorization` и `Content-Type`;
- включает credentials;
- если `CORS_ALLOWED_HOSTS` пустой, разрешает `localhost:3000` и `127.0.0.1:3000`;
- иначе разрешает перечисленные hosts для `http` и `https`.

`/.well-known/assetlinks.json` строится динамически:

- release package/fingerprints из env/config;
- debug package/fingerprints из env/config;
- пустые fingerprint списки не добавляются.

### 4.11 Upload/static behavior на backend

Upload routes:

- защищены JWT;
- принимают multipart image upload;
- вычисляют/проверяют SHA-256;
- определяют MIME/расширение;
- читают dimensions;
- ограничивают размер и dimensions через runtime config/env;
- сохраняют files под uploads root;
- возвращают public file URL;
- поддерживают probe by SHA-256;
- используют `UploadedImageRepository` для server-side dedup table.

Static serving:

- `staticFiles("/uploads", resolveUploadsRoot())`;
- клиентские upload references могут храниться как `/uploads/...`, а Android превращает их в display URL через `ServerAssetUrlResolver`.

### 4.12 Chat realtime model

Backend chat поддерживает два механизма:

- polling/cursor API: `GET /api/v1/chats/events`;
- WebSocket: `/api/v1/chats/ws`.

`ChatWebSocketSessions` управляет active sessions. `ChatRepository` пишет `ChatEvents` при изменениях сообщений/read state. Android `ChatRepositoryImpl` и `ChatRealtimeClient` используют эти события для обновления UI.

## 5. Client-server contract

### 5.1 Общий контракт

Android и backend используют совпадающие группы DTO:

- Android DTO: `app/src/main/java/ru/yasno/app/data/remote/YasnoApi.kt`.
- Backend DTO: `backend/src/main/kotlin/ru/yasno/api/model/Dto.kt`.

Android repository implementations превращают DTO в domain models через mapper-функции. Backend repositories превращают database rows в DTO.

### 5.2 Auth contract

Android:

- `LoginRequest`, `RegisterRequest`, `RefreshTokenRequest`;
- `AuthResponse`, `TokenResponse`, `UserResponse`;
- `RemoteAuthRepository`;
- `EncryptedTokenStorage`;
- `AuthHeaderInterceptor`;
- `TokenRefreshAuthenticator`.

Backend:

- `AuthRoutes`;
- `JwtConfig`;
- `RefreshTokenRepository`;
- `UserRepository`;
- `PasswordResetService`;
- `PasswordResetTokenRepository`.

Основной flow:

1. Клиент вызывает login/register.
2. Сервер возвращает access token, refresh token и пользователя.
3. Клиент сохраняет tokens.
4. Для auth-required endpoints interceptor добавляет Bearer token.
5. При 401 authenticator пытается refresh.
6. Если refresh успешен, исходный запрос повторяется с новым access token.
7. Если refresh невозможен/отклонен, клиент очищает session и отправляет пользователя на login.

### 5.3 DTO and mapper boundaries

В Android:

- DTO не должны протекать в UI.
- Domain repository возвращают `Result<DomainModel>` или `Result<List<DomainModel>>`.
- UI/ViewModel работают с domain models и screen state.
- Mapper tests находятся в `app/src/test/java/ru/yasno/app/data/remote`.

В backend:

- routes принимают request DTO через `call.receive<T>()`;
- repository layer выполняет business/data checks;
- routes отвечают DTO;
- `StatusPages` преобразует исключения в API error responses.

### 5.4 Pagination

Используются две схемы:

- page/size:
  - прежде всего event catalog через `PaginatedResponse<T>`.
- cursor/limit:
  - feed;
  - wall;
  - comments;
  - notifications;
  - chat messages/events;
  - activity/audit;
  - moderation lists.

Cursor page содержит:

- `items`;
- `nextCursor`;
- `hasMore`.

### 5.5 Conflict handling

Для сущностей с optimistic concurrency используются versions:

- events: `version`, `responsibilitiesVersion`;
- posts: `version`;
- comments: `version`;
- chat messages: `version`;
- moderation cases: `version`.

При несовпадении expected/current version backend возвращает HTTP 409 и `ConflictResponse`. Android имеет `ConflictMappers.kt` и domain model `VersionConflict` для обработки таких ситуаций.

### 5.6 Upload references

Backend может возвращать upload URL. Android нормализует:

- для отображения: `/uploads/...` -> `<api origin>/uploads/...`;
- для отправки обратно: absolute upload URL -> `/uploads/...`.

Это защищает от привязки сохраненных данных к конкретному host/tunnel, если ресурс является server-owned upload.

## 6. Основные data flows

### 6.1 Startup flow

1. Android запускает `YasnoApp`.
2. Hilt создает application graph.
3. WorkManager получает `HiltWorkerFactory`.
4. Timber/Sentry настраиваются по build type и DSN.
5. Планируются background workers.
6. `MainActivity` запрашивает notification permission при необходимости.
7. `MainActivity` читает theme mode и открывает `YasnoNavHost`.
8. `LaunchViewModel` определяет стартовый route.
9. `YasnoNavHost` строит Compose NavHost и bottom/rail navigation.

### 6.2 Onboarding/auth launch

`PreferencesManager.isOnboardingCompleted` определяет, нужно ли показывать onboarding. Auth state/token presence определяет переход на login или home. При session expiration `AuthEvent.SessionExpired` приводит к очистке nav stack и переходу на login.

### 6.3 Login/register

1. UI auth screen собирает form state.
2. ViewModel валидирует форму и вызывает `AuthRepository`.
3. `RemoteAuthRepository` вызывает `YasnoApi`.
4. Backend `AuthRoutes` проверяет credentials/register data.
5. Backend генерирует access/refresh tokens.
6. Клиент сохраняет tokens, обновляет `AuthState`.
7. NavHost переходит на `home`.

### 6.4 Password reset

1. Forgot password screen вызывает `requestPasswordReset(email)`.
2. Backend создает reset token record и отправляет email через `EmailService`.
3. Deep link `reset-password?token={token}` открывает `ResetPasswordConfirmScreen`.
4. ViewModel валидирует token через backend.
5. Пользователь задает новый пароль.
6. Backend подтверждает token, меняет пароль, помечает token consumed.
7. UI предлагает открыть login.

### 6.5 Home feed

1. `HomeViewModel` вызывает `LoadHomeFeedUseCase`.
2. Use case параллельно/последовательно получает events и social feed.
3. `FilterHomeFeedUseCase` применяет search/category/format/location/tags.
4. UI отображает featured/recommended/nearby/filtered sections и social feed.
5. Пагинация social feed использует cursor.

### 6.6 Event catalog/detail/create/edit

Catalog:

1. `EventCatalogViewModel` вызывает repository/use case для загрузки events.
2. API `GET /api/v1/events` принимает фильтры `status`, `category`, `is_online`, `sno_id`, `q`, `page`, `size`.
3. UI отображает список и states loading/error/empty.

Detail:

1. `EventDetailViewModel` получает `eventId` из route.
2. `LoadEventDetailUseCase` получает event, related SNO, registration/reminder state.
3. UI позволяет register/cancel, toggle reminder, manage responsible users, report/hide/restore/delete в зависимости от прав.

Create/edit:

1. `CreateEventViewModel` хранит форму в `CreateEventUiState`.
2. `CreateEventUseCase` или `UpdateEventUseCase` валидирует title/date/time/location/online link.
3. Banner image загружается через event image uploader.
4. Repository вызывает `POST /events` или `PUT /events/{id}`.
5. Navigation возвращает пользователя на previous screen/detail с result message.

### 6.7 SNO flows

SNO list:

1. `SnoListViewModel` грузит список через `SnoRepository.getSnoList`.
2. `FilterSnoListUseCase` применяет локальные фильтры.
3. UI открывает detail или create flow.

SNO detail:

1. `SnoDetailViewModel` вызывает `LoadSnoDetailUseCase`.
2. Use case получает SNO, relation snapshot, relation state, upcoming events.
3. Пользователь может join/leave/subscribe/unsubscribe.
4. Для участников/админов доступны chat/cabinet/management сценарии.

Create SNO:

1. `CreateSnoViewModel` хранит form state.
2. `CheckSnoNameAvailabilityUseCase` проверяет имя.
3. `CreateSnoUseCase` валидирует название и university id.
4. Repository вызывает backend create SNO.
5. Navigation открывает созданную SNO detail.

Management:

1. `SnoMembersManagementViewModel` загружает membership roster.
2. Доступны approve/reject/status changes, role changes, removal, transfer ownership.
3. Backend защищает операции проверками роли/владельца.

Cabinet/audit:

1. `SnoCabinetViewModel` загружает summary.
2. Summary включает counts, latest posts, upcoming events.
3. Audit использует cursor pages.

### 6.8 Social feed/wall/post flows

Feed/wall:

1. `SocialRepository` получает `CursorPage<FeedItem>` или `CursorPage<WallItem>`.
2. Backend собирает feed/wall из posts, events, activity.
3. UI отображает cards через shared social/post components.

Create post:

1. `CreatePostViewModel` хранит draft text/media/attached event/target.
2. Media обрабатывается и загружается через upload pipeline.
3. Для личного поста вызывается `POST /users/me/posts`.
4. Для SNO поста вызывается `POST /sno/{id}/posts`.
5. UI получает navigation event после успешной публикации.

Post detail:

1. `PostDetailViewModel` грузит post и comments.
2. Поддерживаются reactions, comments, edit/delete, report, repost, focus comments.
3. Versioned update/delete используют expected version.

Moderation:

1. Пользователь отправляет report через `POST /moderation/reports/{targetType}/{targetId}`.
2. Backend создает/обновляет moderation case.
3. Moderation screen/case может hide/restore/close-no-action.

### 6.9 Chat flows

Messages screen:

1. `MessagesViewModel` грузит chats.
2. Если route содержит `peerUserId`, ViewModel стартует direct chat через `StartDirectChatUseCase`.
3. Если чатов нет, UI показывает empty state.
4. Если найден один targeted chat, UI может emit effect открыть chat.

Chat screen:

1. `ChatViewModel` грузит сообщения по `chatId`.
2. `SendChatMessageUseCase` валидирует, что body или attachments не пустые.
3. Local image URIs проходят upload pipeline.
4. `ChatRepository.sendMessage` вызывает backend.
5. Read state обновляется через `markRead`.
6. Events поступают через polling/WebSocket abstraction.
7. Edit/delete/report используют version и backend permission checks.

### 6.10 Notifications flows

1. `NotificationBadgeViewModel` периодически/по навигации обновляет unread count.
2. `NotificationsViewModel` грузит cursor page уведомлений.
3. UI может переключать all/unread filter.
4. Mark-read удаляет item из unread filter.
5. Delete удаляет item из текущего списка.
6. Notification click route определяется по `targetType`:
   - `EVENT` -> event detail;
   - `POST` -> post detail;
   - `CHAT` -> chat;
   - `SNO` -> SNO detail;
   - `USER` -> public profile;
   - `MODERATION_CASE` -> moderation case.

### 6.11 Profile/public profile flows

Profile:

1. `ProfileViewModel` грузит current auth user и profile data.
2. `LoadProfileDataUseCase` получает my events, all/fallback events, SNO memberships/subscriptions, responsibility invites.
3. UI отображает profile, events, SNO, posts, notifications entry.

Edit profile:

1. `EditProfileViewModel` читает current user.
2. Форма сохраняет description/avatar.
3. `UpdateProfileUseCase` вызывает `AuthRepository.updateProfile`.
4. UI возвращается с result message.

Public profile:

1. `PublicProfileViewModel` получает user id из route.
2. Загружает публичный профиль, wall/posts, relation actions.
3. Может открыть direct message flow.

## 7. Тестирование и качество

### 7.1 Android tests

Unit tests расположены в `app/src/test/java/ru/yasno/app`.

Группы:

- Auth:
  - `FormValidatorsTest`
  - `LoginViewModelTest`
  - `RemoteAuthRepositoryContractTest`
  - `ResetPasswordConfirmViewModelTest`

- Navigation:
  - `RoutesTest`

- Data/remote/local:
  - `ApiMappersContractTest`
  - `AuthTransportContractTest`
  - `ChatMappersTest`
  - `ServerAssetUrlResolverTest`
  - `SnoCacheMapperTest`
  - `MediaAttachmentProcessorTest`
  - `FeatureRepositoriesContractTest`

- Domain:
  - `LoadUseCasesContractTest`
  - `SnoRelationStateTest`

- ViewModel tests:
  - `ActivityHistoryViewModelTest`
  - `CreateEventViewModelTest`
  - `EventCatalogViewModelTest`
  - `EventDetailViewModelTest`
  - `HomeViewModelTest`
  - `ChatViewModelTest`
  - `MessagesViewModelTest`
  - `NotificationsViewModelTest`
  - `EditProfileViewModelTest`
  - `ProfileViewModelTest`
  - `SettingsViewModelTest`
  - `SnoDetailViewModelTest`
  - `CreatePostViewModelTest`
  - `PostDetailViewModelTest`

Test utilities:

- `MainDispatcherRule`
- `TestApiFactory`
- `TestAwait`
- `TestFixtures`
- `TestRoomFactory`
- `TestTokenStorage`
- fake repositories.

Instrumented test:

- `app/src/androidTest/java/ru/yasno/app/AppLaunchSmokeTest.kt`

Recommended commands:

```powershell
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:connectedDebugAndroidTest
```

`connectedDebugAndroidTest` требует подключенное устройство или emulator.

### 7.2 Backend tests

Backend tests расположены в `backend/src/test/kotlin/ru/yasno/api`.

Группы:

- Model:
  - `EventCategoryTest`
  - `RedesignContractsTest`

- Plugins:
  - `StatusPagesTest`

- Repository/business rules:
  - `ChatMessageValidationTest`
  - `PostDraftValidationTest`
  - `PublicContentFiltersTest`
  - `SnoMembershipRulesTest`

- Routes:
  - `ChatRoutesTest`
  - `NotificationRoutesTest`
  - `PasswordResetRoutesTest`
  - `SnoRoutesTest`
  - `SocialRoutesTest`
  - `SystemRoutesTest`
  - `UniversityRoutesTest`

- Services:
  - `PasswordResetServiceTest`

Recommended command:

```powershell
cd backend
.\gradlew.bat test
```

### 7.3 Static checks and quality plugins

Корневой build подключает:

- Detekt;
- Ktlint.

Оба применяются ко всем subprojects корневого Android build. Конфигурация detekt указывается через `ci/detekt.yml`. Ktlint настроен для Android style и выводит результат в консоль.

### 7.4 Что проверять после изменений

Для документационного изменения:

- проверить, что добавлен только `PROJECT_TECHNICAL_DOCUMENTATION.md`;
- проверить, что production code, API, schema, resources и tests не изменены;
- проверить, что документ не ссылается на существующие документационные файлы как источник;
- при необходимости выполнить spell/format review документа вручную.

Для изменений в коде:

- ViewModel behavior -> соответствующий `*ViewModelTest`;
- DTO/mapper contract -> `ApiMappersContractTest`, `ChatMappersTest`, `AuthTransportContractTest`;
- Room/cache -> mapper/DAO/database tests, migration checks;
- routes/backend behavior -> соответствующие route tests;
- business rules -> repository/domain tests;
- navigation/deep links -> `RoutesTest` и smoke tests;
- auth/session -> auth repository and viewmodel tests.

## 8. Архитектурные правила сопровождения

Проект фактически следует MVVM с разделением:

- UI layer:
  - Compose screens;
  - отображение `UiState`;
  - отправка пользовательских событий во ViewModel;
  - navigation callbacks.

- ViewModel layer:
  - state holder для экрана;
  - запуск coroutines через `viewModelScope`;
  - вызов use cases/repositories;
  - преобразование результата в `UiState`/`UiEffect`.

- Domain layer:
  - repository interfaces;
  - use cases;
  - domain models;
  - validation/business rules, если они независимы от Android framework.

- Data layer:
  - Retrofit API;
  - DTO;
  - mappers;
  - repository implementations;
  - Room cache;
  - upload/cache helpers;
  - shared session state.

При добавлении новой функции стоит сохранять текущий стиль:

- не передавать DTO в UI;
- не делать network/database calls из composable;
- выражать постоянное состояние через `UiState`/`StateFlow`;
- одноразовые события держать отдельно через `SharedFlow`/`Channel` по стилю соседнего экрана;
- использовать Hilt bindings, а не service locator;
- обновлять API DTO, mappers, domain model, repository implementation и tests вместе;
- не добавлять зависимости без необходимости;
- не менять routes/contract молча;
- при backend changes синхронизировать Android `YasnoApi` и backend DTO/routes.

## 9. Быстрая карта файлов

Android:

- `app/build.gradle.kts`: Android build, build types, dependencies, BuildConfig.
- `app/src/main/AndroidManifest.xml`: permissions, app/activity, deep links, WorkManager/Sentry config.
- `app/src/main/java/ru/yasno/app/YasnoApp.kt`: application init, WorkManager, Coil, logging.
- `app/src/main/java/ru/yasno/app/MainActivity.kt`: theme, notification permission, NavHost launch.
- `app/src/main/java/ru/yasno/app/ui/navigation/Routes.kt`: routes and deep links.
- `app/src/main/java/ru/yasno/app/ui/navigation/YasnoNavHost.kt`: Compose navigation graph.
- `app/src/main/java/ru/yasno/app/auth`: auth repository, token storage, auth viewmodels.
- `app/src/main/java/ru/yasno/app/domain`: use cases, repository contracts, domain models.
- `app/src/main/java/ru/yasno/app/data/remote`: Retrofit, DTO, auth network helpers, mappers.
- `app/src/main/java/ru/yasno/app/data/local`: Room entities/DAO/database/migrations/preferences.
- `app/src/main/java/ru/yasno/app/data/di`: repository bindings.
- `app/src/main/java/ru/yasno/app/data/cache`: cache envelope and workers.
- `app/src/main/java/ru/yasno/app/data/upload`: image upload dedup pipeline.
- `app/src/main/java/ru/yasno/app/notifications`: notification sync.

Backend:

- `backend/build.gradle.kts`: backend build and dependencies.
- `backend/src/main/kotlin/ru/yasno/api/Application.kt`: Ktor module startup.
- `backend/src/main/kotlin/ru/yasno/api/plugins`: routing, security, serialization, status pages, CORS, caching, websockets, logging.
- `backend/src/main/kotlin/ru/yasno/api/routes`: API route groups.
- `backend/src/main/kotlin/ru/yasno/api/model/Dto.kt`: API DTO.
- `backend/src/main/kotlin/ru/yasno/api/model/Tables.kt`: Exposed schema.
- `backend/src/main/kotlin/ru/yasno/api/repository`: database/business repositories.
- `backend/src/main/kotlin/ru/yasno/api/service`: password reset/email services.
- `backend/src/main/kotlin/ru/yasno/api/auth/JwtConfig.kt`: JWT token generation/verification.
- `backend/src/main/kotlin/ru/yasno/api/config/DatabaseConfig.kt`: Hikari/Exposed startup schema.

## 10. Ограничения документа

Этот документ является техническим описанием текущего состояния кода. Он не является:

- продуктовой спецификацией;
- гарантией, что все маршруты используются UI;
- API reference с полным описанием каждого поля DTO;
- инструкцией деплоя production-инфраструктуры;
- заменой тестов.

Если код меняется, этот документ нужно обновлять вместе с изменениями в:

- Gradle/build settings;
- navigation routes/deep links;
- API routes/DTO;
- domain models/use cases;
- repository contracts/implementations;
- Room entities/migrations;
- backend schema/repositories;
- auth/security/session behavior;
- background workers;
- test commands and test coverage.
