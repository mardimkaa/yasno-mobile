# CTA Registry

Цель документа — не допускать видимых кнопок без рабочего сценария.

## Existing Working CTAs

| CTA | Screen | Source of truth | Status |
|---|---|---|---|
| Login | Login | Backend auth | Working |
| Register | Register | Backend auth | Working |
| Reset password | Forgot/reset password | Backend auth | Working |
| Change password | Profile | Backend auth | Working |
| Open notifications | Home/Profile | Backend notifications + cache | Working |
| Filter/load/mark/delete notifications | Notifications | Backend cursor-paginated notifications + status filters + cache | Working |
| Open notification target | Notifications | Backend notification target_type/target_id | Working for event/post/SNO/user/moderation-case targets |
| Open SNO | SNO list/Search/Profile | Backend SNO | Working |
| Select existing university | Create SNO | Backend universities | Working |
| Create university via Other | Create SNO | Backend universities | Working |
| Create SNO | Create SNO | Backend universities + Backend SNO | Working, navigates to created profile |
| Join SNO | SNO detail | Backend membership | Working as request |
| Withdraw application | SNO detail | Backend membership delete | Working |
| Leave SNO | SNO detail | Backend membership delete | Working for non-owner |
| Subscribe SNO | SNO detail | Android local state | Partial: local only |
| Create event from SNO admin block | SNO detail | Backend event + role gate | Working for owner/admin only after backend gate |
| Select event category | Create event | Fixed Android/backend category codes | Working via dropdown: conference/webinar/round table/workshop/other |
| Manage members | SNO detail owner block | Backend memberships roster/status | Working for owner: review, approve and reject applications |
| Upload event image | Create event | Backend upload | Working |
| Register for event | Event detail | Backend applications | Working |
| Unregister from event | Event detail | Backend applications | Working |
| Open SNO from event | Event detail | Backend event/SNO ids | Working |
| Open public user profile from event responsible | Event detail | Backend public user profile | Working |
| Open event from public profile | Public user profile | Backend user responsible events | Working |
| Share event/SNO | Detail screens | Android intent | Working |
| Promote/demote admin | SNO members management | Backend membership role endpoint | Working for approved non-owner members |
| Remove member | SNO members management | Backend membership delete endpoint | Working with confirmation |
| Transfer ownership | SNO members management | Backend ownership transfer endpoint | Working with confirmation and screen close |
| Plan event from Profile events tab | Profile / `profile/events` | Backend event + existing role gate | Working through existing Create Event flow; `profile/events` opens the same Profile events tab |
| Invite event co-responsible | Event detail | Backend responsibility invites | Working for primary responsible and current SNO content managers |
| Accept/decline co-responsibility invite | Profile events tab | Backend responsibility invites | Working |
| Reorder event responsibles | Event detail | Backend event responsibilities | Working for primary responsible and current SNO content managers |
| Edit event | Event detail/Create event edit mode | Backend event update + optimistic event version | Working for owner/admin and accepted responsibles; existing role-gate preserved |
| Publish personal post | Profile info tab | Backend personal posts API | Working for current authenticated user |
| Publish SNO post | SNO detail wall | Backend posts + existing SNO content-manager gate | Working for owner/admin content managers |
| Open post from feed/SNO wall/profile | Home/SNO detail/Public profile | Backend mixed wall/feed target + post detail | Working |
| Report post | Post detail | Backend moderation reports | Working |
| Hide/restore post | Post detail | Backend post moderation + optimistic version | Working when backend grants `can_hide` / `can_restore` |
| Report event | Event detail | Backend moderation reports | Working |
| Hide/restore event wall visibility | Event detail | Backend event visibility moderation + existing SNO owner/admin gate | Working for owner/admin content managers |
| View mixed User/SNO wall items | SNO detail/Public profile | Backend `WallItem` read-model endpoints | Working for posts/events/significant activity |
| View full activity history | Event detail/SNO detail/Public profile | Backend cursor-paginated activity read-model | Working through shared ActivityHistoryScreen |
| Open moderation case from notification | Moderation case detail | Backend moderation case detail/actions | Working for authorized viewers |
| Resolve moderation case | Moderation case detail | Backend moderation hide/restore/close-no-action | Working with optimistic case version |

## Defective Or Incomplete CTAs

| CTA | Screen | Defect | Required action |
|---|---|---|---|
| Add SNO avatar | Create SNO | Removed from UI until persistence exists | Implement full upload + persistence before showing |
| Change profile photo | Profile edit | Removed from UI until persistence exists | Implement full upload + persistence before showing |
| Create event from Home | Home | Removed from UI because it had no SNO/role context | Reintroduce only with owner/admin SNO selection |
| Profile push/email toggles | Profile | Local preferences only | Label as local settings or implement backend/push |

## Missing CTAs That Must Not Be Shown Yet

- Open chat.
- Open map.
- Comments/reactions/media attachments for posts.
