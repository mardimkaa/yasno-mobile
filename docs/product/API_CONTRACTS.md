# API Contracts

Документ фиксирует фактические API-контракты, которые существуют в локальном коде.

## Android Base Config

Source:

- `app/build.gradle.kts`
- `local.properties`
- `app/src/main/java/ru/yasno/app/data/remote/NetworkModule.kt`

Current keys:

- `YASNO_API_BASE_URL`
- `YASNO_AUTH_MODE`
- `SENTRY_DSN`

Default API URL:

- `https://api.yasno.ru/`

Local audited URL:

- `http://192.168.1.35:8080/`

## Android Navigation Contracts

Implemented routes:

- `profile` opens the current user's profile with the default info tab.
- `profile/events` is a literal route alias for the current user's profile events section. It reuses `ProfileScreen` and opens `ProfileTab.EVENTS`; no separate backend contract or UI screen is introduced.

Implemented deep links for `profile/events`:

- `yasno://profile/events`
- `https://api.yasno.ru/profile/events`
- `https://yasno.ru/profile/events`

## Implemented Android API Methods

| Area | Android methods | Backend status |
|---|---|---|
| Auth | login, register, refresh, logout, password reset/change | Implemented |
| User | get current user, update user, my applications, my memberships, my events, public profile | Implemented, profile update is partial |
| Universities | list, create/find-or-create | Implemented |
| Events | list, detail, create, register, unregister, responsibles, responsible candidates, responsibility invites, reorder responsibles | Implemented |
| Uploads | image upload | Implemented |
| SNO | list, detail, create, join, leave, check name, memberships roster, membership status update | Implemented |
| Posts/Walls | feed, mixed user wall, mixed SNO wall, user posts, personal post create API, SNO posts, post detail/update/delete/hide/restore | Implemented |
| Activity | scope activity for user/SNO/event | Implemented |
| Moderation | report target, list moderation cases, hide/restore/close case | Implemented |
| Notifications | cursor/status-paginated list, unread count, mark read, mark all read, delete, delete all, target navigation fields | Implemented |

## Missing Android API Methods

| Contract | Backend exists | Android exists | Status |
|---|---:|---:|---|
| SNO subscriptions | No | Local only | Needed for cross-device source of truth |
| Chat | No | No | Needed after roles/access |
| Event map/geodata | No | Domain/UI partial | Needed before map |

## Event Contract

Current event DTO includes:

- `participant_count`
- `max_participants`
- `banner_image_url`
- `responsibles`
- `version`
- `responsibilities_version`
- `visibility`
- `updated_at`

Rules:

- `max_participants = 0` means unlimited or not configured.
- Registration must be rejected when `max_participants > 0` and `participant_count >= max_participants`.
- Event creation must be allowed only for users who can manage content in the target SNO.
- `category` is stored as one of the canonical event format codes: `conference`, `webinar`, `round_table`, `workshop`, `other`.
- Backend maps legacy Russian labels to canonical category codes on read/write and rejects unknown non-blank category values.
- Android stores/transports category codes and resolves localized labels only in UI resources.
- Existing events are backfilled with one primary responsible from `organizer_id`.
- The primary responsible is the responsible with `contribution_order = 0`.
- Accepted responsibles can edit the event; owner/admin SNO roles keep existing content-management rights.
- Event update accepts optional `expected_version`; stale writes return `409` with a conflict payload.
- Responsibility reorder accepts optional `expected_responsibilities_version`; stale reorder attempts return `409`.

Implemented responsibility endpoints:

- `GET /api/v1/users/me/events`
- `GET /api/v1/users/{id}/public`
- `PUT /api/v1/events/{eventId}`
- `GET /api/v1/events/{eventId}/responsibles`
- `GET /api/v1/events/{eventId}/responsible-candidates`
- `POST /api/v1/events/{eventId}/responsibility-invites`
- `POST /api/v1/events/{eventId}/responsibility-invites/{inviteId}/accept`
- `POST /api/v1/events/{eventId}/responsibility-invites/{inviteId}/decline`
- `POST /api/v1/events/{eventId}/responsibles/reorder`

Responsibility rules:

- Invited user must be an approved participant of the same SNO.
- Duplicate pending invites and duplicate responsibles are rejected.
- Accepting an invite atomically closes the invite and appends the user to event responsibles.
- Reorder sends the full ordered `user_ids` list and is rejected if it does not match current accepted responsibles.
- Candidate list excludes current responsibles and users with pending invites.

## Social Feed / Posts / Walls Contract

Implemented endpoints:

- `GET /api/v1/feed?cursor=...&limit=...`
- `GET /api/v1/users/{id}/wall?cursor=...&limit=...`
- `GET /api/v1/users/{id}/posts`
- `POST /api/v1/users/me/posts`
- `GET /api/v1/sno/{id}/wall?cursor=...&limit=...`
- `GET /api/v1/sno/{id}/posts`
- `POST /api/v1/sno/{id}/posts`
- `GET /api/v1/posts/{id}`
- `PUT /api/v1/posts/{id}`
- `DELETE /api/v1/posts/{id}?expected_version=...`
- `POST /api/v1/posts/{id}/hide`
- `POST /api/v1/posts/{id}/restore`

Rules:

- Posts are text-only in 2B; comments, reactions and heavy media attachments are not part of this slice.
- `POST /api/v1/sno/{id}/posts` is allowed only for current SNO content managers; the existing role model is not expanded.
- `POST /api/v1/users/me/posts` stores a personal post owned by the authenticated user. Android exposes it from the current user's profile info tab and opens created/listed posts through post detail.
- Feed is a read-model over posts and event activity; it uses cursor pagination and returns typed target fields for contextual navigation.
- User and SNO wall endpoints return a mixed `WallItem` cursor page over visible posts, related events and significant activity entries. Android public profile and SNO detail consume this mixed wall contract; legacy `/posts` endpoints remain available for compatibility.
- Post update/delete/hide/restore uses optimistic version checks when `expected_version` is supplied.
- Event update uses `expected_version` and is exposed in Android through Create Event edit mode for owner/admin and accepted responsibles.
- Hidden/deleted content is removed from feed projections.

## Activity / Audit / Moderation Contract

Implemented endpoints:

- `GET /api/v1/{users|sno|events}/{scopeId}/activity?cursor=...&limit=...`
- `POST /api/v1/moderation/reports/{targetType}/{targetId}`
- `GET /api/v1/moderation/cases?scope_type=...&scope_id=...`
- `GET /api/v1/moderation/cases/{id}`
- `POST /api/v1/moderation/cases/{id}/hide`
- `POST /api/v1/moderation/cases/{id}/restore`
- `POST /api/v1/moderation/cases/{id}/close-no-action`

Rules:

- Activity entries are append-only product history; notifications are user inbox items and are stored separately.
- Android renders compact activity previews on Event detail/SNO detail/public profile and opens the shared paginated `ActivityHistoryScreen` from the `Вся история` CTA.
- Moderation is reactive in 2B: report, hide, restore and close-no-action. Premoderation is not introduced.
- Moderation actions write audit entries and update moderation case version to prevent stale case actions.
- Android can open a moderation case detail screen from notification target links and execute hide/restore/close-no-action actions when backend permissions allow it.

## Notification Contract

Implemented endpoints:

- `GET /api/v1/notifications?cursor=...&limit=...&status=all|unread|read`
- `GET /api/v1/notifications/unread-count`
- `PUT /api/v1/notifications/{id}/read`
- `PUT /api/v1/notifications/read-all`
- `DELETE /api/v1/notifications/{id}`
- `DELETE /api/v1/notifications`

Rules:

- Notifications carry `target_type` and `target_id` for Android contextual navigation.
- Notification list responses are `CursorPageDto<NotificationDto>` with `items`, `next_cursor` and `has_more`; ordering is `created_at DESC, id DESC`.
- `status` defaults to `all`; invalid status values return `400`.
- System notifications are deduplicated by backend `dedupe_key` when the producer supplies one.
- Android notifications use a segmented paginated list for all/unread/read filters and open supported targets: event, post, SNO, user profile and moderation case.

## University Contract

Implemented endpoints:

- `GET /api/v1/universities?q=...`
- `POST /api/v1/universities`

Rules:

- Create SNO must send an existing `university_id`.
- `POST /api/v1/universities` is idempotent by normalized name: an existing university is returned instead of creating a duplicate.
- `POST /api/v1/sno` rejects missing or unknown `university_id`.
- Successful `POST /api/v1/sno` attaches the creator user to the selected `university_id`.
- `GET /api/v1/users/me` returns both `university_id` and `university_name` when the user is attached to a university.

## SNO Membership Management Contract

Implemented endpoints:

- `GET /api/v1/sno/{id}/memberships?status=...`
- `PUT /api/v1/sno/membership/{id}/status`
- `PUT /api/v1/sno/membership/{id}/role`
- `DELETE /api/v1/sno/membership/{id}`
- `POST /api/v1/sno/{id}/transfer-ownership`

Rules:

- Android exposes this contract through the owner-facing `Управление составом` screen.
- The screen displays pending applications and approved composition.
- Pending applications can be approved or rejected.
- Owner entry has no `membership_id` and is not actionable.
- Approved non-owner members can be promoted to admin or demoted to member.
- Approved non-owner members/admins can be removed from the SNO.
- Ownership can be transferred only to an approved member/admin of the same SNO.
- After ownership transfer, the previous owner is kept as admin and the new owner is represented by `snos.head_id`.

## Known Contract Gaps

- Profile update does not persist university/faculty/specialty/year on backend.
- SNO subscriber count is not exposed.
- SNO subscriptions remain Android-local and are not synchronized across devices.
