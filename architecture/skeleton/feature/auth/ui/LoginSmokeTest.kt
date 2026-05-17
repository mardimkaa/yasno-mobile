package app.yasno.feature.auth.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import app.yasno.feature.auth.viewmodel.AuthUiState
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Rule
import org.junit.Test

/**
 * Smoke tests for LoginScreen — fast sanity checks that the login
 * UI is "alive" and interactive. No real network, no Hilt.
 *
 * Run: ./gradlew connectedAndroidTest --tests "*LoginSmokeTest*"
 */
class LoginSmokeTest {

    @get:Rule
    val composeRule = createComposeRule()

    // ── SMOKE-AUTH-001: Login screen renders ────────────────────

    @Test
    fun loginScreen_renders_brand_and_controls() {
        composeRule.setContent {
            LoginScreen(
                uiState = AuthUiState(),
                events = emptyFlow(),
                onEmailChange = {},
                onPasswordChange = {},
                onLoginClick = {},
                onGoogleSignInResult = {},
                onNavigateToSignUp = {},
                onNavigateToAdminLogin = {},
                onNavigateToHome = {},
                onClearError = {},
            )
        }

        composeRule.onNodeWithText("ЯСНО").assertIsDisplayed()
        composeRule.onNodeWithText("Email").assertIsDisplayed()
        composeRule.onNodeWithText("Пароль").assertIsDisplayed()
        composeRule.onNodeWithText("Войти").assertIsDisplayed().assertIsEnabled()
        composeRule.onNodeWithText("Войти через Google").assertIsDisplayed()
    }

    // ── SMOKE-AUTH-002: Email + password input works ────────────

    @Test
    fun loginScreen_accepts_credentials_input() {
        var email = ""
        var password = ""

        composeRule.setContent {
            LoginScreen(
                uiState = AuthUiState(),
                events = emptyFlow(),
                onEmailChange = { email = it },
                onPasswordChange = { password = it },
                onLoginClick = {},
                onGoogleSignInResult = {},
                onNavigateToSignUp = {},
                onNavigateToAdminLogin = {},
                onNavigateToHome = {},
                onClearError = {},
            )
        }

        composeRule.onNodeWithText("Email").performTextInput("student@yasno.ru")
        composeRule.onNodeWithText("Пароль").performTextInput("P@ssw0rd")

        assert(email == "student@yasno.ru") { "Expected email 'student@yasno.ru', got '$email'" }
        assert(password == "P@ssw0rd") { "Expected password 'P@ssw0rd', got '$password'" }
    }

    // ── SMOKE-AUTH-003: Login button triggers callback ──────────

    @Test
    fun loginScreen_loginButton_triggersLogin() {
        var loginClicked = false

        composeRule.setContent {
            LoginScreen(
                uiState = AuthUiState(),
                events = emptyFlow(),
                onEmailChange = {},
                onPasswordChange = {},
                onLoginClick = { loginClicked = true },
                onGoogleSignInResult = {},
                onNavigateToSignUp = {},
                onNavigateToAdminLogin = {},
                onNavigateToHome = {},
                onClearError = {},
            )
        }

        composeRule.onNodeWithText("Войти").performClick()
        assert(loginClicked) { "Login callback was not invoked" }
    }

    // ── SMOKE-AUTH-004: Loading state disables login ────────────

    @Test
    fun loginScreen_loading_replaces_button_with_spinner() {
        composeRule.setContent {
            LoginScreen(
                uiState = AuthUiState(isLoading = true),
                events = emptyFlow(),
                onEmailChange = {},
                onPasswordChange = {},
                onLoginClick = {},
                onGoogleSignInResult = {},
                onNavigateToSignUp = {},
                onNavigateToAdminLogin = {},
                onNavigateToHome = {},
                onClearError = {},
            )
        }

        // "Войти" text is replaced by CircularProgressIndicator
        composeRule.onNodeWithText("Войти").assertDoesNotExist()
    }

    // ── SMOKE-AUTH-005: Navigation links present ────────────────

    @Test
    fun loginScreen_navigation_links_trigger_callbacks() {
        var signUpClicked = false
        var adminClicked = false

        composeRule.setContent {
            LoginScreen(
                uiState = AuthUiState(),
                events = emptyFlow(),
                onEmailChange = {},
                onPasswordChange = {},
                onLoginClick = {},
                onGoogleSignInResult = {},
                onNavigateToSignUp = { signUpClicked = true },
                onNavigateToAdminLogin = { adminClicked = true },
                onNavigateToHome = {},
                onClearError = {},
            )
        }

        composeRule.onNodeWithText("Нет аккаунта? Зарегистрироваться").performClick()
        assert(signUpClicked) { "SignUp navigation callback was not invoked" }

        composeRule.onNodeWithText("Вход для администратора").performClick()
        assert(adminClicked) { "Admin navigation callback was not invoked" }
    }

    // ── SMOKE-AUTH-006: Validation errors visible ───────────────

    @Test
    fun loginScreen_displays_validation_errors() {
        composeRule.setContent {
            LoginScreen(
                uiState = AuthUiState(
                    emailError = "Некорректный email",
                    passwordError = "Минимум 8 символов",
                ),
                events = emptyFlow(),
                onEmailChange = {},
                onPasswordChange = {},
                onLoginClick = {},
                onGoogleSignInResult = {},
                onNavigateToSignUp = {},
                onNavigateToAdminLogin = {},
                onNavigateToHome = {},
                onClearError = {},
            )
        }

        composeRule.onNodeWithText("Некорректный email").assertIsDisplayed()
        composeRule.onNodeWithText("Минимум 8 символов").assertIsDisplayed()
    }
}
