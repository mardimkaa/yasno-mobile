# Android Device Compatibility Audit — ЯСНО (SSS)

> **Date**: 2026-03-25
> **Scope**: All Android source, Gradle configs, Compose UI, resources, navigation, DI, ProGuard
> **minSdk**: 24 (Android 7.0) | **targetSdk**: 35 (Android 15)

---

## Краткое резюме

Приложение построено на Jetpack Compose + Material3, что даёт хорошую базу для совместимости. Однако есть **системные проблемы**, которые затронут значительную часть устройств:

1. **LoginScreen не скроллится** — на маленьких экранах и при увеличенном шрифте контент выходит за пределы экрана
2. **Hardcoded `Color.White` / `Color.Black`** в ~15 местах — ломает light theme
3. **Фиксированные ширины карточек (300.dp)** — обрезаются на узких экранах
4. **`security-crypto:1.1.0-alpha06`** — крашит на устройствах с битым Keystore
5. **8 Firebase SDK** в APK без использования — +15–20 МБ к размеру, потенциальные crash'и
6. **Нет адаптивной вёрстки** для планшетов и складных устройств
7. **Нет RTL / i18n** — только русский язык, hardcoded строки в коде

---

## HIGH — Crash / Невозможность пользования

### H1. LoginScreen не скроллится
**Файл**: `LoginScreen.kt:87-228`

`Column` без `verticalScroll`. При fontScale > 1.3 или на экранах < 5" кнопка регистрации уходит за пределы экрана. При открытой клавиатуре (`adjustResize`) содержимое ещё больше сжимается.

**Затронуты**: Все устройства при увеличенном шрифте; телефоны с dpi 560+.
**Исправление**: Обернуть в `verticalScroll(rememberScrollState())`, как уже сделано в `RegisterScreen`.

### H2. Кнопка "Зарегистрироваться" под клавиатурой
**Файл**: `LoginScreen.kt:208-227`

Кнопка позиционирована `Alignment.BottomCenter` с `padding(bottom = 40.dp)` — при открытой клавиатуре перекрывается IME.

**Затронуты**: Все устройства при фокусе на TextField.
**Исправление**: Переместить в scrollable Column; использовать `imePadding()`.

### H3. security-crypto alpha — крэши на проблемных Keystore
**Файл**: `libs.versions.toml:40`

`security-crypto:1.1.0-alpha06` — alpha-библиотека, бросает `KeyStoreException` на устройствах с broken Keystore (Samsung A-серия, Huawei Y-серия). Нет try-catch при создании `EncryptedSharedPreferences`.

**Затронуты**: ~5–10% бюджетных устройств.
**Исправление**: Обновить до stable `1.0.0` или добавить try-catch fallback.

### H4. 8 Firebase SDK включены но не используются
**Файл**: `build.gradle.kts:221-223`

`FirebaseMessagingService`, другие ContentProvider'ы регистрируются через Manifest Merger. `tools:node="remove"` убирает только `FirebaseInitProvider`, остальные провайдеры могут крашить без `google_app_id`.

**Затронуты**: Все устройства без `google-services.json`.
**Исправление**: Сделать Firebase `compileOnly` или вынести в отдельный flavor/модуль.

### H5. XML theme несовместима с API 24–27
**Файл**: `themes.xml:13`

`windowLayoutInDisplayCutoutMode` требует API 28+. На API 24–27 атрибут игнорируется, cutout area может закрыть контент. `windowLightNavigationBar` требует API 27+.

**Затронуты**: Android 7.0–8.1 (~3% устройств).
**Исправление**: Добавить `values-v28/themes.xml` с cutout-специфичными атрибутами.

---

## MEDIUM — Визуальные баги, плохой UX

### M1. Белый текст на светлом фоне в light theme
**Файлы**: `LoginScreen.kt:75-76`, `RegisterScreen.kt:76-77`

`focusedTextColor = Color.White`, `unfocusedTextColor = Color.White` — в light theme белый текст на `YasnoInputBg` нечитаем.

**Исправление**: Использовать `MaterialTheme.colorScheme.onSurfaceVariant`.

### M2. Hardcoded Color.Black / Color.White (~15 мест)
**Файлы**: `LoginScreen.kt:194,202`, `ProfileScreen.kt:122,249,275,280` и др.

В light theme и при режиме высокого контраста цвета не адаптируются.

**Исправление**: Заменить на `colorScheme.onPrimary`, `colorScheme.onError` и т.д.

### M3. Фиксированная ширина FeaturedEventBanner — 300.dp
**Файл**: `HomeScreen.kt:219`

На экранах шириной < 320dp обрезается; на планшетах 10"+ одна карточка занимает < 1/3 экрана.

**Исправление**: Рассчитывать от `LocalConfiguration.current.screenWidthDp` или `fillMaxWidth(0.85f)`.

### M4. Фиксированная высота PopularEventCard — 140.dp
**Файл**: `HomeScreen.kt:294`

При fontScale > 1.5 текст обрезается (maxLines=2).

**Исправление**: Убрать фиксированную высоту → `wrapContentHeight().heightIn(min = 140.dp)`.

### M5. Нет WindowSizeClass адаптации
**Все экраны**

Одинаковый layout на 4" телефоне и 12" планшете. Нет NavigationRail для Expanded width.

**Затронуты**: Планшеты, складные устройства (Samsung Fold/Flip).
**Исправление**: Добавить `calculateWindowSizeClass()`, NavigationRail для Expanded.

### M6. Чрезмерный padding на SnoDetailScreen
**Файл**: `SnoDetailScreen.kt:131`

`padding(horizontal = 60.dp)` — на узких экранах (320dp) остаётся только 200dp для контента.

**Исправление**: Уменьшить до `32.dp` или использовать `widthIn(max = 400.dp)`.

### M7. Hardcoded русские строки в Compose коде
**Файлы**: `HomeScreen.kt:184`, `SnoListScreen.kt:82`, `EventDetailScreen.kt:100,189`, `SnoDetailScreen.kt:90` и др.

"Популярные мероприятия", "Все", "Описание" и ~20 строк не через `stringResource()`.

**Исправление**: Вынести в `strings.xml`.

### M8. Touch targets < 48dp
**Файлы**: `LoginScreen.kt:224`, `RegisterScreen.kt:319`, `HomeScreen.kt:194`

`clickable` без `minimumInteractiveComponentSize()`. TalkBack объявляет элемент, но попасть сложно.

**Исправление**: Обернуть в `Modifier.minimumInteractiveComponentSize()` или `TextButton`.

### M9. Нет adaptive icon
**Файлы**: `res/mipmap-*/ic_launcher.png`

Только растровый `ic_launcher.png`, нет `ic_launcher_round.png`, нет adaptive icon XML.

**Затронуты**: Все Android 8.0+ (97% устройств) — иконка будет обрезана неправильно.
**Исправление**: Создать `res/mipmap-anydpi-v26/ic_launcher.xml` с foreground/background.

### M10. Нет английской локализации
**Файл**: `values/strings.xml`

Приложение полностью на русском, нет fallback для пользователей с другим системным языком.

**Исправление**: Добавить `values-en/strings.xml`.

### M11. ProGuard rules для несуществующих пакетов
**Файл**: `proguard-rules.pro:111-115`

`-keep class ru.yasno.app.core.domain.model.**` — таких пакетов нет в текущем коде.

**Исправление**: Удалить мёртвые правила.

### M12. Пустой экран при отсутствии данных (ни loading, ни error, ни data)
**Файлы**: `EventDetailScreen.kt:60-70`, `SnoDetailScreen.kt:50-60`

`when` блок не имеет `else` — если ни одно условие не выполнено, пустой белый экран.

**Исправление**: Добавить `else -> EmptyState(...)`.

---

## LOW — Minor polish

### L1. Нет @Preview аннотаций
Невозможно визуально проверить различные конфигурации в Android Studio.

### L2. Нет contentDescription на аватарах
**Файлы**: `HomeScreen.kt:113-126`, `RegisterScreen.kt:193-209`, `ProfileScreen.kt:108-125`

TalkBack читает как "unlabelled image".

### L3. startDestination меняется при configuration change
**Файл**: `YasnoNavHost.kt:143`

При повороте экрана `authState` может flash → кратковременный LoginScreen.

### L4. LazyColumn внутри Column (fragile)
**Файл**: `SnoListScreen.kt:71-103`

Работает сейчас, но станет проблемой при добавлении scroll.

### L5. Кнопки "Записаться" / "Вступить" — no-op
**Файлы**: `EventDetailScreen.kt:252`, `SnoDetailScreen.kt:185`

Пользователь нажимает, ничего не происходит.

### L6. SampleData.currentUser доступ напрямую из Composable
**Файл**: `ProfileScreen.kt:54`

Не через ViewModel → при process death данные теряются.

### L7. Белая вспышка при запуске в light mode
**Файл**: `themes.xml:21`

`windowBackground = white`, но Compose background = `#F5F7FA`.

---

## Что безопасно

| Аспект | Вердикт |
|--------|---------|
| Compose BOM 2024.12.01 + Material3 | Стабильные, хорошая совместимость API 24+ |
| Typography через `sp` единицы | Масштабируется с fontScale |
| `fillMaxWidth()` + padding (большинство экранов) | Адаптивно |
| Тёмная + светлая тема в Compose | Полностью определены |
| Network security config | Правильно, pins с expire 2027 |
| Edge-to-edge `enableEdgeToEdge()` | Работает на API 29+ |
| `adjustResize` для soft input | Правильный выбор для Compose |
| Hilt DI + ViewModel lifecycle | Правильная архитектура |
| ProGuard/R8 подход | Minimal, без blanket keeps |
| Camera `required="false"` | Не блокирует установку |

---

## Быстрые победы за 1 день

| # | Что сделать | Файлы | Эффект |
|---|-------------|-------|--------|
| 1 | Добавить `verticalScroll` в LoginScreen | `LoginScreen.kt` | Фиксит обрезание при увеличенном шрифте |
| 2 | Заменить `Color.White`/`Color.Black` на theme colors | 7 файлов (~15 замен) | Фиксит light theme |
| 3 | Убрать `BottomCenter` + `padding(bottom = 40.dp)` | `LoginScreen.kt` | Фиксит перекрытие клавиатурой |
| 4 | Добавить `else -> EmptyState` в when-блоки | 2 файла | Нет пустого белого экрана |
| 5 | Вынести hardcoded строки в strings.xml | 5 файлов | i18n-readiness |
| 6 | Создать adaptive icon | `res/mipmap-anydpi-v26/` | Правильные иконки на 97% устройств |
| 7 | Добавить contentDescription на аватары | 5 файлов | Accessibility compliance |

---

## Что требует рефакторинга (1–2 недели)

| # | Что сделать | Объём | Эффект |
|---|-------------|-------|--------|
| 1 | WindowSizeClass адаптация (NavigationRail, adaptive widths) | Все экраны | Планшеты, складные |
| 2 | Firebase: убрать или перевести на flavors | Build config | -15–20 MB APK, нет crash'ей |
| 3 | security-crypto stable / fallback | DI, storage | Фиксит crash на Keystore |
| 4 | Полная i18n (en + RTL test) | Strings, layout | Международная аудитория |
| 5 | Compose Preview набор | 7 файлов | Визуальная валидация |

---

## Приоритетный план исправлений

```
Sprint 1 (неделя 1):
  → H1 + H2: LoginScreen scroll + IME handling  [1 день]
  → M1 + M2: Theme-aware colors                  [0.5 дня]
  → M9:      Adaptive icon                        [0.5 дня]
  → M7 + M12: Strings extraction + empty states   [1 день]
  → L2:      Accessibility contentDescription      [0.5 дня]

Sprint 2 (неделя 2):
  → H4: Firebase conditional deps                 [2 дня]
  → H3: security-crypto stable / fallback         [1 день]
  → M3 + M4 + M6: Adaptive sizes                  [1 день]
  → M8: Touch targets                             [0.5 дня]

Sprint 3 (позже):
  → M5: WindowSizeClass + tablet layout            [3–5 дней]
  → M10: English localization                      [2 дня]
  → L1: Compose Previews                           [1 день]
```

---

## Сводка

| Severity | Count |
|----------|-------|
| HIGH     | 5     |
| MEDIUM   | 12    |
| LOW      | 7     |
| **Total** | **24** |
