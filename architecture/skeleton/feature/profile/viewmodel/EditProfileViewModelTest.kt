package app.yasno.feature.profile.viewmodel

import app.cash.turbine.test
import app.yasno.core.domain.model.Role
import app.yasno.core.domain.model.User
import app.yasno.core.domain.repository.AuthRepository
import app.yasno.core.domain.repository.UserRepository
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
class EditProfileViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val authRepository = mockk<AuthRepository>()
    private val userRepository = mockk<UserRepository>()

    private val testUser = User(
        id = "user-1",
        email = "marina@yasno.ru",
        firstName = "Марина",
        lastName = "Димитренко",
        middleName = "Алексеевна",
        role = Role.STUDENT,
        profileDescription = "Студентка",
    )

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(): EditProfileViewModel {
        coEvery { authRepository.getCurrentUser() } returns testUser
        return EditProfileViewModel(authRepository, userRepository)
    }

    // ── Profile loading ──────────────────────────────────────

    @Test
    fun `init loads current user into form fields`() = runTest {
        val viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertThat(state.firstName).isEqualTo("Марина")
        assertThat(state.lastName).isEqualTo("Димитренко")
        assertThat(state.middleName).isEqualTo("Алексеевна")
        assertThat(state.email).isEqualTo("marina@yasno.ru")
        assertThat(state.description).isEqualTo("Студентка")
        assertThat(state.isLoading).isFalse()
    }

    @Test
    fun `init with null user shows error`() = runTest {
        coEvery { authRepository.getCurrentUser() } returns null
        val viewModel = EditProfileViewModel(authRepository, userRepository)
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.errorMessage).isNotNull()
    }

    // ── Field change tests ───────────────────────────────────

    @Test
    fun `FirstNameChanged updates firstName and clears error`() = runTest {
        val viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onEvent(EditProfileFormEvent.FirstNameChanged("Анна"))
        assertThat(viewModel.uiState.value.firstName).isEqualTo("Анна")
        assertThat(viewModel.uiState.value.firstNameError).isNull()
    }

    @Test
    fun `EmailChanged updates email and clears error`() = runTest {
        val viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onEvent(EditProfileFormEvent.EmailChanged("anna@yasno.ru"))
        assertThat(viewModel.uiState.value.email).isEqualTo("anna@yasno.ru")
        assertThat(viewModel.uiState.value.emailError).isNull()
    }

    // ── Validation tests ─────────────────────────────────────

    @Test
    fun `save with invalid firstName shows firstNameError`() = runTest {
        val viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onEvent(EditProfileFormEvent.FirstNameChanged("bad"))
        viewModel.onEvent(EditProfileFormEvent.Save)
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.firstNameError).isNotNull()
        coVerify(exactly = 0) { userRepository.updateProfile(any()) }
    }

    @Test
    fun `save with empty lastName shows lastNameError`() = runTest {
        val viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onEvent(EditProfileFormEvent.LastNameChanged(""))
        viewModel.onEvent(EditProfileFormEvent.Save)
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.lastNameError).isNotNull()
    }

    @Test
    fun `save with invalid email shows emailError`() = runTest {
        val viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onEvent(EditProfileFormEvent.EmailChanged("not-an-email"))
        viewModel.onEvent(EditProfileFormEvent.Save)
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.emailError).isNotNull()
    }

    @Test
    fun `save with too long description shows descriptionError`() = runTest {
        val viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onEvent(EditProfileFormEvent.DescriptionChanged("A".repeat(501)))
        viewModel.onEvent(EditProfileFormEvent.Save)
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.descriptionError).isNotNull()
    }

    // ── Save flow ────────────────────────────────────────────

    @Test
    fun `save with valid data calls repository and emits Saved`() = runTest {
        coEvery { userRepository.updateProfile(any()) } returns Result.success(Unit)
        val viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.events.test {
            viewModel.onEvent(EditProfileFormEvent.Save)
            testDispatcher.scheduler.advanceUntilIdle()

            val event = awaitItem()
            assertThat(event).isEqualTo(EditProfileUiEvent.Saved)
        }

        coVerify(exactly = 1) { userRepository.updateProfile(any()) }
        assertThat(viewModel.uiState.value.isSaving).isFalse()
    }

    @Test
    fun `save sets isSaving during call`() = runTest {
        coEvery { userRepository.updateProfile(any()) } coAnswers {
            kotlinx.coroutines.delay(1000)
            Result.success(Unit)
        }
        val viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onEvent(EditProfileFormEvent.Save)
        testDispatcher.scheduler.advanceTimeBy(100)
        assertThat(viewModel.uiState.value.isSaving).isTrue()

        testDispatcher.scheduler.advanceUntilIdle()
        assertThat(viewModel.uiState.value.isSaving).isFalse()
    }

    @Test
    fun `save failure shows errorMessage`() = runTest {
        coEvery { userRepository.updateProfile(any()) } returns
            Result.failure(RuntimeException("Server error"))
        val viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onEvent(EditProfileFormEvent.Save)
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.errorMessage).isNotNull()
        assertThat(viewModel.uiState.value.isSaving).isFalse()
    }

    // ── Security: no password in state ───────────────────────

    @Test
    fun `uiState does not contain password fields`() {
        // Compile-time guarantee: EditProfileUiState has no password property
        val state = EditProfileUiState()
        val fields = state::class.java.declaredFields.map { it.name }
        assertThat(fields).doesNotContain("password")
        assertThat(fields).doesNotContain("currentPassword")
        assertThat(fields).doesNotContain("newPassword")
    }
}
