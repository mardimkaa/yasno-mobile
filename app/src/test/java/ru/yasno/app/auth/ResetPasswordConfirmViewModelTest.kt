package ru.yasno.app.auth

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
import ru.yasno.app.testutil.MainDispatcherRule

@OptIn(ExperimentalCoroutinesApi::class)
class ResetPasswordConfirmViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun init_withValidToken_setsValidState() =
        runTest {
            val viewModel =
                ResetPasswordConfirmViewModel(
                    authRepository =
                        FakeResetPasswordAuthRepository(
                            validateResult = Result.success(Unit),
                            confirmResult = Result.success(Unit),
                        ),
                    savedStateHandle = androidx.lifecycle.SavedStateHandle(mapOf("token" to "valid-reset-token-1234567890ABCDE")),
                )

            advanceUntilIdle()

            assertThat(viewModel.uiState.value.tokenState).isEqualTo(ResetPasswordTokenState.VALID)
        }

    @Test
    fun init_withExpiredToken_setsExpiredState() =
        runTest {
            val viewModel =
                ResetPasswordConfirmViewModel(
                    authRepository =
                        FakeResetPasswordAuthRepository(
                            validateResult = Result.failure(ExpiredPasswordResetTokenException()),
                            confirmResult = Result.success(Unit),
                        ),
                    savedStateHandle = androidx.lifecycle.SavedStateHandle(mapOf("token" to "valid-reset-token-1234567890ABCDE")),
                )

            advanceUntilIdle()

            assertThat(viewModel.uiState.value.tokenState).isEqualTo(ResetPasswordTokenState.EXPIRED)
        }

    @Test
    fun init_withInvalidToken_setsInvalidState() =
        runTest {
            val viewModel =
                ResetPasswordConfirmViewModel(
                    authRepository =
                        FakeResetPasswordAuthRepository(
                            validateResult = Result.failure(InvalidPasswordResetTokenException()),
                            confirmResult = Result.success(Unit),
                        ),
                    savedStateHandle = androidx.lifecycle.SavedStateHandle(mapOf("token" to "bad-token")),
                )

            advanceUntilIdle()

            assertThat(viewModel.uiState.value.tokenState).isEqualTo(ResetPasswordTokenState.INVALID)
        }

    @Test
    fun onSubmit_withMismatchedPasswords_setsError() =
        runTest {
            val viewModel =
                ResetPasswordConfirmViewModel(
                    authRepository =
                        FakeResetPasswordAuthRepository(
                            validateResult = Result.success(Unit),
                            confirmResult = Result.success(Unit),
                        ),
                    savedStateHandle = androidx.lifecycle.SavedStateHandle(mapOf("token" to "valid-reset-token-1234567890ABCDE")),
                )
            advanceUntilIdle()

            viewModel.onNewPasswordChange("newPassword123")
            viewModel.onConfirmPasswordChange("otherPassword123")
            viewModel.onSubmit()

            assertThat(viewModel.uiState.value.errorMessage).isEqualTo("Пароли не совпадают")
        }

    @Test
    fun onSubmit_withExpiredLink_setsExpiredState() =
        runTest {
            val viewModel =
                ResetPasswordConfirmViewModel(
                    authRepository =
                        FakeResetPasswordAuthRepository(
                            validateResult = Result.success(Unit),
                            confirmResult = Result.failure(ExpiredPasswordResetTokenException()),
                        ),
                    savedStateHandle = androidx.lifecycle.SavedStateHandle(mapOf("token" to "valid-reset-token-1234567890ABCDE")),
                )
            advanceUntilIdle()

            viewModel.onNewPasswordChange("newPassword123")
            viewModel.onConfirmPasswordChange("newPassword123")
            viewModel.onSubmit()
            advanceUntilIdle()

            assertThat(viewModel.uiState.value.tokenState).isEqualTo(ResetPasswordTokenState.EXPIRED)
            assertThat(viewModel.uiState.value.isCompleted).isFalse()
        }

    @Test
    fun onSubmit_withValidData_marksFlowCompleted() =
        runTest {
            val viewModel =
                ResetPasswordConfirmViewModel(
                    authRepository =
                        FakeResetPasswordAuthRepository(
                            validateResult = Result.success(Unit),
                            confirmResult = Result.success(Unit),
                        ),
                    savedStateHandle = androidx.lifecycle.SavedStateHandle(mapOf("token" to "valid-reset-token-1234567890ABCDE")),
                )
            advanceUntilIdle()

            viewModel.onNewPasswordChange("newPassword123")
            viewModel.onConfirmPasswordChange("newPassword123")
            viewModel.onSubmit()
            advanceUntilIdle()

            assertThat(viewModel.uiState.value.isCompleted).isTrue()
            assertThat(viewModel.uiState.value.isSubmitting).isFalse()
        }
}

private class FakeResetPasswordAuthRepository(
    private val validateResult: Result<Unit>,
    private val confirmResult: Result<Unit>,
) : AuthRepository {
    private val authStateFlow = MutableStateFlow(AuthState())
    private val authEventsFlow = MutableSharedFlow<AuthEvent>(extraBufferCapacity = 1)

    override val authState: StateFlow<AuthState> = authStateFlow
    override val authEvents: SharedFlow<AuthEvent> = authEventsFlow.asSharedFlow()

    override suspend fun login(
        email: String,
        password: String,
    ): Result<AuthUser> = error("Not needed in ResetPasswordConfirmViewModelTest")

    override suspend fun register(
        email: String,
        password: String,
        firstName: String,
        lastName: String,
        middleName: String?,
    ): Result<AuthUser> = error("Not needed in ResetPasswordConfirmViewModelTest")

    override suspend fun logout() = Unit

    override fun isLoggedIn(): Boolean = false

    override suspend fun updateProfile(profile: UserProfileUpdate): Result<AuthUser> =
        error("Not needed in ResetPasswordConfirmViewModelTest")

    override suspend fun refreshCurrentUser(): Result<AuthUser> = error("Not needed in ResetPasswordConfirmViewModelTest")

    override suspend fun changePassword(
        currentPassword: String,
        newPassword: String,
    ): Result<Unit> = error("Not needed in ResetPasswordConfirmViewModelTest")

    override suspend fun requestPasswordReset(email: String): Result<Unit> = error("Not needed in ResetPasswordConfirmViewModelTest")

    override suspend fun validatePasswordResetToken(token: String): Result<Unit> = validateResult

    override suspend fun confirmPasswordReset(
        token: String,
        newPassword: String,
    ): Result<Unit> = confirmResult
}
