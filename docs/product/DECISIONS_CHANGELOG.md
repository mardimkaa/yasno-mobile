# Decisions Changelog

## 2026-04-17

- Added as-is implementation documentation to separate current code reality from target product model.
- Kept SNO subscriptions local for the current implementation slice; backend subscription migration remains a planned P1 decision.
- Normalized event capacity as a real contract across backend schema, backend DTO, Android DTO and Android mapper.
- Added backend role gate for event creation: only SNO owner or approved content-manager roles can create events for a SNO.
- Removed visible profile/SNO avatar stub CTAs until upload persistence is implemented.
- Removed global Home create-event CTA; event creation remains available from role-aware SNO detail admin block.
- Added University as a real backend/mobile entity for the Create SNO flow: list, find-or-create, schema seed, Android repository/use cases and UI selection.
- Create SNO now requires an existing or newly created university and opens the created SNO profile after success.
- Create SNO now also attaches the creator user to the selected university; Android refreshes current user state after successful creation.
- Added owner-facing membership management in Android: SNO detail opens composition management, and owners can approve or reject pending applications.
- Added advanced owner actions: promote/demote admin, remove member and transfer ownership.
- Did not add chat, map, publications or standalone university catalog screens in this slice to avoid fake navigation and incomplete flows.
- Normalized event categories as fixed event format codes: `conference`, `webinar`, `round_table`, `workshop`, `other`.
- Replaced Create Event free-text category input with a controlled dropdown; localized labels live in Android resources.
- Stopped fake-saving profile university/faculty/specialty/year locally; profile edit now persists only backend-supported `profile_description`.
- Added local SNO subscriptions visibility in Profile, separated from approved memberships.
- Replaced invalid launcher fallback PNGs with XML mipmap fallbacks so root `./gradlew.bat test --no-daemon` passes release/staging resource merge.
- Rebuilt backend Docker API runtime and verified `/api/v1/universities` is registered behind auth.
- Implemented Stage 2A without expanding the existing SNO role gate: event creation still uses the current owner/admin/global leader gate.
- Added ordered event responsibilities: each event has a primary responsible, accepted co-responsibles are appended by contribution order, and authorized managers can reorder the list.
- Added responsibility invites with accept/decline flow and surfaced pending invites in the Profile events tab.
- Split Profile events into responsible planned/completed events and registered participant events.
- Added a public user profile endpoint and Android screen with contextual navigation from event responsibles to user profile and back to related events.
- Kept social posts, personal/SNO walls, chat and map out of Stage 2A; these remain the next social-network expansion layer.

## 2026-04-18

- Implemented Stage 2B as a working social-event vertical slice without expanding the existing SNO role gate.
- Added backend tables and contracts for posts, feed items, activity entries, audit entries, moderation cases and moderation actions.
- Added text-only post APIs for personal posts and SNO posts; SNO post creation is restricted to current SNO content managers.
- Added a richer Home feed read-model that aggregates visible posts and event activity with cursor pagination and contextual navigation targets.
- Added Android social domain/repository/use cases/mappers for feed, posts, activity and moderation; backend DTOs are not passed directly to Compose.
- Added SNO wall publishing UI for owner/admin content managers and real SNO wall post rendering.
- Added public profile post rendering and post detail navigation.
- Added post detail actions for report, hide and restore, backed by moderation/post APIs and optimistic post version checks.
- Added notification `target_type` / `target_id`, unread count endpoint, Android unread badges and navigation from notifications to event/post/SNO/user/moderation-case targets.
- Added activity history to Event detail, SNO detail and public user profiles using backend activity read-model.
- Added personal post composer UI to the current user's profile, backed by the existing personal post API.
- Added event edit mode for owner/admin and accepted responsibles, backed by `PUT /api/v1/events/{id}` and expected event version checks.
- Added event wall visibility moderation for owner/admin content managers without granting moderation rights to accepted responsibles.
- Added moderation case detail screen/actions and backend `GET /api/v1/moderation/cases/{id}`.
- Extended post, event, moderation case and responsibility update flows with optimistic conflict mapping and Android refresh paths.
- Closed the mixed wall contract gap: added `GET /api/v1/users/{id}/wall` and `GET /api/v1/sno/{id}/wall` returning cursor-paginated `WallItem` pages over posts/events/activity, and switched Android public profile/SNO detail to this contract.
- Closed the remaining Stage 2B pagination gap for notifications and activity history: `GET /api/v1/notifications` now returns `CursorPageDto<NotificationDto>` with `status=all|unread|read`, and Android uses a full-screen paginated `ActivityHistoryScreen` from Event/SNO/User contexts while keeping inline previews compact.
- Kept comments, reactions, heavy media posts, push delivery, moderation dashboard, chat and map out of this slice.
