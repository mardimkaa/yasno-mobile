package ru.yasno.app.auth

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import ru.yasno.app.testutil.FakeAuthMessageResolver
import ru.yasno.app.testutil.MainDispatcherRule

@OptIn(ExperimentalCoroutinesApi::class)
class LoginViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun onLogin_whenCredentialsMatchBackendContract_emitsNavigateEffect() =
        runTest {
            val repository =
                FakeLoginAuthRepository(
                    loginResult =
                        Result.success(
                            AuthUser(
                                id = "user-1",
                                email = "student@yasno.ru",
                                firstName = "Ivan",
                                lastName = "Petrov",
                            ),
                        ),
                )
            val viewModel = LoginViewModel(repository, FakeAuthMessageResolver())

            viewModel.effects.test {
                viewModel.onEmailChange("student@yasno.ru")
                viewModel.onPasswordChange("123456")
                viewModel.onLogin()
                advanceUntilIdle()

                assertThat(awaitItem()).isEqualTo(LoginUiEffect.NavigateToHome)
                assertThat(viewModel.uiState.value.emailError).isNull()
                assertThat(viewModel.uiState.value.passwordError).isNull()
                assertThat(viewModel.uiState.value.isLoading).isFalse()
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun onLogin_whenRepositoryFails_updatesErrorStateWithoutEffect() =
        runTest {
            val repository =
                FakeLoginAuthRepository(
                    loginResult = Result.failure(IllegalArgumentException("Invalid credentials")),
                )
            val viewModel = LoginViewModel(repository, FakeAuthMessageResolver())

            viewModel.effects.test {
                viewModel.onEmailChange("student@yasno.ru")
                viewModel.onPasswordChange("123456")
                viewModel.onLogin()
                advanceUntilIdle()

                expectNoEvents()
                assertThat(viewModel.uiState.value.errorMessage).isEqualTo("Invalid credentials")
                assertThat(viewModel.uiState.value.isLoading).isFalse()
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun onGoogleIdTokenReceived_whenRepositorySucceeds_emitsNavigateEffect() =
        runTest {
            val repository =
                FakeLoginAuthRepository(
                    googleLoginResult =
                        Result.success(
                            OAuthLoginResult(
                                user =
                                    AuthUser(
                                        id = "google-user-1",
                                        email = "student@gmail.com",
                                        firstName = "Student",
                                        lastName = "Google",
                                    ),
                                isNewUser = false,
                            ),
                        ),
                )
            val viewModel = LoginViewModel(repository, FakeAuthMessageResolver())

            viewModel.effects.test {
                viewModel.onGoogleIdTokenReceived("google-id-token")
                advanceUntilIdle()

                assertThat(awaitItem()).isEqualTo(LoginUiEffect.NavigateToHome)
                assertThat(viewModel.uiState.value.isGoogleLoading).isFalse()
                assertThat(viewModel.uiState.value.errorMessage).isNull()
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun onGoogleIdTokenReceived_whenRepositoryFails_updatesErrorStateWithoutEffect() =
        runTest {
            val repository =
                FakeLoginAuthRepository(
                    googleLoginResult = Result.failure(IllegalStateException("Google auth failed")),
                )
            val viewModel = LoginViewModel(repository, FakeAuthMessageResolver())

            viewModel.effects.test {
                viewModel.onGoogleIdTokenReceived("google-id-token")
                advanceUntilIdle()

                expectNoEvents()
                assertThat(viewModel.uiState.value.errorMessage).isEqualTo("Google auth failed")
                assertThat(viewModel.uiState.value.isGoogleLoading).isFalse()
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun onGoogleIdTokenReceived_whenTokenIsBlank_updatesErrorStateWithoutEffect() =
        runTest {
            val viewModel = LoginViewModel(FakeLoginAuthRepository(), FakeAuthMessageResolver())

            viewModel.effects.test {
                viewModel.onGoogleIdTokenReceived("   ")
                advanceUntilIdle()

                expectNoEvents()
                assertThat(viewModel.uiState.value.errorMessage).isEqualTo("Не удалось получить Google ID token")
                assertThat(viewModel.uiState.value.isGoogleLoading).isFalse()
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun onGoogleSignInCancelled_clearsGoogleLoadingWithoutError() {
        val viewModel = LoginViewModel(FakeLoginAuthRepository(), FakeAuthMessageResolver())

        viewModel.onGoogleSignInStarted()
        viewModel.onGoogleSignInCancelled()

        assertThat(viewModel.uiState.value.isGoogleLoading).isFalse()
        assertThat(viewModel.uiState.value.errorMessage).isNull()
    }

    @Test
    fun onVkSignIn_whenRepositorySucceeds_emitsNavigateEffect() =
        runTest {
            val repository =
                FakeLoginAuthRepository(
                    vkLoginResult =
                        Result.success(
                            OAuthLoginResult(
                                user =
                                    AuthUser(
                                        id = "vk-user-1",
                                        email = "student@vk.example",
                                        firstName = "Student",
                                        lastName = "VK",
                                    ),
                                isNewUser = false,
                            ),
                        ),
                )
            val viewModel = LoginViewModel(repository, FakeAuthMessageResolver())

            viewModel.effects.test {
                viewModel.onVkSignIn()
                advanceUntilIdle()

                assertThat(awaitItem()).isEqualTo(LoginUiEffect.NavigateToHome)
                assertThat(viewModel.uiState.value.isVkLoading).isFalse()
                assertThat(viewModel.uiState.value.errorMessage).isNull()
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun onVkSignIn_whenRepositoryReportsCancel_clearsLoadingWithoutError() =
        runTest {
            val repository =
                FakeLoginAuthRepository(
                    vkLoginResult = Result.failure(VkSignInCancelledException()),
                )
            val viewModel = LoginViewModel(repository, FakeAuthMessageResolver())

            viewModel.effects.test {
                viewModel.onVkSignIn()
                advanceUntilIdle()

                expectNoEvents()
                assertThat(viewModel.uiState.value.isVkLoading).isFalse()
                assertThat(viewModel.uiState.value.errorMessage).isNull()
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun onVkSignIn_whenRepositoryFails_updatesErrorStateWithoutEffect() =
        runTest {
            val repository =
                FakeLoginAuthRepository(
                    vkLoginResult = Result.failure(IllegalStateException("VK auth failed")),
                )
            val viewModel = LoginViewModel(repository, FakeAuthMessageResolver())

            viewModel.effects.test {
                viewModel.onVkSignIn()
                advanceUntilIdle()

                expectNoEvents()
                assertThat(viewModel.uiState.value.errorMessage).isEqualTo("VK auth failed")
                assertThat(viewModel.uiState.value.isVkLoading).isFalse()
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun onGoogleIdTokenReceived_whenIsNewUser_emitsNavigateToProfileSetup() =
        runTest {
            val repository =
                FakeLoginAuthRepository(
                    googleLoginResult =
                        Result.success(
                            OAuthLoginResult(
                                user =
                                    AuthUser(
                                        id = "google-new-user",
                                        email = "newbie@gmail.com",
                                        firstName = "",
                                        lastName = "",
                                    ),
                                isNewUser = true,
                            ),
                        ),
                )
            val viewModel = LoginViewModel(repository, FakeAuthMessageResolver())

            viewModel.effects.test {
                viewModel.onGoogleIdTokenReceived("google-id-token")
                advanceUntilIdle()

                assertThat(awaitItem()).isEqualTo(LoginUiEffect.NavigateToProfileSetup)
                assertThat(viewModel.uiState.value.isGoogleLoading).isFalse()
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun onVkSignIn_whenIsNewUser_emitsNavigateToProfileSetup() =
        runTest {
            val repository =
                FakeLoginAuthRepository(
                    vkLoginResult =
                        Result.success(
                            OAuthLoginResult(
                                user =
                                    AuthUser(
                                        id = "vk-new-user",
                                        email = "newbie@vk.example",
                                        firstName = "",
                                        lastName = "",
                                    ),
                                isNewUser = true,
                            ),
                        ),
                )
            val viewModel = LoginViewModel(repository, FakeAuthMessageResolver())

            viewModel.effects.test {
                viewModel.onVkSignIn()
                advanceUntilIdle()

                assertThat(awaitItem()).isEqualTo(LoginUiEffect.NavigateToProfileSetup)
                assertThat(viewModel.uiState.value.isVkLoading).isFalse()
                cancelAndIgnoreRemainingEvents()
            }
        }
}

private class FakeLoginAuthRepository(
    private val loginResult: Result<AuthUser> = Result.failure(UnsupportedOperationException("login is not used")),
    private val googleLoginResult: Result<OAuthLoginResult> =
        Result.failure(UnsupportedOperationException("loginWithGoogle is not used")),
    private val vkLoginResult: Result<OAuthLoginResult> =
        Result.failure(UnsupportedOperationException("loginWithVk is not used")),
) : AuthRepository {
    private val authStateFlow = MutableStateFlow(AuthState())
    private val authEventsFlow = MutableSharedFlow<AuthEvent>(extraBufferCapacity = 1)

    override val authState: StateFlow<AuthState> = authStateFlow
    override val authEvents: SharedFlow<AuthEvent> = authEventsFlow.asSharedFlow()

    override suspend fun login(
        email: String,
        password: String,
    ): Result<AuthUser> = loginResult

    override suspend fun loginWithGoogle(idToken: String): Result<OAuthLoginResult> = googleLoginResult

    override suspend fun loginWithVk(): Result<OAuthLoginResult> = vkLoginResult

    override suspend fun register(
        email: String,
        password: String,
        firstName: String,
        lastName: String,
        middleName: String?,
    ): Result<AuthUser> = error("Not needed in LoginViewModelTest")

    override suspend fun logout() = Unit

    override fun isLoggedIn(): Boolean = authStateFlow.value.isAuthenticated

    override suspend fun updateProfile(profile: UserProfileUpdate): Result<AuthUser> = error("Not needed in LoginViewModelTest")

    override suspend fun refreshCurrentUser(): Result<AuthUser> = error("Not needed in LoginViewModelTest")

    override suspend fun changePassword(
        currentPassword: String,
        newPassword: String,
    ): Result<Unit> = error("Not needed in LoginViewModelTest")

    override suspend fun requestPasswordReset(email: String): Result<Unit> = error("Not needed in LoginViewModelTest")

    override suspend fun validatePasswordResetToken(token: String): Result<Unit> = error("Not needed in LoginViewModelTest")

    override suspend fun confirmPasswordReset(
        token: String,
        newPassword: String,
    ): Result<Unit> = error("Not needed in LoginViewModelTest")
}
