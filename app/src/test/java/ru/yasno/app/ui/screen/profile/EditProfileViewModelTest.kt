package ru.yasno.app.ui.screen.profile

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Rule
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import ru.yasno.app.auth.AuthEvent
import ru.yasno.app.auth.AuthRepository
import ru.yasno.app.auth.AuthState
import ru.yasno.app.auth.AuthUser
import ru.yasno.app.auth.UserProfileUpdate
import ru.yasno.app.data.events.MediaDraftStore
import ru.yasno.app.data.upload.ImageUploadResult
import ru.yasno.app.data.upload.SmartImageUploader
import ru.yasno.app.data.upload.UploadScope
import ru.yasno.app.domain.profile.UpdateProfileUseCase
import ru.yasno.app.testutil.MainDispatcherRule

@OptIn(ExperimentalCoroutinesApi::class)
class EditProfileViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun init_readsCurrentUserBio() =
        runTest {
            val viewModel =
                EditProfileViewModel(
                    authRepository = FakeEditProfileAuthRepository(),
                    updateProfileUseCase = UpdateProfileUseCase(FakeEditProfileAuthRepository()),
                    localMediaDraftStore = FakeEditProfileMediaDraftStore(),
                )
            advanceUntilIdle()

            assertThat(viewModel.uiState.value.about).isEqualTo("Initial bio")
        }

    @Test
    fun onSaveProfile_trimsBioAndEmitsSaved() =
        runTest {
            val authRepository = FakeEditProfileAuthRepository()
            val viewModel =
                EditProfileViewModel(
                    authRepository = authRepository,
                    updateProfileUseCase = UpdateProfileUseCase(authRepository),
                    localMediaDraftStore = FakeEditProfileMediaDraftStore(),
                )
            advanceUntilIdle()

            viewModel.onAboutChange("  Updated bio  ")

            viewModel.effects.test {
                viewModel.onSaveProfile()
                advanceUntilIdle()

                assertThat(awaitItem()).isEqualTo(EditProfileUiEffect.Saved("Данные профиля сохранены"))
                assertThat(authRepository.lastProfileUpdate?.about).isEqualTo("Updated bio")
                assertThat(viewModel.uiState.value.about).isEqualTo("Updated bio")
                assertThat(viewModel.uiState.value.isSaving).isFalse()
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun onSaveProfile_failureKeepsErrorState() =
        runTest {
            val authRepository = FakeEditProfileAuthRepository(updateResult = Result.failure(IllegalStateException("Boom")))
            val viewModel =
                EditProfileViewModel(
                    authRepository = authRepository,
                    updateProfileUseCase = UpdateProfileUseCase(authRepository),
                    localMediaDraftStore = FakeEditProfileMediaDraftStore(),
                )
            advanceUntilIdle()

            viewModel.onAboutChange("Updated")

            viewModel.effects.test {
                viewModel.onSaveProfile()
                advanceUntilIdle()

                assertThat(awaitItem()).isEqualTo(EditProfileUiEffect.ShowMessage("Boom"))
                assertThat(viewModel.uiState.value.error).isEqualTo("Boom")
                assertThat(viewModel.uiState.value.isSaving).isFalse()
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun onSaveProfile_http400ReportsReadableUploadError() =
        runTest {
            val authRepository = FakeEditProfileAuthRepository()
            val imageUploader =
                mockk<SmartImageUploader> {
                    coEvery { upload("content://avatar", UploadScope.ProfileAvatar) } throws
                        httpException(400, """{"error":"Файл изображения не передан"}""")
                }
            val viewModel =
                EditProfileViewModel(
                    authRepository = authRepository,
                    updateProfileUseCase = UpdateProfileUseCase(authRepository),
                    imageUploader = imageUploader,
                    localMediaDraftStore = FakeEditProfileMediaDraftStore(),
                )
            advanceUntilIdle()

            viewModel.effects.test {
                viewModel.onAvatarSelected("content://avatar")
                advanceUntilIdle()
                assertThat(viewModel.uiState.value.avatarUri).isEqualTo("content://avatar")
                assertThat(authRepository.lastProfileUpdate).isNull()

                viewModel.onSaveProfile()
                advanceUntilIdle()
                val effect = awaitItem()
                assertThat(effect).isEqualTo(EditProfileUiEffect.ShowMessage("Файл изображения не передан"))
                assertThat(viewModel.uiState.value.error).isEqualTo("Файл изображения не передан")
                assertThat(viewModel.uiState.value.error).doesNotContain("HTTP 400")
                assertThat(viewModel.uiState.value.isUploadingAvatar).isFalse()
                assertThat(authRepository.lastProfileUpdate).isNull()
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun onSaveProfile_uploadsAvatarAndSavesProfile() =
        runTest {
            val authRepository = FakeEditProfileAuthRepository()
            val imageUploader =
                mockk<SmartImageUploader> {
                    coEvery { upload("content://avatar", UploadScope.ProfileAvatar) } returns
                        ImageUploadResult(
                            url = "/uploads/images/avatar.jpg",
                            sha256 = "a".repeat(64),
                            mimeType = "image/jpeg",
                            sizeBytes = 1024L,
                            width = 256,
                            height = 256,
                        )
                }
            val viewModel =
                EditProfileViewModel(
                    authRepository = authRepository,
                    updateProfileUseCase = UpdateProfileUseCase(authRepository),
                    imageUploader = imageUploader,
                    localMediaDraftStore = FakeEditProfileMediaDraftStore(),
                )
            advanceUntilIdle()

            viewModel.effects.test {
                viewModel.onAvatarSelected("content://avatar")
                advanceUntilIdle()
                assertThat(authRepository.lastProfileUpdate).isNull()

                viewModel.onSaveProfile()
                advanceUntilIdle()
                assertThat(awaitItem()).isEqualTo(EditProfileUiEffect.Saved("Данные профиля сохранены"))
                assertThat(authRepository.lastProfileUpdate?.avatarUri).isEqualTo("/uploads/images/avatar.jpg")
                assertThat(viewModel.uiState.value.error).isNull()
                assertThat(viewModel.uiState.value.isUploadingAvatar).isFalse()
                cancelAndIgnoreRemainingEvents()
            }
        }
}

private fun httpException(
    code: Int,
    body: String,
): HttpException =
    HttpException(
        Response.error<Unit>(
            code,
            body.toResponseBody("application/json".toMediaType()),
        ),
    )

private class FakeEditProfileMediaDraftStore : MediaDraftStore {
    override suspend fun stageForLocalUse(
        localUri: String,
        tempDirName: String,
    ): Result<String> = Result.success(localUri)

    override fun deleteIfManaged(localUri: String) = Unit
}

private class FakeEditProfileAuthRepository(
    private val updateResult: Result<AuthUser>? = null,
) : AuthRepository {
    private val initialUser =
        AuthUser(
            id = "user-1",
            email = "user@example.com",
            firstName = "Ivan",
            lastName = "Petrov",
            about = "Initial bio",
            avatarUri = "https://cdn.example/avatar.jpg",
        )

    private val mutableAuthState = MutableStateFlow(AuthState(isAuthenticated = true, user = initialUser))
    private val mutableAuthEvents = MutableSharedFlow<AuthEvent>(extraBufferCapacity = 1)

    var lastProfileUpdate: UserProfileUpdate? = null
        private set

    override val authState: StateFlow<AuthState> = mutableAuthState
    override val authEvents: SharedFlow<AuthEvent> = mutableAuthEvents.asSharedFlow()

    override suspend fun login(
        email: String,
        password: String,
    ): Result<AuthUser> = Result.failure(UnsupportedOperationException())

    override suspend fun register(
        email: String,
        password: String,
        firstName: String,
        lastName: String,
        middleName: String?,
    ): Result<AuthUser> = Result.failure(UnsupportedOperationException())

    override suspend fun logout() {
        mutableAuthState.value = AuthState()
    }

    override fun isLoggedIn(): Boolean = mutableAuthState.value.isAuthenticated

    override suspend fun updateProfile(profile: UserProfileUpdate): Result<AuthUser> {
        lastProfileUpdate = profile
        return updateResult ?: run {
            val updated = initialUser.copy(about = profile.about, avatarUri = profile.avatarUri)
            mutableAuthState.value = AuthState(isAuthenticated = true, user = updated)
            Result.success(updated)
        }
    }

    override suspend fun refreshCurrentUser(): Result<AuthUser> =
        mutableAuthState.value.user?.let { Result.success(it) } ?: Result.failure(IllegalStateException())

    override suspend fun changePassword(
        currentPassword: String,
        newPassword: String,
    ): Result<Unit> = Result.failure(UnsupportedOperationException())

    override suspend fun requestPasswordReset(email: String): Result<Unit> = Result.failure(UnsupportedOperationException())

    override suspend fun validatePasswordResetToken(token: String): Result<Unit> = Result.failure(UnsupportedOperationException())

    override suspend fun confirmPasswordReset(
        token: String,
        newPassword: String,
    ): Result<Unit> = Result.failure(UnsupportedOperationException())
}
