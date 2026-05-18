# ЯСНО — Design System

> Android-приложение для коммуникации **студенческих научных обществ (СНО)** в российских вузах.
> Mobile-first, Jetpack Compose / Material 3, поддержка светлой и тёмной темы как равноценных.

Этот репозиторий — **дизайн-система**, а не сам продукт. Здесь живут визуальные основы, токены, иконография и hi-fi UI-кит, чтобы любые новые экраны и материалы (mocks, лендинги, презентации, in-app фичи) собирались из одной и той же палитры без расхождений.

---

## Sources of truth

Эта дизайн-система собрана из четырёх внешних источников. Файлы не залиты сюда — но при необходимости их можно открыть отдельно:

| Источник | Что в нём | Доступ |
|---|---|---|
| **Android codebase** `SSS-main-V2/` | Kotlin + Jetpack Compose runtime. Канонические токены живут в `app/src/main/java/ru/yasno/app/ui/theme/YasnoTheme.kt` и `YasnoDesignTokens.kt`. Компоненты — `ui/components/Yasno*.kt`. | Локально через File System Access. |
| **Design briefs** `design/` | `DESIGN_REDESIGN_BRIEF.md`, `SCREEN_MAP_FOR_CLAUDE_DESIGN.md`, `SCREEN_CONTENT_SPEC.md`, скриншоты runtime. 34 активных Composable, 4-вкладочный bottom nav. | Локально через File System Access. |
| **Figma file** `prototype_design.fig` | Один frame (3656×915) — большой обзор кандидатов экранов. Не использовался как источник истины: пиксели расходятся с runtime, JSX псевдокод. | Импортирован как VFS. |
| **GitHub** [`mardimkaa/yasno-mobile`](https://github.com/mardimkaa/yasno-mobile) | Альтернативный ранний UI-репозиторий. Не загружался — оставлен ссылкой, чтобы кто-то мог углубиться вручную. | Внешняя ссылка. |
| **Project HTML mockup** `uploads/index (1).html` | **Главный визуальный источник** — полная дизайн-система в виде интерактивного HTML-канваса с 33 артбордами (login, лента, события, СНО, чаты, профиль, поиск, уведомления, модерация, compose hand-off) в обеих темах. | В этом проекте, скопирован в `ui_kits/android/index.html`. |

Когда документы расходятся — **главный источник** это runtime Android-кодбейз (`YasnoTheme.kt`); следом HTML-мокап; потом design briefs; Figma в последнюю очередь (псевдокод).

---

## Что внутри

```
.
├── README.md                  ← вы здесь
├── SKILL.md                   ← Agent-Skill-совместимый стартер для Claude Code
├── colors_and_type.css        ← все токены: цвет, тип, отступы, радиусы, тени
├── assets/                    ← логотипы и тонкие иконки бренда (см. ICONOGRAPHY)
├── fonts/                     ← (Golos Text грузится с Google Fonts; локальных файлов нет)
├── preview/                   ← карточки для вкладки Design System
└── ui_kits/
    └── android/
        ├── index.html         ← полный hi-fi мокап: 33 артборда, обе темы
        ├── README.md          ← как пользоваться кит-ом
        └── components/        ← извлечённые JSX-компоненты (Phone, BottomNav, Btn, …)
```

---

## Brand & product context

**ЯСНО** объединяет четыре функциональных контура для членов и руководителей СНО:

1. **Социальная лента** — mixed wall (посты + события), реакции, репосты, комментарии.
2. **Мероприятия** — каталог с фильтрами (категория / онлайн-офлайн / локация / теги), регистрация с динамической анкетой (включая СНИЛС/паспорт для очных), модерация заявок, ответственные за событие.
3. **СНО** — каталог сообществ, 9 состояний отношения user×СНО (NONE → SUBSCRIBER → PENDING → MEMBER → ADMIN → LEADER + blocked), админ-кабинет с 5 вкладками, передача владения.
4. **Сообщения** — direct + SNO chats + SNO_CONTACT с realtime WebSocket.

Плюс: профиль с 4 разделами, public profile, поиск (3 таба), уведомления, история активности, кейсы модерации.

**Stack:** Kotlin, Jetpack Compose, Material 3, MVVM, Hilt, Room, Retrofit/OkHttp, Coroutines/Flow, WorkManager, WebSocket. Backend: Kotlin/Ktor + PostgreSQL.

**Аудитория:** российские студенты 17–25 лет; интерфейс — русскоязычный по умолчанию, кириллица первого класса.

**Roles (system):** `guest`, `student`, `head`, `moderator`, `admin`. Роли внутри СНО: `MEMBER`, `ADMIN`, `LEADER`. Дизайн обязан явно различать состояния роли — без скрытых меню.

---

## Content fundamentals

### Тон
- **Деловой и доброжелательный, без сленга.** Студент-исследователь, а не школьник.
- Обращение на **«вы»** в системных сообщениях и формах: «Войти», «Введите email», «Что-то пошло не так. Проверьте соединение и попробуйте ещё раз». В push, snackbar, hero-баннерах допустимо «ты» — короче, теплее.
- Без восклицательных знаков в системных надписях. Восклицания — только если действительно поздравляем («Заявка одобрена», «Готово»).
- Глаголы — императив, короткие: «Войти», «Зарегистрироваться», «Вступить», «Подписаться», «Записаться», «Опубликовать». Не «Авторизоваться» / «Произвести регистрацию».

### Casing
- **Заголовки экранов** — sentence case, кириллица: «Профиль учёного», «Мероприятия», «Научные общества». Без точек в конце.
- **CTA кнопок** — sentence case с большой буквы первого слова: «Записаться на мероприятие», «Сохранить изменения».
- **Чипы / категории** — sentence case: «Конференция», «Хакатон», «Мастер-класс». Слова в обоих языках допустимы: «IT и Data Science», «PR и SMM».
- **CAPS** — почти не используем. Допустимо только для очень мелких label-caps стилей (`--t-label-s`, 11px, weight 600) — например, разделители секций «УЧАСТНИКИ», «АКТИВНОСТЬ». В body-копи — нет.

### Эмодзи
- **Не используются в системном UI.** В пользовательском контенте (посты, комментарии, чаты) — разрешены, как есть, рендерятся системным шрифтом. Не используйте эмодзи в иконках, ярлыках, статусах.

### Числа и даты
- Дата на карточке события: `20 мая · ср`, `до 18 мая`. Время: `18:00`, без AM/PM.
- Счётчики: `124 участника`, `12 / 30`, `+3` в чате (бейдж).
- Деньги — нет (приложение бесплатное).

### Сообщения об ошибках
- Что случилось → что делать. **Без техжаргона.** «Не удалось войти. Проверьте email и пароль.» (Не: «401 Unauthorized».)
- Валидация под полем: красный текст под input-ом, иконка в input — не нужна (поле и так подсвечено `--error`).

### Vibe
Современный, спокойный, **не агрессивный мобильный продукт**. Не «социалочка» с emoji-фейерверками, не enterprise-сухость. Цвет — навигационный (navy + electric green), вёрстка — воздушная, иконки — округлые. Должно быть приятно смотреть на длинную ленту посередине пары.

---

## Visual foundations

### Цвет
- **Бренд** — глубокий navy (`#0D1B2A`) как основная поверхность и electric green (`#00C853`) как primary action color. Это единственный «акцент» бренда; всё остальное — рабочие нейтральные/семантические.
- В **dark** primary становится `#00D45B` (чуть ярче для AA на тёмном); в **light** — `#00A845` (темнее для AA на белом). См. `colors_and_type.css`.
- **Категории событий** имеют закреплённые градиенты (Conference, Hackathon, Webinar, RoundTable, Masterclass). Градиент **одинаковый в обеих темах** — это якорь категории. Никогда не подмешивайте бренд-зелёный в категорийный градиент.
- **Семантика**: success = primary green, error = красный, warning = янтарный, info = голубой. Solid и `*-cont` (контейнер) для всех — фон контейнера + контрастный текст `--on-…-cont`.
- **На посторонние акценты (фиолетовый, розовый и т. д.) — табу**, кроме категорийных градиентов и аватаров пользователя.

### Тип
- **Golos Text** — единственный текстовый шрифт. Кириллица первого класса, нейтральный гротеск. Подключается с Google Fonts (см. CSS `@import`). Веса: 400 / 500 / 600 / 700.
- **Material Symbols Rounded** — единственное семейство иконок. Variable axes: `FILL` 0/1, `wght` 300–700, `opsz` 20–48.
- Шкала: `display`, `headline`, `title-l/m`, `body-l/m/s`, `label-l/m/s`. Никаких inline-размеров — всегда через `var(--t-*)` или соответствующий semantic alias.
- **Letter-spacing** на крупных заголовках — слегка отрицательный (`-0.01em`) для плотного look.
- **Никогда** не используем Inter, Roboto, San Francisco напрямую — только через fallback в `--font-sans` если Golos не загрузился.

### Spacing & layout
- **4dp base grid.** Шкала `s-1`…`s-8` = 4 / 8 / 12 / 16 / 20 / 24 / 32 / 48 px.
- Экранный padding по горизонтали: **16px**. Вертикальный gap между секциями: **24px**. Внутри карточки: 16px.
- Touch targets **≥ 48dp** (icon-button = 40dp с 4dp hit-area вокруг).
- **Sticky CTAs** (Записаться / Вступить / Опубликовать) на нижней панели pinned ровно над bottom nav (`bottom: 88px` — высота nav + 8px gap).
- **Bottom nav** — 64px высота, **скруглённая, отделена от края** на 8px (floating стиль). Active item подсвечен `secondary-cont` овалом-пилюлей (Material 3 navigation bar).

### Поверхности
- Иерархия `bg → surface → surface-1 (card) → surface-2 (input/elevated) → surface-3 (nav/dialog)` — каждая следующая чуть светлее в dark, чуть «холоднее» в light.
- **Карточки** — `surface-1` фон, `1px outline-soft` (а не shadow), радиус `--r-lg` (16px). Тень используется **только** для приподнятых элементов: bottom-nav (`shadow-2`), FAB (`shadow-3`), focus overlay (`shadow-3`).
- **Inputs** — `surface-2` фон, без бордера в idle, `1px primary` при фокусе, `1px error` в ошибке. Радиус `--r-md` (12px).

### Бэкграунды и фоны
- Никаких полноэкранных hero-изображений, никаких декоративных паттернов. Фон — однородный `--bg`.
- **Категорийные градиенты** живут на: hero-карточках событий, аватарных «значках» категории (`cat-glyph`), небольшой 4px-stripe-полоске у карточки. Не на больших площадях.
- **Аватар пользователя** — radial/linear gradient inside круга, инициалы белым (см. `Avatar` компонент). У СНО — квадрат со скруглением (визуально отличить «человек» vs «сообщество»).

### Скругления — последовательность
- `--r-xs` 4 — мелкие чипы-метки, бейджи.
- `--r-sm` 8 — иконки в строке, маленькие лейблы.
- `--r-md` 12 — input, button (default — pill, но плотные actions могут быть `md`).
- `--r-lg` 16 — карточки, секции.
- `--r-xl` 24 — bottom-sheet, large modal, секционные блоки.
- `--r-pill` 999 — кнопки, чипы.

### Тени
- Двухтемная **scale of three**: `--shadow-1` / `-2` / `-3`. На dark тени глубже и контрастнее (видны на navy), на light — мягкие, синеватые.
- **Не используем inner shadow** (Material 3 предпочитает state-layer и tonal elevation).
- Outline-soft (`1px solid var(--outline-soft)`) — это **«тень для плоских поверхностей»**: делает карточки отделимыми без drop-shadow.

### Анимации
- **Стандарт Material 3 motion** — короткие, без bounce. Easing: `cubic-bezier(.2, 0, 0, 1)` (standard) / `cubic-bezier(.3, 0, .8, .15)` (accelerate) / `cubic-bezier(.05, .7, .1, 1)` (decelerate).
- Длительности: 100 / 200 / 300 / 500 / 700 ms. Большинство переходов — **200ms**.
- **Hover / press** на mobile почти не существуют. На touch:
  - **Pressed state** — фон элемента темнеет на ~6% (`state-layer` Material 3). Без shrink, без бордеров.
  - **Ripple** — стандартный compose ripple, не имитируется в HTML.
- **Loading** — `.skeleton` shimmer (1.4s linear infinite), не спиннер для контента (спиннер только в кнопках).

### Прозрачность и блюр
- **Не используется** на основных поверхностях. Никакого `backdrop-filter: blur` на стенке экрана.
- Допустимо: `scrim` (полупрозрачный `rgba(4,10,18,.7)` в dark, `rgba(20,35,60,.45)` в light) — за модалом, за bottom-sheet'ом.

---

## Iconography

**Единственная иконотека: Material Symbols Rounded** (Variable Font, weight 400 default, FILL 0).

- Грузится с Google Fonts (см. `@import` в `colors_and_type.css`).
- Подключение в HTML: класс `.ms` плюс текстовый ligature: `<span class="ms">event</span>`.
- Размеры через модификаторы: `.ms` 24px (default), `.ms.sm` 20px, `.ms.lg` 28px, `.ms.xl` 36px.
- **FILL** — заполненная вариация для active states (active bottom-nav item, выбранная категория). Через `.ms.fill` или `font-variation-settings: 'FILL' 1, 'wght' 500`.

### Эмодзи как иконки
- **Не используются.** Никогда не подменяйте `Material Symbols` эмодзи (✅ ⚠️ 🔔 и т. д.) — это сразу читается как «прототип в фигме».

### SVG-логотипы
В `assets/` лежат тонкие brand-маркеры:
- `logo-mark.svg` — буква «Я» с зелёной акцент-точкой (тот же mark, что в bundler-thumbnail).
- `logo-wordmark.svg` — `ЯСНО` + mark.
- `icon-app.svg` — square 1024 — для placeholder app-иконки.

Все остальные иконки в продукте — **из Material Symbols Rounded**. Никаких отдельных SVG-иконок не плодим.

### Аватары
- **Пользователь** — круг (`border-radius: 999px`), gradient + инициалы белым (см. `--YasnoAvatar*` в Compose-коде).
- **СНО** — квадрат со скруглением (`border-radius: 12px` для default size). Чтобы человека от сообщества можно было отличить **по форме**, а не по контенту.

---

## How to use this design system

1. **Quick mock / лендинг / презентация** — `@import` `colors_and_type.css`, добавьте `<div data-theme="dark">` (или `light`) и используйте семантические переменные. См. `ui_kits/android/index.html` как реферéнс паттернов.
2. **Новый Android-экран** — повторите вёрстку из `ui_kits/android/index.html` (нужный артборд), извлеките имена `Yasno*` Material-3 component-ов из `SSS-main-V2/app/src/main/java/ru/yasno/app/ui/components/`, держитесь токенов из `YasnoTheme.kt`.
3. **Расширение системы** — добавляйте новые компоненты сначала в `ui_kits/android/index.html`, потом синхронизируйте имена и токены с Compose-кодом. Не вводите новые цвета / гарнитуры / радиусы без согласования.
4. **Compose hand-off** — `ui_kits/android/index.html` содержит секцию `ImplNotes` с маппингом HTML-классов на Material 3 Composable.

---

## Roadmap / known gaps

- **Шрифтовые файлы** не залиты локально — Golos Text идёт с Google Fonts. Если нужен оффлайн / лицензированный набор (приложение в Play Store) — попросите дизайнера выгрузить TTF/WOFF2 от @yandex/Golos.
- **mardimkaa/yasno-mobile** на GitHub не загружен — для углубления откройте репозиторий вручную.
- **Light theme** в продакшен-Android-коде существует, но runtime скриншоты — только dark. Light-варианты в `ui_kits/android/index.html` — проектные, требуют валидации на устройстве.
- **Tablet/Expanded** покрыт двумя ключевыми экранами (Home + EventDetail split-view с NavigationRail). Адаптация для остальных экранов пока не нарисована.
- **Realtime индикаторы** для SNOChat (group): typing/connecting/disconnected banner — пока не визуализированы. В DirectChat (1-на-1) online/read markers уже есть.
- **VersionConflict banner** (concurrent edits) — паттерн описан в брифе, в ките пока нет.

---

## Index — что куда смотреть

| Хочу… | Открыть |
|---|---|
| Все цвета, тип, отступы, радиусы | `colors_and_type.css` + cards in `preview/` |
| Все экраны в одном живом канвасе | `ui_kits/android/index.html` |
| Извлечённые React-компоненты | `ui_kits/android/components/` |
| Логотип, app icon | `assets/` |
| Список runtime-экранов и сценариев | `design/SCREEN_MAP_FOR_CLAUDE_DESIGN.md` (внешний — см. Sources) |
| Roles, permissions, business rules | `SSS-main-V2/docs/product/` (внешний — см. Sources) |
| Compose mapping | `ui_kits/android/index.html` секция «Compose-handoff» |
| Запустить как Agent Skill | `SKILL.md` |
