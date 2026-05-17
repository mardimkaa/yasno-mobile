# Implementation Audit

Дата аудита: 2026-04-18.

Цель документа — фиксировать фактическое состояние реализации, а не целевую продуктовую модель. Если код и целевая документация расходятся, этот файл считается точкой входа для планирования следующего шага.

## Executive Summary

Рабочий базовый контур:

- Android + Ktor backend для auth, password reset/change, событий, СНО, заявок на вступление, уведомлений и загрузки изображений мероприятий.
- Локальный Room/cache слой для событий, СНО, регистраций, memberships, reminders и notifications.
- Coil image cache настроен в `YasnoApp`.
- Социально-событийный слой 2B: posts, mixed SNO/User wall endpoints, SNO wall, public user profile wall, richer home feed, paginated target-aware notifications, unread badges, compact activity previews плюс full-screen paginated activity history для Event/SNO/User, reactive moderation, moderation case actions и version/conflict contracts для редактируемого контента.

Критические разрывы:

- `University` как справочник реализован в backend/Android для Create SNO, но отдельный публичный каталог университетов не реализован.
- Подписки на СНО существуют только локально в Android.
- Owner roster/status workflow реализован для просмотра состава, просмотра заявок, одобрения, отклонения, назначения/снятия администратора, исключения участника и передачи владения.
- Text-only Chat MVP реализован для участников СНО: backend routes/model/repository, Android root tab `Сообщения`, список чатов и экран чата. Map events, recommendations, comments/reactions и тяжелый media-контур публикаций не реализованы.
- Документация описывает целевые сущности и экраны, часть которых пока отсутствует в коде.

## Stage Status

| Этап | Реализовано | Частично | Не реализовано |
|---|---|---|---|
| 0. Documentation | `docs/product/*.md` | Нет единого as-is статуса | Definition of Done документации не автоматизирован |
| 1. Entities/invariants | Users, Universities, SNO, memberships, events, applications, notifications | One active SNO relation на backend/Android | Subscriptions backend, publications, chat |
| 2. SNO contour | SNO list/detail/create, Create SNO with university select/create | State-driven CTA частично | Separate university catalog/cards |
| 3. Membership/roles | Join request, withdraw, leave, owner leave block, owner queue/composition UI, approve/reject, admin assign/remove, member removal, transfer ownership, chat access for owner/approved members | Нет отдельного read-only/revoke policy для чатов | Chat access revoke UI |
| 4. Content / Social-event 2A/2B | Events, event image upload, event capacity contract, fixed event category codes, multiple event responsibles, responsibility invites, event edit for accepted responsibles/owner/admin, personal profile event blocks, public user profile entry, personal posts, posts, mixed `WallItem` endpoints for User/SNO walls, SNO wall, public profile wall, post detail, post/event moderation actions, moderation case detail actions | Wall load-more UI is not exposed yet; endpoints are cursor-paginated | Comments, reactions, heavy media posts |
| 5. Feed/discovery/map | Event feed/search/filters, richer home feed projection for posts/events, compact/full-screen paginated activity history for Event/SNO/User | Featured/recommended/nearby fields без backend data | Map, recommendations engine |
| 6. Chat | Text-only SNO chat MVP: `GET /api/v1/chats`, messages paging/send, root `Сообщения`, one-chat auto-open, chat bubbles/composer | unreadCount всегда 0, нет realtime/push/read receipts | access revoke UI, moderation, attachments |
| 7. Stabilization | Docs folder exists | Docs ahead of implementation | Change discipline not enforced |

## Runtime Verification

Docker runtime после P0 stabilization подтвержден:

- `docker compose -f backend/docker-compose.yml up -d --build api` пересобрал `backend-api` из текущих исходников.
- `yasno-api` и `yasno-postgres` находятся в `healthy` состоянии.
- `GET /health` отвечает `{"status":"ok","version":"0.1.0"}`.
- `GET /api/v1/events`, `GET /api/v1/sno` и `GET /api/v1/universities` без токена отвечают `401`, то есть protected routes зарегистрированы в runtime.
- После Stage 2A rebuild `GET /api/v1/users/me/events`, `GET /api/v1/events/{id}/responsibles` и `GET /api/v1/events/{id}/responsible-candidates` без токена отвечают `401`, то есть новые protected routes зарегистрированы в runtime.
- После Stage 2B rebuild `GET /api/v1/feed`, `GET /api/v1/users/{id}/wall`, `GET /api/v1/sno/{id}/wall`, `GET /api/v1/sno/{id}/posts`, `GET /api/v1/posts/{id}`, `GET /api/v1/moderation/cases` и `GET /api/v1/events/{id}/activity` без токена отвечают `401`, то есть social/feed/wall/activity/moderation routes зарегистрированы в runtime.

## Recently Normalized

- Backend creation of events is now guarded by SNO content-management permissions.
- Event capacity is now represented in backend schema, backend DTO, Android DTO and Android mapper.
- University foundation is now represented in backend schema, backend DTO/routes, Android API/domain/repository and Create SNO flow.
- Create SNO no longer uses free-text university as the default path; users select an existing university or create one via `Другое / не найдено в списке`.
- After SNO creation, Android navigates to the created SNO profile and syncs owner relation.
- SNO creation now also attaches the creator user to the selected university and refreshes Android auth state via `GET /api/v1/users/me`.
- Owner-facing membership management is connected in Android: SNO detail opens composition management, pending applications can be approved or rejected via backend status endpoint.
- Advanced owner membership actions are connected: promote/demote admin, remove member and transfer ownership. Ownership transfer closes the owner screen and refreshes SNO detail.
- `local.properties.example` documents API/auth environment keys.
- Visible avatar stub CTAs and global Home create-event CTA were removed until complete flows exist.
- Event categories are normalized to fixed canonical codes: `conference`, `webinar`, `round_table`, `workshop`, `other`; Android displays localized labels and backend stores canonical values.
- Profile edit mode now persists only backend-supported `profile_description`; university/faculty/specialty/year are not fake-saved locally.
- Android profile now shows local SNO subscriptions separately from approved memberships.
- Root `./gradlew.bat test --no-daemon` passes after replacing invalid launcher fallback PNGs with XML mipmap fallbacks.
- Stage 2A social-event slice is implemented: backend stores ordered event responsibles and pending invites, Android profile splits events into responsible planned/completed and registered events, Event detail shows clickable responsibles/SNO, and public user profiles are available as authenticated contextual navigation targets.
- Stage 2B social-event expansion is implemented as a working vertical slice: backend stores posts/feed/activity/audit/moderation projections, Android shows SNO wall publishing for owner/admin, public profile posts, richer Home feed cards with pagination, unread notification badges, paginated target-aware notification inbox filters, post detail report/hide/restore actions, event visibility moderation, moderation case detail actions and compact/full-screen paginated activity history on Event/SNO/User contexts.
- Latest code verification: `:app:testDebugUnitTest`, backend `test`, root `test` and Docker API image rebuild pass. Runtime smoke checks returned `/health -> 200`, unauthenticated `/api/v1/notifications -> 401`, `/api/v1/events/{id}/activity -> 401`, `/api/v1/events -> 401`, `/api/v1/sno -> 401` and `/api/v1/universities -> 401`.
- Existing SNO role-gate is preserved: event creation and SNO wall publishing remain owner/admin/global content-manager actions; approved members do not receive broad publishing or event-creation rights.
- Current user's profile now exposes real personal wall publishing through `POST /api/v1/users/me/posts`; created posts appear in the profile posts section and open in post detail.
- Event detail exposes a real edit action for owner/admin and accepted responsibles. The edit mode reuses Create Event form, loads current event data and saves through `PUT /api/v1/events/{id}` with `expected_version`.
- Mixed wall contract gap is closed: backend exposes `GET /api/v1/users/{id}/wall` and `GET /api/v1/sno/{id}/wall` returning `WallItem` pages over posts/events/activity, and Android public profile/SNO detail render those mixed wall items instead of assembling the wall from separate sections.
- Stage Chat MVP is connected: backend exposes protected chat list/message paging/send routes over `Chats`/`ChatMessages`, lazily creates chats for accessible SNOs, grants access to owners and approved members only, and Android exposes the `Сообщения` root tab plus text chat screen with draft retention on send errors.
