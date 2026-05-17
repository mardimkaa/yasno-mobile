# UI Audit

Дата аудита: 2026-05-07.

## Краткий вывод

Исходная постановка говорит про XML-вьюшки и `res/layout/*.xml`, но в текущем проекте UI реализован на Jetpack Compose. Каталога `app/src/main/res/layout` нет, `values-night/colors.xml` нет, `values/dimens.xml` тоже нет. XML-тема используется только для window/splash chrome, а фактическая палитра UI находится в `app/src/main/java/ru/yasno/app/ui/theme/YasnoTheme.kt`.

Главная проблема UI-слоя подтверждается: spacing и размеры задаются хардкодом в Compose. В `app/src/main/java/ru/yasno/app/ui` найдено 77 Kotlin-файлов и 43 уникальных `dp`-значения. Наиболее частые: `12.dp` - 202, `8.dp` - 193, `20.dp` - 149, `16.dp` - 97, `10.dp` - 78, `4.dp` - 74, `6.dp` - 67.

## 1. Отступы и spacing

### Наличие spacing-токенов

| Проверка | Статус | Комментарий |
|---|---:|---|
| `app/src/main/res/layout` | нет | XML layout-файлов нет, поэтому аудит сделан по Compose UI. |
| `app/src/main/res/values/dimens.xml` | нет | Ресурсных spacing-токенов нет. |
| Compose spacing object / design token | не найден | В `ui/theme` есть цвета и типографика, но нет централизованных spacing/radius/elevation токенов. |
| Использование `@dimen` | не найдено | В UI-слое не используется ресурсная сетка отступов. |

### Уникальные hardcoded `dp` значения

Подсчёт включает все `N.dp` в Compose UI: padding, spacing, size, radius, elevation, width/height/minHeight и похожие размеры. Поэтому значения вроде `480.dp` или `520.dp` чаще относятся к ширине/высоте, а не к spacing.

| Значение | Частота | Файлов | Файлы |
|---:|---:|---:|---|
| `0.dp` | 3 | 3 | MessagesScreen.kt, NotificationsScreen.kt, WallSection.kt |
| `1.dp` | 11 | 6 | CreateSnoScreen.kt, HomeScreen.kt, SearchScreen.kt, SnoDetailScreen.kt, SnoMembersManagementScreen.kt, SocialPostCard.kt |
| `2.dp` | 48 | 25 | ActivityHistoryScreen.kt, ActivityTimelineSection.kt, ChangePasswordScreen.kt, CreateEventScreen.kt, CreatePostScreen.kt, CreateSnoScreen.kt, EditProfileScreen.kt, EventDetailScreen.kt, ForgotPasswordScreen.kt, HomeScreen.kt, LoginScreen.kt, MessagesScreen.kt, NotificationsScreen.kt, PostDetailScreen.kt, ProfileScreen.kt, RegisterScreen.kt, ResetPasswordConfirmScreen.kt, SearchScreen.kt, SettingsScreen.kt, SnoCabinetScreen.kt, SnoDetailScreen.kt, SnoListScreen.kt, SnoMembersManagementScreen.kt, SocialPostCard.kt, UniversityDropdown.kt |
| `3.dp` | 4 | 4 | EventCatalogScreen.kt, EventDetailScreen.kt, EventHeroCard.kt, MessagesScreen.kt |
| `4.dp` | 74 | 23 | ChangePasswordScreen.kt, CreateEventScreen.kt, CreateSnoScreen.kt, EventCatalogScreen.kt, EventDetailScreen.kt, EventHeroCard.kt, EventStatusBadge.kt, HomeScreen.kt, LoginScreen.kt, MessagesScreen.kt, NotificationsScreen.kt, PostDetailScreen.kt, PostMediaViewerScreen.kt, ProfileScreen.kt, PublicProfileScreen.kt, RegisterScreen.kt, ResetPasswordConfirmScreen.kt, SearchScreen.kt, SnoCabinetScreen.kt, SnoDetailScreen.kt, SnoListScreen.kt, SocialPostCard.kt, UniversityDropdown.kt |
| `5.dp` | 3 | 2 | SnoListScreen.kt, WallItemCard.kt |
| `6.dp` | 67 | 15 | CreateEventScreen.kt, CreatePostScreen.kt, CreateSnoScreen.kt, EventCatalogScreen.kt, EventDetailScreen.kt, EventHeroCard.kt, HomeScreen.kt, MessagesScreen.kt, PostMediaViewerScreen.kt, SnoDetailScreen.kt, SnoListScreen.kt, SnoMembersManagementScreen.kt, SocialContentCards.kt, SocialPostCard.kt, UniversityDropdown.kt |
| `7.dp` | 1 | 1 | ActivityTimelineSection.kt |
| `8.dp` | 193 | 33 | ActivityTimelineSection.kt, ChangePasswordScreen.kt, CreateEventScreen.kt, CreatePostScreen.kt, CreateSnoScreen.kt, EditPostScreen.kt, EditProfileScreen.kt, EventCatalogScreen.kt, EventDetailScreen.kt, EventHeroCard.kt, EventStatusBadge.kt, HomeScreen.kt, LoginScreen.kt, MessagesScreen.kt, ModerationCaseScreen.kt, NotificationsScreen.kt, OnboardingScreen.kt, PostDetailScreen.kt, PostMediaViewerScreen.kt, ProfileScreen.kt, PublicProfileScreen.kt, RegisterScreen.kt, ResetPasswordConfirmScreen.kt, SearchScreen.kt, SettingsScreen.kt, SnoCabinetScreen.kt, SnoDetailScreen.kt, SnoListScreen.kt, SnoMembersManagementScreen.kt, SnoPeopleScreen.kt, SocialContentCards.kt, SocialPostCard.kt, WallSection.kt |
| `10.dp` | 78 | 20 | ActivityTimelineSection.kt, CreatePostScreen.kt, CreateSnoScreen.kt, EventCatalogScreen.kt, EventDetailScreen.kt, EventHeroCard.kt, HomeScreen.kt, MessagesScreen.kt, OnboardingScreen.kt, PostDetailScreen.kt, ProfileScreen.kt, PublicProfileScreen.kt, SettingsScreen.kt, SnoCabinetScreen.kt, SnoDetailScreen.kt, SnoListScreen.kt, SnoMembersManagementScreen.kt, SnoPeopleScreen.kt, SocialContentCards.kt, SocialPostCard.kt |
| `12.dp` | 202 | 33 | ActivityHistoryScreen.kt, AuthScreenPreviews.kt, ChangePasswordScreen.kt, CreateEventScreen.kt, CreatePostScreen.kt, CreateSnoScreen.kt, EditPostScreen.kt, EventCatalogScreen.kt, EventDetailScreen.kt, EventHeroCard.kt, ForgotPasswordScreen.kt, HomeScreen.kt, LoginScreen.kt, MessagesScreen.kt, ModerationCaseScreen.kt, NotificationsScreen.kt, PostDetailScreen.kt, ProfileScreen.kt, ProfileSectionScreen.kt, PublicProfileScreen.kt, RegisterScreen.kt, ResetPasswordConfirmScreen.kt, SearchScreen.kt, SettingsScreen.kt, SnoCabinetScreen.kt, SnoDetailScreen.kt, SnoListScreen.kt, SnoMembersManagementScreen.kt, SnoPeopleScreen.kt, SocialContentCards.kt, SocialPostCard.kt, UniversityDropdown.kt, WallSection.kt |
| `14.dp` | 50 | 16 | ActivityTimelineSection.kt, CreateEventScreen.kt, EditProfileScreen.kt, EventCatalogScreen.kt, EventDetailScreen.kt, EventHeroCard.kt, MessagesScreen.kt, ModerationCaseScreen.kt, PostDetailScreen.kt, ProfileScreen.kt, PublicProfileScreen.kt, SettingsScreen.kt, SnoCabinetScreen.kt, SnoMembersManagementScreen.kt, SocialContentCards.kt, SocialPostCard.kt |
| `16.dp` | 97 | 31 | ActivityHistoryScreen.kt, ActivityTimelineSection.kt, ChangePasswordScreen.kt, CreateEventScreen.kt, CreateSnoScreen.kt, EditPostScreen.kt, EditProfileScreen.kt, EventCatalogScreen.kt, EventDetailScreen.kt, EventHeroCard.kt, ForgotPasswordScreen.kt, HomeScreen.kt, LoginScreen.kt, MessagesScreen.kt, ModerationCaseScreen.kt, NotificationsScreen.kt, OnboardingScreen.kt, ProfileScreen.kt, ProfileSectionScreen.kt, RegisterScreen.kt, ResetPasswordConfirmScreen.kt, ScreenStates.kt, SearchScreen.kt, SettingsScreen.kt, SnoCabinetScreen.kt, SnoDetailScreen.kt, SnoListScreen.kt, SnoMembersManagementScreen.kt, SnoPeopleScreen.kt, UniversityDropdown.kt, WallSection.kt |
| `18.dp` | 20 | 11 | CreatePostScreen.kt, CreateSnoScreen.kt, EditProfileScreen.kt, EventDetailScreen.kt, HomeScreen.kt, MessagesScreen.kt, NotificationsScreen.kt, PublicProfileScreen.kt, SnoCabinetScreen.kt, SnoDetailScreen.kt, SocialContentCards.kt |
| `20.dp` | 149 | 28 | ActivityHistoryScreen.kt, ActivityTimelineSection.kt, ChangePasswordScreen.kt, CreateEventScreen.kt, CreatePostScreen.kt, CreateSnoScreen.kt, EditPostScreen.kt, EditProfileScreen.kt, EventCatalogScreen.kt, EventDetailScreen.kt, EventHeroCard.kt, HomeScreen.kt, MessagesScreen.kt, ModerationCaseScreen.kt, NotificationsScreen.kt, PostDetailScreen.kt, ProfileScreen.kt, ProfileSectionScreen.kt, PublicProfileScreen.kt, RegisterScreen.kt, ResetPasswordConfirmScreen.kt, SearchScreen.kt, SettingsScreen.kt, SnoDetailScreen.kt, SnoListScreen.kt, SnoMembersManagementScreen.kt, UniversityDropdown.kt, WallItemCard.kt |
| `22.dp` | 5 | 4 | ActivityHistoryScreen.kt, ActivityTimelineSection.kt, NotificationsScreen.kt, SettingsScreen.kt |
| `24.dp` | 48 | 21 | ChangePasswordScreen.kt, CreateEventScreen.kt, CreatePostScreen.kt, CreateSnoScreen.kt, EditPostScreen.kt, EventCatalogScreen.kt, EventDetailScreen.kt, ForgotPasswordScreen.kt, LoginScreen.kt, MessagesScreen.kt, NotificationsScreen.kt, OnboardingScreen.kt, ProfileScreen.kt, ProfileSectionScreen.kt, RegisterScreen.kt, ResetPasswordConfirmScreen.kt, SettingsScreen.kt, SnoDetailScreen.kt, SnoListScreen.kt, SocialPostCard.kt, WallSection.kt |
| `26.dp` | 6 | 4 | AuthScreenPreviews.kt, ForgotPasswordScreen.kt, LoginScreen.kt, RegisterScreen.kt |
| `28.dp` | 3 | 3 | AuthScreenPreviews.kt, ForgotPasswordScreen.kt, SearchScreen.kt |
| `32.dp` | 22 | 10 | AuthScreenPreviews.kt, EventDetailScreen.kt, ForgotPasswordScreen.kt, LoginScreen.kt, MessagesScreen.kt, OnboardingScreen.kt, RegisterScreen.kt, ScreenStates.kt, SnoCabinetScreen.kt, SnoDetailScreen.kt |
| `36.dp` | 5 | 5 | EventDetailScreen.kt, MessagesScreen.kt, NotificationsScreen.kt, ResetPasswordConfirmScreen.kt, SnoDetailScreen.kt |
| `38.dp` | 2 | 2 | EventDetailScreen.kt, HomeScreen.kt |
| `40.dp` | 11 | 9 | AuthScreenPreviews.kt, HomeScreen.kt, LoginScreen.kt, OnboardingScreen.kt, ProfileScreen.kt, SearchScreen.kt, SnoDetailScreen.kt, SocialPostCard.kt, WallSection.kt |
| `42.dp` | 4 | 3 | SnoMembersManagementScreen.kt, SnoPeopleScreen.kt, SocialContentCards.kt |
| `44.dp` | 3 | 3 | EventDetailScreen.kt, MessagesScreen.kt, SnoDetailScreen.kt |
| `46.dp` | 3 | 2 | ProfileScreen.kt, SnoDetailScreen.kt |
| `48.dp` | 17 | 13 | ChangePasswordScreen.kt, CreateEventScreen.kt, CreatePostScreen.kt, CreateSnoScreen.kt, EditProfileScreen.kt, EventCatalogScreen.kt, HomeScreen.kt, MessagesScreen.kt, OnboardingScreen.kt, ResetPasswordConfirmScreen.kt, ScreenStates.kt, SettingsScreen.kt, SnoDetailScreen.kt |
| `52.dp` | 8 | 6 | AuthScreenPreviews.kt, EventDetailScreen.kt, ForgotPasswordScreen.kt, LoginScreen.kt, RegisterScreen.kt, SnoListScreen.kt |
| `56.dp` | 2 | 2 | MessagesScreen.kt, YasnoAvatar.kt |
| `64.dp` | 3 | 3 | MessagesScreen.kt, PublicProfileScreen.kt, SnoCabinetScreen.kt |
| `72.dp` | 3 | 3 | EditProfileScreen.kt, ProfileScreen.kt, SnoDetailScreen.kt |
| `80.dp` | 2 | 2 | LoginScreen.kt, RegisterScreen.kt |
| `100.dp` | 1 | 1 | OnboardingScreen.kt |
| `120.dp` | 1 | 1 | EventCatalogScreen.kt |
| `128.dp` | 1 | 1 | MessagesScreen.kt |
| `160.dp` | 1 | 1 | EventCatalogScreen.kt |
| `180.dp` | 2 | 2 | CreatePostScreen.kt, EventDetailScreen.kt |
| `220.dp` | 1 | 1 | EditPostScreen.kt |
| `240.dp` | 1 | 1 | SnoDetailScreen.kt |
| `280.dp` | 1 | 1 | EventDetailScreen.kt |
| `320.dp` | 2 | 2 | EventCatalogScreen.kt, EventHeroCard.kt |
| `360.dp` | 1 | 1 | CreatePostScreen.kt |
| `480.dp` | 3 | 3 | ForgotPasswordScreen.kt, LoginScreen.kt, RegisterScreen.kt |
| `520.dp` | 1 | 1 | EventDetailScreen.kt |

### Вывод по spacing

Spacing-сетка фактически есть только как привычка использовать часто повторяющиеся `8/12/16/20/24.dp`, но она не оформлена как API. При этом рядом с базовой сеткой много промежуточных значений: `5.dp`, `6.dp`, `7.dp`, `10.dp`, `14.dp`, `18.dp`, `22.dp`, `26.dp`, `28.dp`, `38.dp`, `42.dp`, `44.dp`, `46.dp`, `52.dp`. Это и даёт визуальный разнобой: разные карточки, бейджи, формы и секции используют близкие, но не одинаковые отступы и радиусы.

Самые проблемные зоны по концентрации значений: `EventDetailScreen.kt`, `EventCatalogScreen.kt`, `CreateEventScreen.kt`, `ProfileScreen.kt`, `SnoDetailScreen.kt`, `SocialContentCards.kt`, `SocialPostCard.kt`, `EventHeroCard.kt`.

## 2. Тёмная тема и цвета

### XML resources

| Файл | Наблюдение |
|---|---|
| `app/src/main/res/values/colors.xml` | Есть только `yasno_light_background = #FFF5F7FA` и `yasno_dark_background = #FF0D1B2A`. |
| `app/src/main/res/values-night/colors.xml` | Отсутствует. Сравнить light/dark color resources напрямую невозможно. |
| `app/src/main/res/values/themes.xml` | Light XML-тема задаёт transparent status/nav bars, `windowLightStatusBar=true`, `windowBackground=@color/yasno_light_background`. |
| `app/src/main/res/values-night/themes.xml` | Night XML-тема задаёт transparent status/nav bars, `windowLightStatusBar=false`, `windowBackground=@color/yasno_dark_background`. |

Чисто-чёрного XML-фона `#000000` не найдено. Dark window background `#FF0D1B2A` не чисто чёрный и совпадает с `YasnoDarkNavy` в Compose-теме.

### Compose theme

Основная тема задана в `YasnoTheme.kt`. Dark scheme использует:

| Роль | Значение |
|---|---|
| `background` | `YasnoDarkNavy` / `0xFF0D1B2A` |
| `surface` | `YasnoDarkSurface` / `0xFF1B2838` |
| `surfaceVariant` | `0xFF253545` |
| `primary` | `YasnoGreen` / `0xFF00C853` |
| `onBackground`, `onSurface` | `YasnoWhite` / `0xFFFFFFFF` |

Dark palette в целом не ломается на уровне `MaterialTheme.colorScheme`: базовый фон не чёрный, surface отделён от background, роли Material3 заполнены. Риск не в самой теме, а в локальных hardcoded цветах внутри экранов.

### Hardcoded цвета вне темы

| Цвет | Частота | Файлов | Файлы |
|---|---:|---:|---|
| `Color.White` | 24 | 6 | EventHeroCard.kt, EventStatusBadge.kt, SocialPostCard.kt, EventCatalogScreen.kt, EventDetailScreen.kt, PostMediaViewerScreen.kt |
| `Color.Black` | 22 | 6 | EventHeroCard.kt, EventStatusBadge.kt, SocialPostCard.kt, EventCatalogScreen.kt, EventDetailScreen.kt, PostMediaViewerScreen.kt |
| `Color.Transparent` | 17 | 8 | EventHeroCard.kt, SocialPostCard.kt, AuthScreenPreviews.kt, ForgotPasswordScreen.kt, LoginScreen.kt, RegisterScreen.kt, EventCatalogScreen.kt, EventDetailScreen.kt |
| `Color(0xFFFFA726)` | 6 | 3 | EventHeroCard.kt, EventCatalogScreen.kt, EventDetailScreen.kt |
| `Color(0xFFEF5350)` | 5 | 3 | EventHeroCard.kt, EventCatalogScreen.kt, EventDetailScreen.kt |
| `Color(0xFF2E7D32)` | 1 | 1 | EventStatusBadge.kt |
| `Color(0xFF42A5F5)` | 1 | 1 | EventDetailScreen.kt |
| `Color(0xFFE53935)` | 1 | 1 | EventStatusBadge.kt |
| `Color(0xFFFFA000)` | 1 | 1 | RegisterScreen.kt |

### Рискованные места для dark mode

| Файл | Риск | Комментарий |
|---|---|---|
| `PostMediaViewerScreen.kt` | высокий | Использует `Color.Black` как полноэкранный фон и `Color.White` для текста/иконок. Для media viewer это может быть намеренно, но это отдельная чёрная поверхность вне `colorScheme.background/surface`. |
| `EventHeroCard.kt` | средний | Много `Color.White`/`Color.Black` в overlay, бейджах и градиентных hero-блоках. Вероятно, часть оправдана поверх изображения, но цвета не связаны с Material roles. |
| `EventCatalogScreen.kt` | средний | Похоже дублирует hero/card overlay-логику из `EventHeroCard.kt`: те же белые плашки, чёрный текст, чёрный overlay, status colors. Риск рассинхронизации и неодинаковой dark-поведенческой модели. |
| `EventDetailScreen.kt` | средний | Есть прямые white/black overlay и hardcoded status/action colors. Для dark темы визуально может быть нормально, но роли `error`, `tertiary`, `primary`, `surfaceVariant` используются непоследовательно. |
| `EventStatusBadge.kt` | средний | Использует прямые красный/зелёный и black/white overlay. Лучше иметь единый status palette/token, иначе бейджи в разных местах будут отличаться. |
| `RegisterScreen.kt` | низкий/средний | `Color(0xFFFFA000)` для password strength/status без привязки к theme roles. |

XML-вьюшек с `android:background="#FFFFFF"` или похожими прямыми цветами в `res/layout` нет, потому что XML layout-файлов нет. В ресурсах прямой `#FFFFFF` найден только в `ic_launcher_background.xml`, это launcher asset, а не UI surface.

## 3. Блоки и секции

### Повторяющиеся типы блоков

| Тип блока | Вхождений | Файлов | Вариативность |
|---|---:|---:|---|
| Карточки (`Card`, `ElevatedCard`, `OutlinedCard`) | 48 | 21 | Высокая: разные radius, padding, elevation, containerColor, иногда прозрачные cards поверх hero/media. |
| Списки (`LazyColumn`) | 21 | 16 | Средняя: чаще всего используются content padding `20/12/16.dp` и spacing `8/10/12.dp`, но единого list scaffold нет. |
| Горизонтальные списки (`LazyRow`) | 11 | 4 | Средняя: встречаются в каталоге, сообщениях, SNO detail/list. |
| Section-like symbols | 143 | 17 | Высокая: секции есть как отдельные компоненты и как локальные функции внутри экранов. |
| Header-like symbols | 72 | 10 | Высокая: заголовки секций реализуются разными локальными composable и layout-подходами. |
| Badge-like symbols | 62 | 7 | Высокая: бейджи/статусы/чипы используют разные формы, цвета и padding. |
| Формы (`TextField`, `OutlinedTextField`) | 31 | 19 | Высокая: auth использует filled TextField с transparent indicator, остальные экраны в основном OutlinedTextField. |
| Info-like blocks | 47 | 9 | Средняя/высокая: инфо-плашки есть в event/profile/moderation/social, но единый компонент не прослеживается. |
| LoadingState | 19 | 17 | Низкая: есть общий `ScreenStates.kt`, переиспользование хорошее. |
| ErrorState | 20 | 17 | Низкая: есть общий `ScreenStates.kt`, переиспользование хорошее. |
| EmptyState | 18 | 13 | Низкая/средняя: общий компонент есть, но локальные empty/info блоки всё равно встречаются. |

### Карточки

Карточки встречаются в 21 файле и имеют минимум 5 визуальных семейств:

| Семейство | Где встречается | Проблема |
|---|---|---|
| Обычные surface cards | ActivityTimelineSection.kt, ProfileScreen.kt, SettingsScreen.kt, SnoMembersManagementScreen.kt и др. | В целом нормальны, но radius/padding различаются. |
| Feed/social cards | SocialPostCard.kt, SocialContentCards.kt, WallSection.kt, HomeScreen.kt | Разная плотность контента, разные overlay и media treatment. |
| Event cards / hero cards | EventHeroCard.kt, EventCatalogScreen.kt, EventDetailScreen.kt | Сильное дублирование визуальной логики и цветов. |
| Form cards / auth containers | LoginScreen.kt, RegisterScreen.kt, ForgotPasswordScreen.kt, ResetPasswordConfirmScreen.kt | Близкая структура, но много локальных hardcoded размеров `26/28/32/40/52/80/480.dp`. |
| Status/info cards | EventStatusBadge.kt, ModerationCaseScreen.kt, SnoMembersManagementScreen.kt | Цвета и severity treatment заданы локально. |

Радиусы также разнородны: `RoundedCornerShape(12.dp)` доминирует, но рядом используются `8`, `10`, `14`, `16`, `18`, `20`, `24`, `26.dp`, а также малые `2/3/6.dp` для внутренних элементов. Самый заметный разнобой: карточки событий, SNO/detail-management карточки и social/feed блоки.

### Списки

Списки есть в 16 файлах через `LazyColumn` и в 4 файлах через `LazyRow`. Повторяется паттерн `contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp)` и `Arrangement.spacedBy(8/10/12.dp)`, но он не вынесен в общий list scaffold. Поэтому экраны визуально близки, но не гарантированно совпадают.

Проблемные зоны: `EventCatalogScreen.kt`, `SnoListScreen.kt`, `MessagesScreen.kt`, `HomeScreen.kt`, `ProfileScreen.kt`.

### Заголовки секций

Header/Section-like символы встречаются широко: 72 header-like и 143 section-like вхождения. Есть отдельные компоненты (`ActivityTimelineSection`, `WallSection`), но во многих экранах секции собраны локально.

Проблема не в количестве, а в отсутствии одного контракта для section header: разные отступы сверху/снизу, разные горизонтальные padding, разные action rows и разные card wrappers.

### Инфо-плашки и состояния

`LoadingState`, `ErrorState`, `EmptyState` централизованы в `ScreenStates.kt` и хорошо переиспользуются. Это самая стабильная часть UI-блоков.

Инфо-плашки и статусные блоки вне `ScreenStates.kt` более разнородны: встречаются в create/event/profile/moderation/social сценариях, часто с локальным `Card`, `surfaceVariant.copy(alpha = ...)`, `errorContainer.copy(alpha = ...)` или прямыми status colors.

### Формы

Формы встречаются в 19 файлах. Видно две конкурирующие реализации:

| Вариант | Где | Комментарий |
|---|---|---|
| Filled `TextField` с `TextFieldDefaults.colors`, `focusedIndicatorColor = Color.Transparent` | AuthScreenPreviews.kt, ForgotPasswordScreen.kt, LoginScreen.kt, RegisterScreen.kt, EventCatalogScreen.kt | Используется для auth/search-style полей. |
| `OutlinedTextField` с `OutlinedTextFieldDefaults.colors` | CreateEventScreen.kt, CreateSnoScreen.kt, EventDetailScreen.kt, ChangePasswordScreen.kt, SearchScreen.kt, SnoListScreen.kt и др. | Используется для форм и фильтров, но цвета/shape/padding задаются локально. |

Самый сильный разнобой: auth screens против create/edit/search/profile forms. Для пользователя это выглядит как разные дизайн-системы внутри одного приложения.

## Самые проблемные зоны

1. `EventCatalogScreen.kt`, `EventDetailScreen.kt`, `EventHeroCard.kt`: много дублированной hero/event-card логики, прямые white/black overlays, hardcoded status colors, большое количество `dp`.
2. `SocialContentCards.kt`, `SocialPostCard.kt`, `WallSection.kt`: feed/social карточки имеют собственную плотность, media overlays и spacing.
3. `CreateEventScreen.kt`, `CreatePostScreen.kt`, `EditPostScreen.kt`: формы и media sections используют много локальных размеров и специальных высот.
4. `ProfileScreen.kt`, `PublicProfileScreen.kt`, `SettingsScreen.kt`, `SnoDetailScreen.kt`: секции и карточки похожи по смыслу, но собраны разными локальными паттернами.
5. Auth screens: визуально целостны между собой, но используют отдельную filled-field модель и крупные фиксированные размеры, которые не согласованы с остальными формами.

## Итог

Проект уже использует Material3 roles в основной теме и большинстве базовых surfaces, поэтому тёмная тема не ломается системно. Основной долг UI-слоя - отсутствие токенов и унифицированных компонентов для spacing, radius, карточек, section headers, badges и form fields. Из-за этого похожие блоки выглядят близко, но не одинаково, а локальные hardcoded цвета усложняют поддержку dark mode.
