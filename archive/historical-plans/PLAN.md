# Детальный full-stack план редизайна ЯСНО по `plan_design.docx`

## 1. Цель и продуктовая рамка

Редизайн должен превратить приложение из event-centric каталога с публичной служебной активностью в социально-событийное приложение для СНО:

- root navigation: `Лента / Сообщения / СНО / Профиль`;
- `Мероприятия` становятся secondary screen, а не главным tab;
- публичные поверхности показывают только пользовательский контент: посты, события, профили, стены;
- служебные сущности: audit/activity/moderation/settings не отображаются в публичной ленте и профиле;
- дизайн следует принципу VK 2019: меньше тяжёлых шапок, меньше постоянных фильтров, больше модульных блоков и быстрых действий;
- реализация full-stack: Android Compose, Ktor backend, DTO, repository, mapper’ы, state models, tests.

Текущая архитектура сохраняется: single-module Android `:app`, MVVM, Hilt, Retrofit/Moshi, Room/cache, Ktor backend с Exposed `SchemaUtils.createMissingTablesAndColumns`.

## 2. Сущности и контракты данных

### User

Назначение: участник приложения, автор постов, организатор/ответственный событий, участник СНО.

Backend fields:

- `id`
- `email`
- `firstName`
- `lastName`
- `middleName`
- `role`
- `universityId`
- `profileDescription`
- `profileImageUrl`
- `socialLinks`
- `isActive`
- timestamps

Android/domain:

- `AuthUser.avatarUri` продолжает хранить URL аватара.
- `UserProfile.avatarUrl` используется в public profile.
- DTO не передавать в UI; обновить `UserResponse.toAuthUser()` и `PublicUserProfileResponse.toUserProfile()`.

Новая логика:

- `UpdateUserRequest` получает `profile_image_url`.
- Смена аватара: `photo picker -> preview/crop 1:1 -> upload image -> update user(profile_image_url) -> refresh auth state`.
- Если upload прошёл, но update profile упал, UI показывает retry update, не теряя uploaded URL в draft state.

### University

Назначение: канонический справочник вузов.

Backend уже есть:

- `GET /api/v1/universities?q=`
- `POST /api/v1/universities`
- idempotent create by normalized name.

Android logic:

- Create SNO использует searchable selector.
- Default mode: выбор существующего университета.
- Manual mode доступен только через `Другой университет`.
- Cancel manual mode очищает manual input и возвращает selector в idle/search.
- Dedupe: перед `POST /universities` локально искать normalized match; backend остаётся последней защитой.

Selector states:

- `Idle`
- `Searching(query)`
- `MatchesFound(items)`
- `NoMatch(query)`
- `SelectedExisting(university)`
- `ManualMode(value)`
- `ManualValidationError(value, message)`
- `ManualConfirmed(university)`

### SNO

Назначение: сообщество, владелец событий, публикаций, чата и участников.

Backend fields already exist:

- `id`
- `fullName`
- `description`
- `universityId`
- `headId`
- `profileImageUrl`
- `socialLinks`
- counts

Contract changes:

- `CreateSnoRequest` добавить `profile_image_url: String?`.
- Optional future `UpdateSnoRequest` можно не вводить в этом срезе, если редактирование СНО не реализуется.
- `SnoDto.profileImageUrl` уже есть, mapper должен передавать его в Android domain `Sno.avatarUrl`.

Android `Sno` model:

- добавить `avatarUrl: String = ""`.
- оставить существующие поля, чтобы не ломать экраны.
- mapper `SnoResponse.toSno()` заполняет `avatarUrl`.

Role logic:

- `LEADER`/owner: chat, create post, create event, audit, manage members.
- `ADMIN`: chat, create post, create event, audit.
- `MEMBER`: chat, wall/event view, no admin actions.
- outsider/subscriber/pending: public profile only, no chat composer.

### SnoMembership

Назначение: состояние связи user-SNO.

Существующая модель сохраняется:

- `NONE`
- `SUBSCRIBER`
- `PENDING`
- `PENDING_AND_SUBSCRIBER`
- `MEMBER`
- `ADMIN`
- `OWNER`
- blocked states

UI logic:

- Header CTA зависит только от `SnoRelationState`.
- Admin module actions зависят от `userRole`.
- Chat CTA показывать:
  - member/admin/owner: active;
  - outsider/subscriber/pending: hidden or disabled with explanation. Default: hidden, чтобы не обещать недоступный сценарий.

### Post

Назначение: публичная публикация пользователя или СНО.

Current backend text-only; расширить.

Backend `Posts` add:

- `attachedEventId varchar(36).nullable().references(Events.id)`

New table `PostMedia`:

- `id`
- `postId`
- `url`
- `mimeType`
- `width nullable`
- `height nullable`
- `sortOrder`
- `createdAt`

DTO:

- `PostDto.media: List<PostMediaDto> = emptyList()`
- `PostDto.attachedEvent: EventDto? = null`
- `CreatePostRequest.body: String?`
- `CreatePostRequest.mediaUrls: List<String> = emptyList()`
- `CreatePostRequest.attachedEventId: String? = null`
- `UpdatePostRequest.body: String?`, media update не включать в MVP, чтобы не раздувать scope.

Validation:

- valid post if at least one of:
  - non-blank body;
  - mediaUrls not empty;
  - attachedEventId not null.
- body max remains 4000.
- media max: 10 images per post.
- accepted MIME: jpeg/png/webp/gif, but Android picker filters image-only.
- media URL must be returned by upload endpoint or be accepted public upload URL.

Domain:

- `SocialPost.media: List<PostMedia>`
- `SocialPost.attachedEvent: Event?`
- `PostMedia(id, url, mimeType, width, height, sortOrder)`

Feed/wall logic:

- `POST_CREATED` appears in public feed.
- `POST_UPDATED`, `POST_HIDDEN`, `POST_RESTORED`, `POST_DELETED` do not appear as public feed cards.
- Moderation effects go to audit/activity/moderation screens.

### Event

Назначение: событие как отдельный тип контента и карточка внутри feed/catalog/profile.

Current model mostly stays.

Design states:

- `compact`: profile modules / attached event block.
- `feed`: inside public feed.
- `full`: catalog/detail.

Create/edit logic:

- UI state stores selected date/time as typed values.
- Domain repository still receives display strings `dd.MM.yyyy` and `HH:mm` until deeper model migration.
- Date/time picker is primary.
- Masked numeric input is fallback:
  - date input formats `dd.MM.yyyy`;
  - time input formats `HH:mm`;
  - invalid values are rejected in ViewModel validation before repository call.
- Online/offline:
  - online shows `onlineLink`, clears location error;
  - offline shows `location`, clears online link error.
- Cover:
  - 16:9 preview.
  - upload happens after local preview validation.
  - publish disabled during upload.
  - remove image cancels upload job and clears uploaded URL.

Catalog filtering:

- Quick filters:
  - Today
  - This week
  - Online
  - Offline
  - Registration open
  - My SNO
- Advanced sheet:
  - date/range
  - category
  - SNO
  - university
  - format
  - sort
  - reset

### FeedItem / WallItem

Назначение: backend read models.

Change:

- Public render filters out item/activity types that are not real content.
- Allowed public card sources:
  - `post != null`
  - `event != null`
- `activity != null` is not rendered in feed/profile/SNO public wall.
- Activity remains usable only in activity/audit screens.

Android:

- replace generic `SocialFeedCard` with typed renderer:
  - `TextPostCard`
  - `MediaPostCard`
  - `FeedEventCard`
  - `AttachedEventBlock`
- `WallItemCard` uses same renderer family but wall density.

### Chat

Назначение: MVP text chat per SNO.

Backend new tables:

- `Chats`
  - `id`
  - `snoId`
  - `title`
  - `createdAt`
  - `updatedAt`
- `ChatMessages`
  - `id`
  - `chatId`
  - `authorUserId`
  - `body`
  - `visibility`
  - `createdAt`
  - optional `deletedAt`

Backend DTO:

- `ChatSummaryDto(id, snoId, snoName, title, lastMessagePreview, lastMessageAt, unreadCount, canRead, canWrite)`
- `ChatMessageDto(id, chatId, authorUserId, authorName, body, createdAt, isMine)`
- `CreateChatMessageRequest(body)`

Endpoints:

- `GET /api/v1/chats`
- `GET /api/v1/chats/{id}/messages?cursor=&limit=`
- `POST /api/v1/chats/{id}/messages`

Permissions:

- approved SNO member/admin/owner: read/write;
- owner/admin can always read/write;
- outsider/pending/subscriber: 403;
- read-only mode remains UI-supported, but backend MVP can return no read-only chats until such policy exists.

Android:

- `ChatRepository`
- `LoadChatsUseCase`
- `LoadChatMessagesUseCase`
- `SendChatMessageUseCase`
- `MessagesViewModel`
- `ChatViewModel`
- `MessagesScreen`
- `ChatScreen`

Messages root logic:

- zero chats: empty state with CTA to `СНО`;
- one chat: navigate directly to `Routes.chat(chatId)`;
- multiple chats: list of `ChatSummaryCard`.

### AuditLog

Назначение: служебный журнал изменений, не публичный контент.

Backend:

- existing `AuditEntries` remains source.
- add endpoint:
  - `GET /api/v1/{users|sno|events}/{scopeId}/audit?cursor=&limit=`

DTO:

- `AuditEntryDto(id, actorUserId, actorName, action, targetType, targetId, summary, beforeJson?, afterJson?, createdAt)`

Permissions:

- actor can view own actions;
- SNO owner/admin can view SNO/event audit under their SNO;
- event responsible can view event audit;
- user-scope audit visible only to same user;
- outsider gets 403.

Android:

- `AuditLogScreen` dense list, not cards.
- Entry point:
  - SNO profile admin menu.
  - Event detail admin menu if user can edit/moderate.
  - Profile settings/admin area only for own user actions if exposed.
- Public feed/profile/SNO wall never shows audit entries.

### ModerationCase / Notifications

Keep current behavior, but align navigation:

- moderation remains reactive: report, hide, restore, close-no-action.
- Notification target navigation still supports event/post/SNO/user/moderation case.
- Audit notification target must route through permission-checked screen.
- Moderation actions continue writing audit entries.

## 3. Дизайн-система

### Color roles

Replace current green-primary dominance.

Light:

- `primary`: blue/cyan brand.
- `onPrimary`: white.
- `primaryContainer`: pale blue.
- `secondary`: neutral slate for less prominent UI.
- `secondaryContainer`: chip/module surface.
- `surface`: white.
- `background`: neutral light.
- `success`: green semantic only.
- `error`: Material error.

Dark:

- `primary`: softer blue/cyan.
- `background`: near-neutral dark, not navy-heavy.
- `surface`: dark neutral.
- `success`: green semantic only.

Rules:

- Green is only for success/confirm/capacity-positive, not all selected nav/buttons.
- Event category gradients should be reduced or replaced by surface-based cards with small colored category chips.
- Avoid one-hue UI; feed should read neutral with controlled accents.

### Typography

Use existing Material3 typography, normalize mapping:

- screen title: `headlineSmall`
- card title: `titleMedium`
- module title: `titleMedium`
- body: `bodyMedium/bodyLarge`
- meta: `bodySmall`
- buttons/chips: `labelLarge/labelMedium`

No viewport-scaled fonts. No negative letter spacing.

### Spacing

Tokens:

- `Space4`
- `Space8`
- `Space12`
- `Space16`
- `Space24`

Use:

- root screen horizontal padding: 16 or 20 depending existing screen rhythm; default 16 for new screens.
- feed card vertical gap: 8.
- profile module gap: 8/12.
- chat message vertical gap: 2/4.

### Shapes

- inputs: 12dp
- small modules: 12dp
- entity cards: 16dp
- sheets/dialogs: 20dp
- avatars: circle

### Density

- Feed: comfortable, readable.
- Profile/SNO modules: compact, more content per viewport.
- Chat/audit/settings: dense list-style.
- Forms: grouped blocks with clear labels and field errors.

### Insets and edge-to-edge

- Keep `enableEdgeToEdge()` in `MainActivity`.
- Create shared `YasnoScreenScaffold`.
- Root shell owns bottom nav padding.
- Secondary screens use top app bar with normal status bar insets.
- Composer screens use `imePadding()`.
- Do not use `WindowInsets(0,0,0,0)` except consciously for custom full-bleed areas; existing usages should be reviewed and removed screen by screen.
- Acceptance: no unexplained blank gap above bottom nav, no interactive element under system bars.

## 4. Android navigation

### Routes

Keep existing where possible, add:

- `FEED` optional alias, but current `HOME = "home"` can remain technical route.
- `EVENT_CATALOG = "events/catalog"`
- `MESSAGES = "messages"`
- `CHAT = "chat/{chatId}"`
- `SETTINGS = "settings"`
- `EDIT_PROFILE = "profile/edit"` if edit is split; otherwise keep edit mode in profile for MVP.
- `CREATE_POST = "create_post?authorType={authorType}&snoId={snoId}&attachedEventId={attachedEventId}"`
- `AUDIT_LOG = "audit/{scopeType}/{scopeId}?title={title}"`

Root tabs:

- `Routes.HOME`: label `Лента`, icon feed/home.
- `Routes.MESSAGES`: label `Сообщения`, icon chat.
- `Routes.SNO_LIST`: label `СНО`, icon groups.
- `Routes.PROFILE`: label `Профиль`, icon person.

Secondary screens hidden from bottom nav:

- event catalog
- event detail
- post detail
- chat
- settings
- create post/event/SNO
- members management
- audit
- moderation
- notifications
- search
- public profile

Backward compatibility:

- `PROFILE_EVENTS` remains but opens profile module/list state.
- Deep links for event/post/sno/profile remain unchanged.
- Old `activity/{scope}` route can remain, but public entry points move to audit.

## 5. Экранная спецификация

### Root: Лента

Purpose: main public home.

Top:

- Medium/small top app bar title `Лента`.
- Actions:
  - search icon if search exists;
  - notifications icon with badge.
- No create-event global CTA.

Below:

- content chips: `Все`, `Публикации`, `Мероприятия`, `СНО`.
- optional button `Мероприятия` or chip that opens `EventCatalogScreen`.

Content:

- `LazyColumn`.
- typed mixed feed:
  - text post card;
  - media post card;
  - event card;
  - optional SNO recommendation card only if backend supplies real item; otherwise omit.
- No rows like `Мероприятие обновлено`, `восстановлено`, `изменены ответственные`.

States:

- loading: skeleton list.
- empty: `В ленте пока нет публикаций и мероприятий`.
- error: full retry if no content, snackbar if refresh failed.
- partial: card-level media error placeholder.

Card logic:

- Post text max 4-5 lines with `Развернуть`.
- Media carousel horizontal.
- Event in feed has compact metadata: date/time, format, SNO, registration/capacity if available.
- Tap post -> post detail.
- Tap event -> event detail.
- Tap author/SNO header -> profile/SNO detail.

### Secondary: Каталог мероприятий

Purpose: find events.

Top:

- title `Мероприятия`.
- back from secondary routes.
- search action can open existing Search or inline search if already in screen.

Quick area:

- one horizontal row of chips only.
- button `Фильтры` opens modal bottom sheet.
- applied summary chips appear below top bar only when active.

Advanced sheet:

- date/range selector.
- category selector.
- SNO selector.
- university selector.
- format segmented control online/offline/all.
- sort dropdown.
- reset and apply actions.

States:

- collapsed
- expanded
- applied
- applying
- noResults
- reset

List:

- event cards `full/catalog` variant.
- no featured/recommended/nearby fake sections unless backend supplies real flags.
- empty with CTA `Сбросить фильтры`.

### Event Detail

Keep current rich event detail, adjust design:

- Hero/cover at top if `bannerUrl`.
- Meta grid/list: date, time, format, place/link, organizer, registration deadline, capacity.
- Description with expandable text.
- Organizer/SNO block clickable.
- Responsibles clickable to public profile.
- CTA:
  - register/unregister;
  - reminder;
  - edit only if `canEdit` derived from role/responsibility;
  - audit only for privileged users.
- Activity preview removed from public layout; privileged audit/action history moves to `AuditLogScreen`.

### Messages Root

Purpose: root entry to chat.

Logic:

- `MessagesViewModel.loadChats()`.
- If loading: centered progress/skeleton.
- If zero: empty state:
  - title `Нет доступных чатов`
  - text explaining chat appears after joining СНО
  - CTA `Найти СНО`.
- If one: emit `OpenChat(chatId)` and navigate to chat.
- If multiple: list summaries.

Design:

- dense list cards, not feed cards.
- each row: SNO avatar, title, last message preview, time, unread badge.

### Chat Screen

Purpose: text chat for SNO members.

Top:

- back.
- SNO title.
- optional info action.

Content:

- reverse or bottom-anchored `LazyColumn`.
- day separators.
- message bubbles:
  - mine aligned end with primary container;
  - theirs aligned start with surface variant;
  - author name for group context;
  - timestamp small.
- No event/feed cards.

Bottom:

- composer with text field and send icon.
- disabled while sending.
- `imePadding`.
- read-only: composer hidden, status row `Только чтение`.

States:

- loading history.
- empty `Сообщений пока нет`.
- pagination loading/error.
- send failure: keep draft, show snackbar/error row.

### SNO List

Keep as root `СНО`, but align design:

- title `СНО`.
- search.
- sort/filter compact.
- list cards with avatar, name, university, member/event counts.
- create SNO action as FAB or top action only if user can create; current behavior can remain if available.
- no chat CTA in list.

### SNO Profile

Purpose: community identity screen.

Header:

- avatar from `profileImageUrl`, fallback initials/`СНО`.
- name.
- university.
- short description max 3 lines with expand.
- CTA row:
  - `Чат СНО` for member/admin/owner;
  - `Вступить`, `Отозвать`, `Вы состоите`, etc. based on relation.
- Secondary subscription action if still local-supported, but not dominant.

Modules:

- `Публикации`
- `Фото`
- `Мероприятия`
- `Участники`

Module card fields:

- title.
- count.
- preview text/thumbs if available.
- empty preview if no content.
- tap to full list or existing screen.

Wall preview:

- latest 1-3 public posts/events.
- use same post/event renderer as feed, compact density.
- no activity rows.

Admin actions:

- visible only `ADMIN`/`LEADER`.
- actions in overflow/top area or compact admin module:
  - `Опубликовать`
  - `Создать мероприятие`
  - `Журнал изменений`
  - `Управление участниками`
- `Управление участниками` only `LEADER` if current backend requires owner.

### Create SNO

Form blocks:

1. Identity:
   - name.
   - avatar picker.
2. University:
   - searchable selector.
   - manual fallback.
3. Description:
   - description.
   - category/tags only if backend actually stores; if ignored by backend, remove from UI or keep disabled with no fake save. Default: remove category/tags from form unless backend is extended to persist them.

University selector details:

- no full inline infinite list.
- when query blank: show selected value or compact prompt.
- typing shows top matches in anchored dropdown/surface.
- no match shows `Не найдено` + `Другой университет`.
- manual mode field appears only after explicit action.
- cancel manual hides and clears field.
- duplicate warning before create if normalized match exists.

Submit:

- disabled while creating/uploading avatar.
- if duplicate SNO name exists, show warning and disable create.
- success navigates to created SNO detail.

### Profile

Purpose: user identity and public modules, not settings dump.

Header:

- title `Профиль`.
- settings icon.
- notifications icon with badge.
- avatar from URL, fallback initials.
- display name.
- university.
- edit CTA.

Modules:

- `Публикации`
- `Фото`
- `Организую`
- `Участвую`
- `СНО`

Wall preview:

- latest personal posts / relevant public wall items.
- personal composer removed from profile canvas and replaced by `Создать публикацию` entry, unless very small quick composer is explicitly desired. Default: route to `CreatePostScreen`.
- no settings toggles inline.

Own profile only:

- edit avatar.
- edit bio.
- settings entry.
- create personal post.

Other user profile:

- no edit/avatar/settings.
- same public modules and wall preview.
- no private email unless backend returns it for self.

### Edit Profile

Can be inline mode or separate route; default separate route for clarity.

Fields:

- avatar picker 1:1.
- about/bio.
- social links if existing support remains.
- no fake fields for university/faculty/specialty/year unless backend persists them.

Save:

- upload avatar first if changed.
- send `profileDescription` and `profileImageUrl`.
- refresh auth state.
- return to profile with snackbar.

### Settings

Separate screen.

Rows:

- push notifications toggle.
- email notifications toggle.
- theme selector: `Системная / Светлая / Тёмная`.
- change password navigation.
- support/help rows.
- logout action.

Design:

- list rows, not feed cards.
- icons + labels.
- switches/segmented controls.
- destructive logout visually separated.

State:

- persisted via existing `SettingsRepository`.
- theme observes flow and applies immediately.

### Create Post

Route params:

- `authorType=user|sno`
- `snoId` optional.
- `attachedEventId` optional.

Top bar:

- cancel/back.
- title `Новая публикация`.
- publish action.

Body:

- composer text field.
- attachment strip.
- add photo button.
- attach event block if supplied or selected.
- preview mode optional but no separate required screen.

Validation:

- publish disabled if text blank, no media, no attached event.
- text max 4000.
- media max 10.
- upload errors shown per item.
- publish waits until pending uploads finish.

Success:

- personal post returns to profile.
- SNO post returns to SNO profile.
- post appears at top of local state if possible.

### Create Event

Form order:

1. title
2. description
3. date
4. time
5. online/offline
6. location/link
7. cover
8. category
9. tags
10. capacity

Design:

- grouped sections.
- picker fields look like fields but open dialog.
- manual input is fallback, masked.
- no raw placeholder-only `дд.мм.гггг` as sole mechanism.

Validation:

- title required.
- date required and real calendar date.
- time required or explicitly optional? Default: required, because repository currently fails blank time.
- offline requires location.
- online optional link if existing behavior allows blank; if provided must start `http://` or `https://`.
- capacity numeric, empty means unlimited.

### Audit Log

Design:

- dense list.
- top bar title from scope.
- each item:
  - action label.
  - target type/name if available.
  - actor.
  - time.
  - summary diff.
- optional detail expansion if before/after exists.
- no colorful cards.

States:

- loading.
- empty.
- error/retry.
- forbidden with clear message.

### Notifications

Keep current screen, only navigation alignment:

- target `EVENT` -> event detail.
- `POST` -> post detail.
- `SNO` -> SNO detail.
- `USER` -> public profile.
- `MODERATION_CASE` -> moderation case.
- future `AUDIT` -> audit log if backend grants access.

## 6. Android implementation structure

New/updated packages:

- `ui/components/design`
  - spacing tokens
  - `YasnoScreenScaffold`
  - module cards
  - avatar component
- `ui/components/feed`
  - `PostCard`
  - `MediaCarousel`
  - `EventCard`
  - `AttachedEventBlock`
  - `ExpandableText`
- `ui/components/media`
  - `MediaPickerButton`
  - `MediaPreviewStrip`
  - `AvatarCropPreview`
  - `CoverPreview`
- `ui/screen/feed`
  - `FeedScreen`
  - `FeedViewModel`
  - `FeedUiState`
- `ui/screen/events/catalog`
  - `EventCatalogScreen`
  - `EventCatalogViewModel`
  - `EventFilterState`
- `ui/screen/messages`
  - `MessagesScreen`
  - `MessagesViewModel`
  - `ChatScreen`
  - `ChatViewModel`
- `ui/screen/settings`
  - `SettingsScreen`
  - `SettingsViewModel`
- `ui/screen/audit`
  - `AuditLogScreen`
  - `AuditLogViewModel`
- existing create/profile/SNO screens updated in place.

State/effects convention:

- persistent screen data in `UiState`.
- one-shot navigation/snackbar in `SharedFlow` effects.
- no `GlobalScope`.
- upload jobs cancellable in ViewModel.
- UI never calls repository directly.

## 7. Backend implementation structure

New/updated files:

- `model/Tables.kt`
  - add `PostMedia`
  - add `Chats`
  - add `ChatMessages`
  - add `Posts.attachedEventId`
- `model/Dto.kt`
  - add post media DTOs
  - add chat DTOs
  - add audit DTO
  - extend user/SNO/post requests.
- `repository/SocialRepository.kt`
  - post media insert/read
  - feed filtering cleanup
  - public wall excludes service activity.
- `repository/ChatRepository.kt`
  - list chats
  - ensure chat for SNO
  - page messages
  - send message
  - permission checks.
- `repository/AuditRepository.kt`
  - current append remains
  - add paginated query by scope.
- `routes/SocialRoutes.kt`
  - post request handling with media/event.
- `routes/ChatRoutes.kt`
  - chat endpoints.
- `routes/AuditRoutes.kt`
  - audit endpoint.
- `routes/UserRoutes.kt`
  - persist profile image URL via update.
- `routes/SnoRoutes.kt`
  - accept profile image URL on create.
- `plugins/Routing.kt`
  - register chat/audit routes.
- `config/DatabaseConfig.kt`
  - include new tables.

Schema policy:

- Use current `SchemaUtils.createMissingTablesAndColumns`.
- Do not introduce Flyway in this slice.
- Existing data unaffected.
- Existing text-only posts remain valid with empty media.

## 8. Error handling

Backend:

- invalid validation: 400.
- unauthorized: 401.
- forbidden permission: 403.
- not found: 404.
- version conflict: 409 with existing conflict payload.
- upload invalid type/size: 400 with readable Russian message.

Android UI:

- network/auth errors mapped through existing repository error mappers.
- validation errors stay field-level.
- upload errors appear before publish, not after as generic bad request.
- partial content:
  - feed card with failed media shows placeholder;
  - feed list still usable.
- forbidden:
  - hide restricted CTA where possible;
  - show forbidden state if route opened directly/deep link.

## 9. Порядок работ

1. Backend DTO/schema for post media, chat, audit, avatar URL.
2. Backend repository/routes and tests.
3. Android DTO/domain/mapper/repository/use cases.
4. App shell: root nav, routes, insets, theme.
5. Feed/catalog split.
6. Profile/settings redesign.
7. SNO profile redesign.
8. Media flow and CreatePost.
9. CreateEvent date/time/cover rewrite.
10. CreateSNO selector/avatar rewrite.
11. Messages/chat.
12. Audit screen and removal of public activity rows.
13. Polish, accessibility, screenshots, regression tests.

Dependencies:

- Chat screen waits for backend chat routes.
- Media posts wait for post media contract.
- Avatar save waits for `profile_image_url` update contract.
- Event catalog can be implemented before backend changes using existing `getEvents`, but advanced filters are local unless backend search/filter endpoints are expanded.

## 10. Acceptance criteria

Navigation:

- bottom nav shows exactly four items: `Лента`, `Сообщения`, `СНО`, `Профиль`.
- `Мероприятия` is not a root tab.
- `Мероприятия` opens as secondary catalog.
- one-chat user opens chat directly from `Сообщения`.

Insets:

- no unexplained blank gap above bottom nav.
- no interactive element under status/nav bars.
- keyboard does not cover chat composer or form submit actions.

Feed:

- feed contains post/event cards only.
- feed never shows `Мероприятие обновлено`, `восстановлено`, `изменены ответственные`.
- empty feed is honest empty state.
- text post, media post, event card render together.

Profile:

- settings toggles are absent from profile canvas.
- settings are on separate screen.
- profile shows module cards.
- avatar can be changed and persists after refresh.

SNO:

- SNO profile has chat CTA for members.
- outsider/member/admin see different permitted actions.
- admin-only actions hidden for ordinary users.
- SNO wall does not render activity/audit rows.

Posts/media:

- empty post cannot be published.
- media-only post can be published.
- multiple photos show preview before upload.
- upload validation happens before publish.
- attached event renders as compact block.

Create event:

- date/time selected by pickers or masked fallback.
- raw unformatted numeric date/time is not accepted.
- online/offline switch changes relevant input.
- cover preview appears before upload completion.

Create SNO:

- university selector suggests existing universities.
- manual mode appears only via `Другой университет`.
- cancel manual clears manual input.
- duplicate/manual normalized match shows warning.

Chat:

- chat UI uses bubbles, not cards.
- send message appends/refreshes list.
- read-only state hides composer if returned by backend.

Audit:

- audit screen is role-gated.
- public screens do not show audit.
- forbidden direct route shows clear forbidden state.

## 11. Test plan

Backend unit/integration:

- create text-only post.
- create media-only post.
- reject empty post.
- post media order preserved.
- feed excludes service update/restored/responsibles activity.
- wall excludes service activity for public render.
- chat list returns only accessible SNO chats.
- send chat message rejects outsider.
- audit endpoint rejects outsider.
- audit endpoint allows actor/admin.
- avatar URL persists on user update.
- SNO avatar URL persists on create.

Android unit:

- `RoutesTest` for new encoded routes.
- `FeedViewModelTest` for content filters and no-audit filtering.
- `EventCatalogViewModelTest` for quick filters, advanced state, reset/no results.
- `ProfileViewModelTest` updated after settings extraction.
- `SettingsViewModelTest` for push/email/theme.
- `CreatePostViewModelTest` for validation/media/attached event.
- `CreateEventViewModelTest` for date/time typed state and fallback validation.
- `CreateSnoViewModelTest` for selector/manual/dedupe.
- `MessagesViewModelTest` for zero/one/many chats.
- `ChatViewModelTest` for send/load/error.

Repository contract tests:

- API fixtures for post media.
- chat fixtures.
- audit fixtures.
- avatar URL update fixture.
- mapper tests for DTO -> domain separation.

Compose/instrumented:

- root nav four items.
- profile has no inline settings toggles.
- settings screen opens.
- event catalog opens as secondary.
- SNO admin action visibility.
- chat composer not covered by IME.
- media preview visible after picker result via fake state.

Commands:

- Android unit: `D:\StudioProjects\SSS-main-V2\gradlew.bat :app:testDebugUnitTest`
- Android connected smoke when emulator/device exists: `D:\StudioProjects\SSS-main-V2\gradlew.bat :app:connectedDebugAndroidTest`
- Backend: `D:\StudioProjects\SSS-main-V2\backend\gradlew.bat test`
- Root regression: `D:\StudioProjects\SSS-main-V2\gradlew.bat test --no-daemon`
- Runtime smoke after backend rebuild:
  - `/health -> 200`
  - unauthenticated `/api/v1/chats -> 401`
  - unauthenticated `/api/v1/feed -> 401`
  - unauthorized audit direct access -> `403`

## 12. Explicit assumptions

- No reactions, comments, stories, video posts, read receipts, voice messages, recurring events, map, calendar sync in this redesign.
- Chat MVP is text-only.
- Media post MVP is images only.
- Crop uses Android/Compose implementation without adding a third-party crop library.
- Existing upload endpoint remains the common image upload mechanism.
- Backend schema evolution continues through Exposed `SchemaUtils`, not Flyway.
- Old routes remain where needed for deep-link compatibility.
- If backend cannot deliver chat/media/audit in the same implementation window, Android must hide unfinished CTAs instead of showing fake or broken flows.
