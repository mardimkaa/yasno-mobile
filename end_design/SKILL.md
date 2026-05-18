---
name: yasno-design
description: Use this skill to generate well-branded interfaces and assets for ЯСНО (YASNO) — Russian Android mobile app for student scientific societies (СНО) communication. Stack is Kotlin / Jetpack Compose / Material 3. Use for production Compose work, throwaway HTML prototypes, slide decks, mocks, marketing pages, and any in-product surface.
user-invocable: true
---

# ЯСНО Design System — Skill

Read **README.md** first — it contains the visual foundations, content tone guide, iconography rules, and the index of everything else in this skill folder.

Then orient yourself with:
- `colors_and_type.css` — all design tokens (color, type scale, spacing, radius, shadows, two themes). `@import` this file into any HTML artifact and wrap content in `<div data-theme="dark">` or `<div data-theme="light">`.
- `ui_kits/android/index.html` — **the canonical visual reference.** A live design canvas with 33 artboards covering every priority screen (auth, home feed, events, СНО, messages, profile, search, notifications, moderation) in both themes. Open it before designing anything new.
- `ui_kits/android/components/` — extracted React components (`Phone`, `BottomNav`, `Btn`, `Field`, `Avatar`, `CatGlyph`, `Empty`, …) you can lift into HTML prototypes.
- `assets/` — brand SVGs (logo-mark, wordmark, app icon).
- `preview/` — small cards visualising each foundation (palette, type scale, radii, shadows, key components).

## When the user invokes this skill

If the user gives no other context, ask:
1. What surface? (in-app Compose screen / HTML prototype / slide / marketing landing / something else)
2. Dark or light theme — or both side-by-side?
3. Which functional area? (auth / feed / events / СНО / chat / profile / search / notifications / moderation)
4. Do they have copy in Russian, or should you draft it? (Tone: business-friendly, Russian, formal «вы», no emoji in system UI.)
5. Are they targeting **Compose handoff** (give them component names + token references) or **disposable HTML mock**?

## Cardinal rules — do not violate

- Only ever use **Golos Text** for type and **Material Symbols Rounded** for icons. No Inter/Roboto/SF, no emoji as iconography, no random SVG icon sets.
- Brand accent is **`#00C853` electric green** on **`#0D1B2A` navy**. Never invent new accent hues; semantic state tokens (`--error`, `--warning`, `--success`, `--info`) and category gradients are the only deviations.
- **СНО (community) avatars are squared (rounded 12px); user avatars are full circles.** Shape is the signal — don't blur that distinction.
- **Touch targets ≥ 48dp**; system messages address user as «вы»; numbers use `·` separator («20 мая · ср»); CTAs are imperative verbs («Записаться», «Войти», «Опубликовать»).
- **Dark and light themes are equal citizens.** Don't ship a screen in only one theme unless the user explicitly asks.
- **Empty / loading / error / role-restricted** states are mandatory for any list or detail screen — see the `Empty`, `Skel`, `ErrorState` components in the kit.

## Output format

- For HTML artifacts: copy `colors_and_type.css` and (if useful) `ui_kits/android/index.html`'s component definitions into your output file. Set `data-theme` on a wrapping div. Use the `.yas-phone` shell for mobile mocks.
- For Compose / production code work: read component names from `SSS-main-V2/app/src/main/java/ru/yasno/app/ui/components/Yasno*.kt` if attached; otherwise quote the spec from this skill's README and `colors_and_type.css`. Match token names exactly (`primary`, `surface-1`, `on-surface-var`, etc).
- For slides / marketing: use the brand mark from `assets/logo-mark.svg`, type from Golos Text via Google Fonts, the dark navy + electric green as the only brand colors. Keep imagery cool and editorial (no warm Instagram filters).

## What this skill does NOT know

- The current backend contract — `LinkedAccounts` Google/VK link/unlink, FCM push, avatar upload are not fully verified at runtime. Flag UI involving these as "planned / needs backend verification" rather than implying they work.
- `architecture/skeleton/**` in the codebase is not runtime — ignore it.
- `Routes.MESSAGES` is no longer in bottom navigation (replaced by `Routes.EVENT_CATALOG`). If a user asks to design "the messages tab," surface this fact and ask whether to design a top-bar entry point instead.

Always start by reading the README in full before producing artifacts.
