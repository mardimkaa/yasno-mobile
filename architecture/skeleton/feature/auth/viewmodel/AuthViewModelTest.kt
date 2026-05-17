package app.yasno.feature.auth.viewmodel

import app.cash.turbine.test
import app.yasno.core.domain.model.Role
import app.yasno.core.domain.model.User
import app.yasno.core.domain.usecase.LoginUseCase
import app.yasno.core.domain.usecase.LoginWithGoogleUseCase
import app.yasno.core.domain.usecase.RegisterUseCase
import com.google.common.truth.Truth.assertThat
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val loginUseCase = mockk<LoginUseCase>()
    private val registerUseCase = mockk<RegisterUseCase>()
    private val googleUseCase = mockk<LoginWithGoogleUseCase>()

    private lateinit var viewModel: AuthViewModel

    private val testUser = User(
        id = "uid-123",
        email = "test@example.com",
        firstName = "Марина",
        lastName = "Димитренко",
        role = Role.STUDENT,
    )

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        viewModel = AuthViewModel(loginUseCase, registerUseCase, googleUseCase)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    // ── Field change tests ───────────────────────────────────

    @Test
    fun `onEmailChange updates email and clears emailError`() = runTest {
        viewModel.onEmailChange("test@example.com")
        val state = viewModel.uiState.value
        assertThat(state.email).isEqualTo("test@example.com")
        assertThat(state.emailError).isNull()
    }

    @Test
    fun `onPasswordChange updates password and clears passwordError`() = runTest {
        viewModel.onPasswordChange("secret123")
        val state = viewModel.uiState.value
        assertThat(state.password).isEqualTo("secret123")
        assertThat(state.passwordError).isNull()
    }

    @Test
    fun `onFirstNameChange updates firstName`() = runTest {
        viewModel.onFirstNameChange("Марина")
        assertThat(viewModel.uiState.value.firstName).isEqualTo("Марина")
    }

    // ── Login validation tests ───────────────────────────────

    @Test
    fun `login with empty email shows emailError`() = runTest {
        viewModel.onPasswordChange("password123")
        viewModel.onLogin()
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.emailError).isNotNull()
        assertThat(viewModel.uiState.value.isLoading).isFalse()
        coVerify(exactly = 0) { loginUseCase(any(), any()) }
    }

    @Test
    fun `login with invalid email shows emailError`() = runTest {
        viewModel.onEmailChange("notanemail")
        viewModel.onPasswordChange("password123")
        viewModel.onLogin()
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.emailError).isNotNull()
        coVerify(exactly = 0) { loginUseCase(any(), any()) }
    }

    @Test
    fun `login with short password shows passwordError`() = runTest {
        viewModel.onEmailChange("test@example.com")
        viewModel.onPasswordChange("12345")
        viewModel.onLogin()
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.passwordError).isNotNull()
        coVerify(exactly = 0) { loginUseCase(any(), any()) }
    }

    // ── Login success/failure ────────────────────────────────

    @Test
    fun `login with valid credentials emits NavigateToHome`() = runTest {
        coEvery { loginUseCase(any(), any()) } returns Result.success(testUser)

        viewModel.onEmailChange("test@example.com")
        viewModel.onPasswordChange("password123")

        viewModel.events.test {
            viewModel.onLogin()
            testDispatcher.scheduler.advanceUntilIdle()

            val event = awaitItem()
            assertThat(event).isEqualTo(AuthUiEvent.NavigateToHome)
        }
    }

    @Test
    fun `login failure sets error message in state`() = runTest {
        coEvery { loginUseCase(any(), any()) } returns
            Result.failure(RuntimeException("Неверный логин или пароль"))

        viewModel.onEmailChange("test@example.com")
        viewModel.onPasswordChange("wrongpassword")
        viewModel.onLogin()
        testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertThat(state.isLoading).isFalse()
        assertThat(state.errorMessage).isNotNull()
    }

    @Test
    fun `loading state is true during login`() = runTest {
        coEvery { loginUseCase(any(), any()) } coAnswers {
            kotlinx.coroutines.delay(1000)
            Result.success(testUser)
        }

        viewModel.onEmailChange("test@example.com")
        viewModel.onPasswordChange("password123")
        viewModel.onLogin()
        testDispatcher.scheduler.advanceTimeBy(100)
        assertThat(viewModel.uiState.value.isLoading).isTrue()

        testDispatcher.scheduler.advanceUntilIdle()
        assertThat(viewModel.uiState.value.isLoading).isFalse()
    }

    // ── Registration tests ───────────────────────────────────

    @Test
    fun `register with invalid name shows firstNameError`() = runTest {
        viewModel.onEmailChange("t@e.com")
        viewModel.onPasswordChange("12345678")
        viewModel.onFirstNameChange("bad")
        viewModel.onLastNameChange("Димитренко")
        viewModel.onRegister()
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.firstNameError).isNotNull()
        coVerify(exactly = 0) { registerUseCase(any(), any(), any(), any(), any()) }
    }

    @Test
    fun `register success emits NavigateToLogin`() = runTest {
        coEvery { registerUseCase(any(), any(), any(), any(), any()) } returns
            Result.success(testUser)

        viewModel.onEmailChange("t@e.com")
        viewModel.onPasswordChange("12345678")
        viewModel.onFirstNameChange("Марина")
        viewModel.onLastNameChange("Димитренко")

        viewModel.events.test {
            viewModel.onRegister()
            testDispatcher.scheduler.advanceUntilIdle()

            val snackbar = awaitItem()
            assertThat(snackbar).isInstanceOf(AuthUiEvent.ShowSnackbar::class.java)

            val navigate = awaitItem()
            assertThat(navigate).isEqualTo(AuthUiEvent.NavigateToLogin)
        }
    }

    // ── Admin login tests ────────────────────────────────────

    @Test
    fun `admin login with valid credentials emits NavigateToHome`() = runTest {
        coEvery { loginUseCase(any(), any()) } returns Result.success(testUser)

        viewModel.onEmailChange("admin@yasno.ru")
        viewModel.onPasswordChange("adminpass")

        viewModel.events.test {
            viewModel.onAdminLogin()
            testDispatcher.scheduler.advanceUntilIdle()

            val event = awaitItem()
            assertThat(event).isEqualTo(AuthUiEvent.NavigateToHome)
        }
    }

    @Test
    fun `admin login with empty fields shows validation errors`() = runTest {
        viewModel.onAdminLogin()
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.emailError).isNotNull()
        assertThat(viewModel.uiState.value.passwordError).isNotNull()
    }

    // ── Google sign-in tests ─────────────────────────────────

    @Test
    fun `google sign-in success emits NavigateToHome`() = runTest {
        coEvery { googleUseCase(any()) } returns Result.success(testUser)

        viewModel.events.test {
            viewModel.onGoogleSignIn("google-id-token")
            testDispatcher.scheduler.advanceUntilIdle()

            assertThat(awaitItem()).isEqualTo(AuthUiEvent.NavigateToHome)
        }
    }

    @Test
    fun `google sign-in failure shows error`() = runTest {
        coEvery { googleUseCase(any()) } returns
            Result.failure(RuntimeException("Google sign-in failed"))

        viewModel.onGoogleSignIn("bad-token")
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.errorMessage).isNotNull()
        assertThat(viewModel.uiState.value.isLoading).isFalse()
    }

    // ── Utility tests ────────────────────────────────────────

    @Test
    fun `clearError clears errorMessage`() = runTest {
        coEvery { loginUseCase(any(), any()) } returns
            Result.failure(RuntimeException("error"))

        viewModel.onEmailChange("test@example.com")
        viewModel.onPasswordChange("password123")
        viewModel.onLogin()
        testDispatcher.scheduler.advanceUntilIdle()
        assertThat(viewModel.uiState.value.errorMessage).isNotNull()

        viewModel.clearError()
        assertThat(viewModel.uiState.value.errorMessage).isNull()
    }
}
