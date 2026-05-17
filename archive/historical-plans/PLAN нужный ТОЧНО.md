# Профили, ЛК СНО, стена и кэш

## Summary
- Делаем полный срез: Android UI/MVVM, backend-контракты, Room-кэш, медиа-загрузка, миграции и тесты.
- Публичная страница СНО: шапка, CTA, витрина ближайших approved-мероприятий, закрепленный пост, затем полноценная стена.
- ЛК СНО отдельным экраном с вкладками: обзор, стена, мероприятия, участники, настройки.
- ЛК пользователя остается профилем-хабом: шапка, модули, личная стена, preview событий/СНО, настройки отдельно.
- Кэш: Room stale-while-revalidate для основных экранов; мутации требуют сеть.

## Key Changes
- Backend:
  - Добавить `PUT /api/v1/sno/{id}` для редактирования `description`, `profile_image_url`, `social_links`; доступ через `canManageSnoContent`.
  - Расширить посты: редактирование текста, медиа и `attached_event_id` через `expected_version`; сохранить проверку, что пост содержит текст, медиа или мероприятие.
  - Добавить закреп одного поста СНО: `PUT /api/v1/sno/{snoId}/posts/{postId}/pin` и `DELETE /api/v1/sno/{snoId}/posts/{postId}/pin`.
  - Расширить `PostDto`: `is_pinned`, `pinned_at`, `comments_preview`, медиа-метаданные `sha256`, `size_bytes`, `width`, `height`.
  - Добавить таблицу `uploaded_images`: `url`, `sha256`, `mime_type`, `size_bytes`, `width`, `height`, `created_by`, `created_at`, `last_used_at`; upload возвращает существующий URL при совпадении hash.
  - Поднять лимиты upload до `10 MB`, `2560px`, до `10` изображений в посте.

- Android data/cache:
  - Room `9 -> 10`: добавить кэш профилей, social wall/feed/post snapshots, upload hash cache и metadata/cursor для stale-while-revalidate.
  - `SocialRepositoryImpl`, profile/SNO/events/chat repositories привести к единому правилу: показать свежий кэш, при сети обновить, при ошибке вернуть stale cache с понятным error state.
  - `MediaAttachmentProcessor` обновить до `10MB/2560px`, считать SHA-256, размер и dimensions после обработки.
  - `EventImageUploader`/post/chat upload передают metadata в multipart и используют local upload cache, чтобы не грузить повторно тот же processed файл.
  - Увеличить Coil/image cache под новые лимиты и оставить LRU-очистку.

- Android UI/MVVM:
  - Добавить `Routes.SNO_CABINET = "sno/{snoId}/cabinet"` и `Routes.EDIT_POST = "post/{postId}/edit"`.
  - `SnoDetailScreen`: публичная витрина без inline-админки, кнопка “ЛК СНО” только для owner/admin, chat CTA только approved member/admin/owner.
  - Новый `SnoCabinetScreen/ViewModel`: вкладки overview, wall, events, members, settings; использовать существующие use cases и не смешивать бизнес-логику в Compose.
  - `CreatePostScreen` выделить в общий composer; добавить `EditPostScreen/ViewModel` для текста, изображений и прикрепленного мероприятия.
  - `SocialPostCard`: показать avatar автора, media grid, attached event block, pinned marker, comments preview и переход в detail.
  - Own/Public profile: profile-hub + стена; публичный профиль без email и служебных данных.

## Permissions And Behavior
- Owner: полный контроль, включая transfer ownership.
- Admin: управление контентом, мероприятиями, заявками/участниками и настройками карточки СНО; не может понижать владельца или передавать владение.
- Member: просмотр, участие, чат при approved membership, реакции/комментарии по доступу.
- Публичный профиль пользователя: avatar/about/университет, публичные посты и события, без email.
- Витрина мероприятий СНО: ближайшие видимые approved мероприятия, без ручного закрепления мероприятий в этом срезе.
- Offline: чтение работает из Room cache; создание/редактирование/удаление/закрепление требуют сервер.

## Test Plan
- Backend: `SocialRoutesTest` для edit media/event, pin/unpin, pinned ordering, comments preview; `UploadRoutesTest` для 10MB limit, SHA-256, dedupe; `SnoRoutesTest` для limited update и role gates.
- Android unit: `RoutesTest`, mapper contract tests, `MediaAttachmentProcessorTest`, upload cache tests, Room migration `9 -> 10`.
- Repository tests: social/profile/SNO stale-while-revalidate, cache fallback, post update cache invalidation.
- ViewModel tests: `SnoCabinetViewModelTest`, обновленные `SnoDetailViewModelTest`, `ProfileViewModelTest`, `CreatePostViewModelTest`, новый `EditPostViewModelTest`.
- Commands: `.\gradlew.bat :app:testDebugUnitTest --no-daemon` и `.\gradlew.bat :backend:test --no-daemon`.

## Assumptions
- Новые backend-зависимости не добавляем: сервер валидирует размер/mime/hash и хранит metadata, но не генерирует thumbnails/variants.
- GIF не сжимаем, только проверяем лимит `10 MB`.
- Поиск не превращаем в offline search index; он использует сеть и уже загруженные локальные данные как fallback.
- Старые клиенты сохраняют совместимость: `image_url` и старые поля DTO остаются.
