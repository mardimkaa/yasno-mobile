# ЯСНО — Figma Handoff Pack

Этот пакет — всё, что нужно дизайнеру с лицензией Figma, чтобы за пару часов собрать `.fig` файл по реализованной HTML-дизайн-системе.

## Что внутри проекта

| Что хотите делать | Куда смотреть |
|---|---|
| **Открыть живой Pan/Zoom канвас** со всеми артбордами | `ui_kits/android/index.html` |
| **Видеть всё одной длинной страницей** (плоский лист для PDF/печати) | `handoff/sheet.html` |
| **Сохранить лист как PDF** | Откройте `handoff/sheet.html` → `⌘/Ctrl + P` → **Save as PDF**. Получите ~75 страниц с подписями. |
| **Экспортировать отдельный артборд в PNG** | Откройте `ui_kits/android/index.html`, наведите на нужный артборд, кликните **⋯ kebab** → **Export PNG**. Это встроено в канвас. |
| **Дизайн-токены (цвет, тип, отступы)** | `colors_and_type.css` — все CSS-переменные. Дублирующая правда в Kotlin: `SSS-main-V2/app/src/main/java/ru/yasno/app/ui/theme/YasnoTheme.kt` + `YasnoDesignTokens.kt`. |
| **Compose-маппинг** | Внутри `ui_kits/android/index.html`, секция **«12 · Compose handoff»** (последний артборд). |
| **Брендовые ассеты** | `assets/logo-mark.svg`, `assets/logo-wordmark.svg`, `assets/icon-app.svg`. |

## Поэтапный план для дизайнера в Figma

### 1. Подготовка библиотеки

1. **Создать Figma-файл** `ЯСНО · Design System`.
2. **Подключить шрифт**: Golos Text (вся подсистема) — есть на Google Fonts.
3. **Подключить иконки**: Material Symbols Rounded — есть плагин `Material Symbols` в Figma Community.
4. **Завести Color Styles** из `colors_and_type.css`:
   - две темы — `Dark/*` и `Light/*` (Figma Variables, mode = Theme: Dark/Light)
   - группы: `Surface/*`, `On/*`, `Primary/*`, `Secondary/*`, `Error/*`, `Warning/*`, `Success/*`, `Info/*`, `Brand/Green`, `Brand/Navy`, `Category/Conference|Hackathon|Webinar|RoundTable|Masterclass`.
5. **Завести Text Styles** из той же CSS — display-l/s, headline, title-l/m, body-l/m/s, label-l/m/s.
6. **Завести Effect Styles** — shadow-1/2/3 (двойные, под dark/light).
7. **Завести Spacing/Radius числовые переменные** — `s-1..s-8`, `r-xs/sm/md/lg/xl/pill`.

### 2. Компоненты (создавать с Variants)

Порядок — от мелкого к крупному:

- **Avatar** — User (circle) / SNO (rounded square), 4 размера.
- **Button** — fill/tonal/outline/text/danger × default/pressed/disabled/loading × dense/regular.
- **IconButton** — default/tonal + badge.
- **Chip** — assist/filter/selected × dense/regular.
- **TextField** — idle/focus/error × outlined/filled + leading/trailing icons.
- **Card** — `surface-1` фон, 1px outline-soft, 16px radius. Базовый блок.
- **EventCard / SocialPostCard / SnoCard / ChatItem** — карточки с auto-layout.
- **CatGlyph** — 5 категорий × 3 размера.
- **TopAppBar** — small/large × с back/без back × с trailing actions.
- **BottomNavigation** — 4 items × variant active=Home/Events/SNO/Profile + badge override.
- **NavigationRail** — 4 items, для tablet.
- **FAB** — default/extended × primary/secondary.
- **EmptyState / ErrorState / LoadingState** — единые компоненты.
- **Snackbar / Dialog / BottomSheet**.

### 3. Страницы Figma

Скопируйте структуру из брифа — **12 страниц**:

```
00 Cover / Overview
01 Design System (styles + scales)
02 Components (variants showcase)
03 Auth & Onboarding
04 Home / Feed / Posts
05 Events
06 СНО
07 Messages
08 Profile & Settings
09 Search & Notifications
10 Moderation & Admin States
11 Compose Handoff
```

На каждой странице — артборды из соответствующей секции `handoff/sheet.html`. Имена кадров — по схеме `Feature / Screen / State / Theme` (например, `Events / EventDetail / Registered / Dark`).

### 4. Что НЕЛЬЗЯ менять при переносе

- **Bottom navigation — 4 пункта**, не 3 и не 5. Лента / События / СНО / Профиль. Messages не возвращать в nav.
- **Категорийные градиенты** — одинаковые в обеих темах (это якорь категории).
- **Аватары**: круг = человек, квадрат = СНО. Форма — сигнал.
- **Touch targets ≥ 48dp**.
- **Эмодзи** не используются как иконки. Только Material Symbols Rounded.
- **Брендовый зелёный (#00C853)** только в primary actions и в success-токенах. Не подмешивайте в категорийные градиенты.

### 5. Чек-лист завершённости (из брифа)

Дизайн готов, когда в Figma собраны:
- Все 17 priority screens (Home, EventCatalog, EventDetail, CreateEvent, SnoList, SnoDetail, SnoCabinet, SnoMembersManagement, Messages, Chat, Profile, PublicProfile, EditProfile, CreatePost, PostDetail, Notifications, Search) — есть в `sheet.html`.
- Все 15 secondary screens — есть в `sheet.html`.
- Все 9 SnoRelationState показаны на SnoDetail.
- Все 5 message states (sending / sent / delivered / error / read-only) показаны.
- Empty / loading / error состояния унифицированы.
- Light + Dark — равноценны.
- Tablet (NavigationRail) — Home + EventDetail минимум (в `sheet.html` есть).
- Compose-handoff таблица на странице `11`.

### 6. Что ВЫНЕСТИ из дизайна с пометкой «требует backend verification»

- **FCM push** — runtime аудит говорит, что уведомления работают через polling, не push.
- **Avatar upload в Register** — placeholder, не реализован.
- **Google/VK link/unlink в LinkedAccounts** — поведение на проде неподтверждено.
- **Group chat СНО** — частично planned, не runtime.

## Если хотите PNG-снимки отдельно

Я не могу программно экспортировать каждый артборд в отдельный PNG из этой среды. Два варианта:

1. **Откройте `ui_kits/android/index.html`** в любом браузере. У каждого артборда есть **⋯ kebab → Export PNG** — это родная функция канваса. 86 кликов = 86 PNG.
2. **Откройте `handoff/sheet.html`** → **Save as PDF** → дизайнер импортирует PDF в Figma (Figma умеет открывать PDF как vector source).

## Контакт-точки

- Все ссылки на исходники (codebase / briefs / Figma) — в корневом `README.md`.
- Все правила тона, иконографии, визуальных основ — там же.
- `SKILL.md` — стартер для Claude Code, если работа продолжится с AI-агентом.
