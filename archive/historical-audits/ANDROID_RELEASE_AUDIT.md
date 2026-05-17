# Android Release Audit — ЯСНО (SSS)

> **Date**: 2026-03-23
> **Scope**: All Android app source files (`app/src/main/`, `app/build.gradle.kts`, `proguard-rules.pro`, resources, tests)
> **Branch**: `claude/audit-android-release-yYlC5`
> **Goal**: Identify all security, code quality, Compose, architecture, and build config issues before release

---

## Files Audited

| # | File | Lines |
|---|------|-------|
| 1 | `app/build.gradle.kts` | 239 |
| 2 | `app/proguard-rules.pro` | 116 |
| 3 | `app/src/main/AndroidManifest.xml` | 115 |
| 4 | `app/src/main/res/xml/network_security_config.xml` | 59 |
| 5 | `app/src/main/res/xml/data_extraction_rules.xml` | 15 |
| 6 | `app/src/main/res/values/strings.xml` | 4 |
| 7 | `app/src/main/res/values/themes.xml` | 29 |
| 8 | `app/src/main/res/values-night/themes.xml` | 22 |
| 9 | `app/src/main/java/ru/yasno/app/YasnoApp.kt` | 18 |
| 10 | `app/src/main/java/ru/yasno/app/MainActivity.kt` | 23 |
| 11 | `app/src/main/java/ru/yasno/app/data/SampleData.kt` | 233 |
| 12 | `app/src/main/java/ru/yasno/app/ui/navigation/Routes.kt` | 14 |
| 13 | `app/src/main/java/ru/yasno/app/ui/navigation/YasnoNavHost.kt` | 180 |
| 14 | `app/src/main/java/ru/yasno/app/ui/theme/YasnoTheme.kt` | 139 |
| 15 | `app/src/main/java/ru/yasno/app/ui/screen/auth/LoginScreen.kt` | 183 |
| 16 | `app/src/main/java/ru/yasno/app/ui/screen/auth/RegisterScreen.kt` | 330 |
| 17 | `app/src/main/java/ru/yasno/app/ui/screen/home/HomeScreen.kt` | 314 |
| 18 | `app/src/main/java/ru/yasno/app/ui/screen/events/EventDetailScreen.kt` | 277 |
| 19 | `app/src/main/java/ru/yasno/app/ui/screen/sno/SnoListScreen.kt` | 193 |
| 20 | `app/src/main/java/ru/yasno/app/ui/screen/sno/SnoDetailScreen.kt` | 252 |
| 21 | `app/src/main/java/ru/yasno/app/ui/screen/profile/ProfileScreen.kt` | 234 |
| 22 | `app/src/androidTest/java/ru/yasno/app/AppLaunchSmokeTest.kt` | 40 |
| 23 | `gradle/libs.versions.toml` | 208 |

---

## Issues Summary

| Severity | Count |
|----------|-------|
| CRITICAL | 2 |
| HIGH | 6 |
| MEDIUM | 12 |
| LOW | 8 |

---

## CRITICAL

### ~~C1. Placeholder Certificate Pins — No TLS Pinning Active~~ FIXED
**File**: `app/src/main/res/xml/network_security_config.xml:33-34`

~~The certificate pins are placeholder values (`BBBBB...`, `CCCCC...`).~~

**RESOLVED**: Replaced placeholder pins with real SPKI SHA-256 hashes for ISRG Root X1 (Let's Encrypt) and GlobalSign Root R4. Also updated `architecture/skeleton/core/network/di/NetworkModule.kt` with matching OkHttp CertificatePinner values and added pin failure event listener for observability. Tests added in `CertificatePinningTest.kt`.

### ~~C2. No Authentication/Authorization — All Screens Accessible Without Login~~ FIXED
**File**: `app/src/main/java/ru/yasno/app/ui/navigation/YasnoNavHost.kt:100-178`

~~The navigation graph starts at `LOGIN` but the login button navigates to `HOME` unconditionally without any credential validation.~~

**RESOLVED**: Implemented full auth layer with `AuthRepository` interface, `StubAuthRepository` (validates input, simulates network delay), `LoginViewModel`/`RegisterViewModel` with loading/error/success states, form validators, and `ProfileViewModel` with real logout. Navigation only proceeds on successful authentication. Hilt DI binding allows swapping to Firebase when ready.

---

## HIGH

### ~~H1. Hardcoded Email in SampleData Ships in Release APK~~ FIXED
**File**: `app/src/main/java/ru/yasno/app/data/SampleData.kt`

~~`SampleData.currentUser` contains a real-looking email (`mardim7@mail.ru`) and full name.~~

**RESOLVED**: All PII replaced with explicitly fictional values (`user@example.com`, `Примерова Анна`, generic university names, `example.com` URLs). Real names, emails, social media handles, and institutional names removed.

### ~~H2. No Input Validation on Login/Register Forms~~ FIXED
**Files**:
- ~~`app/src/main/java/ru/yasno/app/ui/screen/auth/LoginScreen.kt:117` — `onLoginClick` fires with any (including empty) input~~
~~- `app/src/main/java/ru/yasno/app/ui/screen/auth/RegisterScreen.kt:288-304` — `onRegisterClick` fires without validation~~

**RESOLVED**: Both screens now use `FormValidators` (email format, password length, name format) via ViewModels. Button text corrected to "Зарегистрироваться". Fields show inline errors, forms are disabled during loading.

### H3. Google Sign-In Button is a No-Op
**File**: `app/src/main/java/ru/yasno/app/ui/screen/auth/LoginScreen.kt:138`

The "Sign in with Google" button `onClick = { }` does nothing. Users see the option but it is non-functional.

**Impact**: Broken UX; users expect functional Google Sign-In.

### H4. Deep Links Not Handled by Navigation — ✅ FIXED
**File**: `app/src/main/AndroidManifest.xml:54-87`

The manifest declares deep links (`yasno://event/{id}`, `https://yasno.ru/event/...`) but the `NavHost` does not handle incoming intents. `MainActivity` does not parse `intent.data` and route accordingly. Deep link taps will open the app at the login screen, ignoring the intended destination.

**Impact**: Deep links are non-functional despite being declared.

**Fix**: Added `deepLinks` to NavHost composable declarations (Routes.DeepLink), auth guards for protected routes with pending deep link replay after login, `onNewIntent` handling for singleTop, and safe fallback for broken/empty parameters.

### H5. App Links autoVerify Will Fail
**File**: `app/src/main/AndroidManifest.xml:55, 71`

`android:autoVerify="true"` is set on intent filters, but:
1. Custom scheme `yasno://` cannot be auto-verified (only `https://` supports verification)
2. `https://yasno.ru` verification requires a `/.well-known/assetlinks.json` file on the server — if missing, links won't open the app directly

**Impact**: App Links won't auto-verify; users will see a disambiguation dialog.

### H6. Smoke Test Will Fail — LoginScreen Shows "Вход", Not "ЯСНО" — ✅ FIXED
**File**: `app/src/androidTest/java/ru/yasno/app/AppLaunchSmokeTest.kt:33`

The test asserts `onNodeWithText("ЯСНО").assertIsDisplayed()`, but the `LoginScreen` (the start destination) displays "Вход" as its heading, not "ЯСНО". The app name is only in the XML `strings.xml` and used in the manifest `android:label`, not in any visible Compose UI.

**Impact**: The single instrumented test will fail.

**Fix**: Replaced fragile `onNodeWithText("ЯСНО")` with stable `onNodeWithTag(TestTags.LOGIN_HEADING)`. Added `TestTags` constants and `testTag` modifiers to LoginScreen key elements. Expanded test coverage to verify email/password fields and login button.

---

## MEDIUM

### M1. No Crashlytics Tree in Release Builds
**File**: `app/src/main/java/ru/yasno/app/YasnoApp.kt:12-16`

Timber only plants `DebugTree` in debug mode. The comment mentions a `CrashlyticsTree` but it is not implemented. In release, `Timber.w()` and `Timber.e()` calls log nowhere.

**Impact**: No crash/error visibility in production.

### M2. Hardcoded Colors Instead of Theme Colors
**Files**:
- `LoginScreen.kt:54-55` — `Color.White` hardcoded for text, won't work in light theme
- `RegisterScreen.kt:67-68` — Same issue
- `HomeScreen.kt:83-84` — `Color.White` in avatar gradient
- Multiple screens use `Color.Black`, `Color.White` directly instead of `MaterialTheme.colorScheme`

**Impact**: UI breaks in light theme — white text on white background.

### M3. Missing `remember` for TextFieldDefaults.colors()
**Files**:
- `LoginScreen.kt:48-58` — `filledFieldColors` allocated on every recomposition
- `RegisterScreen.kt:61-71` — Same issue

The `TextFieldDefaults.colors()` call creates a new object on each recomposition. Should be wrapped in `remember {}`.

**Impact**: Unnecessary allocations and potential recomposition triggers.

### M4. No Error/Loading/Empty States in UI
**Files**: All screen composables

No screens handle:
- Loading states (no progress indicator)
- Error states (no error messages/retry)
- Empty states (no "no events" placeholder)

All data comes from `SampleData` object directly, so there's no loading state, but when real data sources are connected, these states will be needed.

**Impact**: Poor UX when real API integration happens; significant rework needed.

### M5. No ViewModel Layer — All Screens Read SampleData Directly
**Files**: `HomeScreen.kt:48-51`, `EventDetailScreen.kt:54`, `SnoListScreen.kt:45`, `SnoDetailScreen.kt:40`, `ProfileScreen.kt:39`

All screens directly access `SampleData` singleton. No ViewModels, no state management, no separation of concerns. This violates the Hilt/MVVM architecture set up in `build.gradle.kts`.

**Impact**: Architecture violation; all screen composables need rewriting when real data sources are introduced.

### M6. Notification Icon Button is a No-Op
**File**: `app/src/main/java/ru/yasno/app/ui/screen/home/HomeScreen.kt:107`

`IconButton(onClick = { })` — notification icon does nothing.

**Impact**: Dead UI element.

### M7. Settings Icon Button is a No-Op
**File**: `app/src/main/java/ru/yasno/app/ui/screen/profile/ProfileScreen.kt:64`

`IconButton(onClick = { })` — settings icon does nothing.

**Impact**: Dead UI element.

### M8. Social Link Icons Not Clickable
**Files**:
- `SnoDetailScreen.kt:220-247` — Social link boxes have no click handlers
- `ProfileScreen.kt:199-229` — Same issue

Social media icons (Telegram, VK) are rendered but cannot be tapped to open links.

**Impact**: Social links are display-only, not interactive.

### M9. Unnecessary String Template
**File**: `app/src/main/java/ru/yasno/app/ui/screen/home/HomeScreen.kt:93`

`"${user.lastName}"` — unnecessary string interpolation on a single value. Should be `user.lastName`.

**Impact**: Lint warning; no functional impact.

### M10. Missing Accessibility Content Descriptions
**Files**:
- `HomeScreen.kt:80-86` — Avatar circle has no content description
- `RegisterScreen.kt:136-152` — Avatar placeholder has no content description
- `SnoListScreen.kt:100-113` — SNO avatar has no content description
- `SnoDetailScreen.kt:52-65` — SNO avatar has no content description
- `ProfileScreen.kt:82-98` — Profile avatar has no content description

**Impact**: TalkBack/accessibility tools cannot describe these UI elements.

### M11. `clickable` on Text Without Proper Touch Target
**Files**:
- `LoginScreen.kt:179` — "Зарегистрироваться" text uses `Modifier.clickable` without minimum 48dp touch target
- `RegisterScreen.kt:312-313` — "Уже есть аккаунт? Войти" text, same issue
- `HomeScreen.kt:154` — "Все" text, same issue

**Impact**: Accessibility — touch targets below 48dp minimum.

### M12. `security-crypto` Uses Alpha Version
**File**: `gradle/libs.versions.toml:40`

`securityCrypto = "1.1.0-alpha06"` — alpha library in a production app. This version has known issues with Keystore corruption.

**Impact**: Potential crashes on some devices due to Keystore issues in alpha library.

---

## LOW

### L1. RegisterScreen Button Says "Изменить" Instead of "Зарегистрироваться"
**File**: `app/src/main/java/ru/yasno/app/ui/screen/auth/RegisterScreen.kt:299`

The registration button text says "Изменить" (Change) instead of "Зарегистрироваться" (Register).

**Impact**: Confusing UX.

### L2. "Изменить аватар" Button is a No-Op
**File**: `app/src/main/java/ru/yasno/app/ui/screen/auth/RegisterScreen.kt:157`

`onClick = { }` — avatar change button does nothing.

**Impact**: Dead UI element in registration flow.

### L3. Inconsistent Avatar Background Across Screens
- `HomeScreen.kt:74-76` — Pink-orange gradient
- `ProfileScreen.kt:87-89` — Same pink-orange gradient
- `RegisterScreen.kt:140` — Flat gray
- `SnoListScreen.kt:104` — Green tinted
- `SnoDetailScreen.kt:56` — Purple tinted

**Impact**: Visual inconsistency.

### L4. No Landscape/Tablet Layout Considerations
All screens use fixed padding values and no adaptive layouts. `fillMaxSize()` without window size class adaptation.

**Impact**: Suboptimal UX on tablets and foldables.

### L5. `autoVerify="true"` on Custom Scheme Intent Filter
**File**: `app/src/main/AndroidManifest.xml:55`

`android:autoVerify="true"` is meaningless on `yasno://` custom scheme — auto-verification only applies to `https://` App Links.

**Impact**: Lint warning; no functional impact.

### L6. Missing `@Preview` Annotations
**Files**: All screen composables

No `@Preview` composables defined for any screens. This makes UI development slower and prevents visual testing in Android Studio.

**Impact**: Developer productivity.

### L7. Event/SNO Detail Screens Silently Return on Invalid ID
**Files**:
- `EventDetailScreen.kt:54` — `?: return` — blank screen if event not found
- `SnoDetailScreen.kt:40` — `?: return` — blank screen if SNO not found

**Impact**: User sees blank screen with no indication of error.

### L8. No ProGuard Consumer Rules for App Module
The app module has `proguard-rules.pro` but there is no test for R8 compatibility. The keep rules reference packages (`ru.yasno.app.core.domain.model`, `ru.yasno.app.core.network.dto`, `ru.yasno.app.core.database.entity`) that **do not exist** in the current codebase.

**File**: `app/proguard-rules.pro:111-115`

**Impact**: Dead ProGuard rules; when real code is added under different package structure, these rules won't protect anything.

---

## Build Config Assessment

| Area | Status | Notes |
|------|--------|-------|
| minSdk 24 | OK | Covers 99%+ devices |
| targetSdk 35 | OK | Latest stable |
| compileSdk 35 | OK | Matches targetSdk |
| Java 17 | OK | Standard for modern AGP |
| R8/ProGuard | OK | Enabled for staging+release, shrinkResources enabled |
| Debug signing fallback | WARN | Release builds fall back to debug signing if no keystore — could accidentally ship debug-signed release |
| Compose BOM 2024.12.01 | OK | Recent stable |
| Hilt 2.53.1 | OK | Recent stable |
| Firebase BOM 33.7.0 | OK | Recent |
| LeakCanary debug-only | OK | Correctly scoped |
| Log stripping | OK | `assumenosideeffects` strips d/v/i logs in release |
| Backup disabled | OK | `allowBackup=false`, data extraction rules exclude all |
| Network security | OK | Cleartext blocked; real cert pins deployed (ISRG Root X1, GlobalSign Root R4) — C1 resolved |

---

## Recommendations (Priority Order)

1. ~~**Replace placeholder certificate pins**~~ — **DONE** (C1 resolved)
2. ~~**Implement actual authentication**~~ — **DONE** (C2 resolved; StubAuthRepository active, Firebase swap ready)
3. ~~**Remove or anonymize PII** from `SampleData.kt`~~ — **DONE** (H1 resolved)
4. ~~**Add input validation** to auth forms~~ — **DONE** (H2 resolved)
5. ~~**Handle deep link intents**~~ — **DONE** (H4 resolved; deep links + auth guards + onNewIntent)
6. ~~**Fix smoke test**~~ — **DONE** (H6 resolved; testTag selectors + expanded coverage)
7. **Introduce ViewModels** to all screens with proper state management (M5)
8. **Add loading/error/empty states** to all screens (M4)
9. **Use theme colors** instead of hardcoded `Color.White`/`Color.Black` (M2)
10. **Add content descriptions** for accessibility (M10)

---

## Verdict

**NOT READY FOR RELEASE** — Both CRITICAL issues (C1, C2) and 4 of 6 HIGH issues (H1, H2, H4, H6) resolved. Remaining blockers: H3 (Google Sign-In is a no-op) and H5 (App Links autoVerify needs assetlinks.json). The app uses StubAuthRepository and SampleData — real backend integration and ViewModel layer for all screens needed before release.
