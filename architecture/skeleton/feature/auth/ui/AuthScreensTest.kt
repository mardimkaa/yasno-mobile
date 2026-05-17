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
 * Compose UI test scaffold for auth screens.
 *
 * Run: ./gradlew connectedAndroidTest --tests "*AuthScreensTest*"
 *
 * These tests validate rendering and user interactions.
 * Events flow is empty — we only test UI composition and click wiring.
 */
class AuthScreensTest {

    @get:Rule
    val composeRule = createComposeRule()

    // ── LoginScreen ──────────────────────────────────────────

    @Test
    fun loginScreen_displaysAllElements() {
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
        composeRule.onNodeWithText("Войти").assertIsDisplayed()
        composeRule.onNodeWithText("Войти через Google").assertIsDisplayed()
        composeRule.onNodeWithText("Нет аккаунта? Зарегистрироваться").assertIsDisplayed()
        composeRule.onNodeWithText("Вход для администратора").assertIsDisplayed()
    }

    @Test
    fun loginScreen_emailInput_triggersCallback() {
        var capturedEmail = ""

        composeRule.setContent {
            LoginScreen(
                uiState = AuthUiState(),
                events = emptyFlow(),
                onEmailChange = { capturedEmail = it },
                onPasswordChange = {},
                onLoginClick = {},
                onGoogleSignInResult = {},
                onNavigateToSignUp = {},
                onNavigateToAdminLogin = {},
                onNavigateToHome = {},
                onClearError = {},
            )
        }

        composeRule.onNodeWithText("Email").performTextInput("test@example.com")
        assert(capturedEmail == "test@example.com")
    }

    @Test
    fun loginScreen_loginButton_disabledWhenLoading() {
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

        composeRule.onNodeWithText("Войти").assertDoesNotExist() // replaced by progress
    }

    @Test
    fun loginScreen_showsFieldErrors() {
        composeRule.setContent {
            LoginScreen(
                uiState = AuthUiState(
                    emailError = "Введите email",
                    passwordError = "Введите пароль",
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

        composeRule.onNodeWithText("Введите email").assertIsDisplayed()
        composeRule.onNodeWithText("Введите пароль").assertIsDisplayed()
    }

    // ── SignUpScreen ─────────────────────────────────────────

    @Test
    fun signUpScreen_displaysAllFields() {
        composeRule.setContent {
            SignUpScreen(
                uiState = AuthUiState(),
                events = emptyFlow(),
                onEmailChange = {},
                onPasswordChange = {},
                onFirstNameChange = {},
                onLastNameChange = {},
                onMiddleNameChange = {},
                onRegisterClick = {},
                onNavigateBack = {},
                onNavigateToLogin = {},
                onClearError = {},
            )
        }

        composeRule.onNodeWithText("Регистрация").assertIsDisplayed()
        composeRule.onNodeWithText("Фамилия").assertIsDisplayed()
        composeRule.onNodeWithText("Имя").assertIsDisplayed()
        composeRule.onNodeWithText("Отчество (необязательно)").assertIsDisplayed()
        composeRule.onNodeWithText("Email").assertIsDisplayed()
        composeRule.onNodeWithText("Зарегистрироваться").assertIsDisplayed()
    }

    @Test
    fun signUpScreen_registerButton_clickable() {
        var clicked = false

        composeRule.setContent {
            SignUpScreen(
                uiState = AuthUiState(),
                events = emptyFlow(),
                onEmailChange = {},
                onPasswordChange = {},
                onFirstNameChange = {},
                onLastNameChange = {},
                onMiddleNameChange = {},
                onRegisterClick = { clicked = true },
                onNavigateBack = {},
                onNavigateToLogin = {},
                onClearError = {},
            )
        }

        composeRule.onNodeWithText("Зарегистрироваться").performClick()
        assert(clicked)
    }

    // ── AdminLoginScreen ─────────────────────────────────────

    @Test
    fun adminLoginScreen_displaysAdminElements() {
        composeRule.setContent {
            AdminLoginScreen(
                uiState = AuthUiState(),
                events = emptyFlow(),
                onEmailChange = {},
                onPasswordChange = {},
                onLoginClick = {},
                onNavigateBack = {},
                onNavigateToHome = {},
                onClearError = {},
            )
        }

        composeRule.onNodeWithText("Вход администратора").assertIsDisplayed()
        composeRule.onNodeWithText("Панель администратора").assertIsDisplayed()
        composeRule.onNodeWithText("Войти как администратор").assertIsDisplayed()
    }

    @Test
    fun adminLoginScreen_loginButton_triggersCallback() {
        var clicked = false

        composeRule.setContent {
            AdminLoginScreen(
                uiState = AuthUiState(),
                events = emptyFlow(),
                onEmailChange = {},
                onPasswordChange = {},
                onLoginClick = { clicked = true },
                onNavigateBack = {},
                onNavigateToHome = {},
                onClearError = {},
            )
        }

        composeRule.onNodeWithText("Войти как администратор").performClick()
        assert(clicked)
    }
}
