# ЯСНО · Android UI Kit

Hi-fi mobile mockup of the entire ЯСНО app — **55+ artboards**, two themes, every priority + secondary screen from the design brief, plus tablet variants.

## Files

- **`index.html`** — the live design canvas. Open in a browser. Artboards arranged in ~22 sections. Pan/zoom with trackpad; click any artboard's expand icon for fullscreen focus.
- **`components/`** — extracted React components, ready to copy/paste into a fresh HTML prototype. One file per component.

## Coverage

| Section | Screens | States |
|---|---|---|
| 00 · Cover / Overview | Cover (dark + light) | — |
| Design system | Tokens (light + dark) | — |
| Auth | Login, Register, ProfileSetup, Onboarding, ForgotPassword, ResetPasswordConfirm | error state for Login |
| Home / feed | Editorial variant, Magazine variant | loading, empty, error |
| Events | EventDetail Editorial + Ticket, Application form | registered state |
| Catalog | EventCatalog | both themes |
| СНО | List, Detail, Chat (SNO group) | both themes |
| СНО · admin | SnoCabinet (5 tabs), SnoMembersManagement | both themes |
| СНО · extras | CreateSno, SnoAudit | both themes |
| Messages | Chat list, DirectChat (1-on-1 with online/read marker) | both themes |
| Social posts | PostDetail, CreatePost, EditPost, PostMediaViewer | both themes |
| Profile | Profile, Settings, EditProfile, PublicProfile | both themes |
| Profile · sections | POSTS, MY_EVENTS, REGISTERED, SNO | — |
| Settings · detail | LinkedAccounts, ChangePassword | both themes |
| Search | Idle, Results, Empty | — |
| Notifications | List | both themes + empty |
| Create | CreateEvent | — |
| Activity | ActivityHistory (per scope) | both themes |
| Moderation | Application moderation, ModerationCase detail | both themes |
| **Tablet · Expanded** | Home + EventDetail (split-view, NavigationRail) | dark + light home, dark event |
| Compose hand-off | Mapping table | — |

## Conventions

- Most artboards are `400 × 820` (a 360-wide phone shell + canvas padding). Design-system page is `784 × 2400`. Cover is `1180 × 900`. Tablet artboards are `1024 × 768`.
- Theme is set via `data-theme="dark"` or `data-theme="light"` on the `<Phone>` wrapper or any other root.
- Bottom nav has **4 items** (Лента / События / СНО / Профиль). Messages is reached via context buttons or deep link — there is no nav tab for it.
- Sticky CTAs (Записаться, Вступить, Опубликовать) are pinned at `bottom: 88px` so they sit just above the bottom nav.
- **Tablet** swaps BottomNavigation → NavigationRail (88px wide left rail), uses split-view for catalog-detail patterns (EventCatalog + EventDetail side by side).

## Still not drawn

- **Realtime indicators in group chat** — DirectChat shows online/read markers; SNOChat (group) still needs typing/connecting/disconnected banner states.
- **Conflict banner** for VersionConflict (concurrent edits) — pattern described in the brief, not yet visualised.
- **EditEvent** — fork of CreateEvent with pre-filled state, only minor visual difference.

## Linked screens missing from kit (described in brief, not in kit)

None — all 34 active runtime Composables from the SCREEN_MAP are now represented at least at a base layout. Several still benefit from:
- additional empty/error states beyond the loaded one,
- adaptive (tablet) variants beyond Home + EventDetail,
- role variations (member vs admin vs leader) explicitly shown on SnoDetail.

These can be added as Tweaks or extra artboards on demand.
