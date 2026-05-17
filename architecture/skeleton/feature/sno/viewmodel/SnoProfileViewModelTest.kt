package app.yasno.feature.sno.viewmodel

import androidx.lifecycle.SavedStateHandle
import app.yasno.core.domain.model.ApplicationStatus
import app.yasno.core.domain.model.ApprovalStatus
import app.yasno.core.domain.model.Event
import app.yasno.core.domain.model.EventStatus
import app.yasno.core.domain.model.Role
import app.yasno.core.domain.model.Sno
import app.yasno.core.domain.model.User
import app.yasno.core.domain.repository.AuthRepository
import app.yasno.core.domain.repository.EventRepository
import app.yasno.core.domain.repository.SnoRepository
import com.google.common.truth.Truth.assertThat
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class SnoProfileViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val snoRepository = mockk<SnoRepository>()
    private val eventRepository = mockk<EventRepository>()
    private val authRepository = mockk<AuthRepository>()

    private val testSno = Sno(
        id = "sno-1",
        fullName = "НОЦ Информатика",
        description = "Научный центр",
        universityId = "uni-1",
        headId = "user-head",
        memberCount = 42,
        eventCount = 5,
    )

    private val testUser = User(
        id = "user-1",
        email = "test@yasno.ru",
        firstName = "Марина",
        lastName = "Димитренко",
        role = Role.STUDENT,
    )

    private val headUser = User(
        id = "user-head",
        email = "head@yasno.ru",
        firstName = "Иван",
        lastName = "Петров",
        role = Role.LEADER,
    )

    private val testEvents = listOf(
        Event(
            id = "e-1",
            title = "Хакатон",
            startDateTime = Instant.parse("2026-04-15T10:00:00Z"),
            endDateTime = Instant.parse("2026-04-16T18:00:00Z"),
            organizerId = "user-head",
            snoId = "sno-1",
            status = EventStatus.PLANNED,
            approvalStatus = ApprovalStatus.APPROVED,
        ),
    )

    private fun savedState() = SavedStateHandle(mapOf("snoId" to "sno-1"))

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        every { eventRepository.observeEventsBySno("sno-1") } returns flowOf(testEvents)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    // ── Loading tests ────────────────────────────────────────

    @Test
    fun `init loads sno profile and events`() = runTest {
        coEvery { snoRepository.getById("sno-1") } returns testSno
        coEvery { authRepository.getCurrentUser() } returns testUser
        coEvery { authRepository.isAdmin() } returns false

        val viewModel = SnoProfileViewModel(savedState(), snoRepository, eventRepository, authRepository)
        testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertThat(state.isLoading).isFalse()
        assertThat(state.sno).isNotNull()
        assertThat(state.sno!!.fullName).isEqualTo("НОЦ Информатика")
        assertThat(state.events).hasSize(1)
    }

    @Test
    fun `null sno shows error`() = runTest {
        coEvery { snoRepository.getById("sno-1") } returns null
        coEvery { authRepository.getCurrentUser() } returns testUser
        coEvery { authRepository.isAdmin() } returns false

        val viewModel = SnoProfileViewModel(savedState(), snoRepository, eventRepository, authRepository)
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.errorMessage).isNotNull()
    }

    @Test
    fun `exception sets error message`() = runTest {
        coEvery { snoRepository.getById("sno-1") } throws RuntimeException("Network error")
        coEvery { authRepository.getCurrentUser() } returns testUser
        coEvery { authRepository.isAdmin() } returns false

        val viewModel = SnoProfileViewModel(savedState(), snoRepository, eventRepository, authRepository)
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.errorMessage).isNotNull()
    }

    // ── Role-based UI tests ──────────────────────────────────

    @Test
    fun `regular user cannot manage`() = runTest {
        coEvery { snoRepository.getById("sno-1") } returns testSno
        coEvery { authRepository.getCurrentUser() } returns testUser
        coEvery { authRepository.isAdmin() } returns false

        val viewModel = SnoProfileViewModel(savedState(), snoRepository, eventRepository, authRepository)
        testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertThat(state.canManage).isFalse()
        assertThat(state.isAdmin).isFalse()
        assertThat(state.isHead).isFalse()
    }

    @Test
    fun `head user can manage`() = runTest {
        coEvery { snoRepository.getById("sno-1") } returns testSno
        coEvery { authRepository.getCurrentUser() } returns headUser
        coEvery { authRepository.isAdmin() } returns false

        val viewModel = SnoProfileViewModel(savedState(), snoRepository, eventRepository, authRepository)
        testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertThat(state.canManage).isTrue()
        assertThat(state.isHead).isTrue()
        assertThat(state.isAdmin).isFalse()
    }

    @Test
    fun `admin can manage`() = runTest {
        coEvery { snoRepository.getById("sno-1") } returns testSno
        coEvery { authRepository.getCurrentUser() } returns testUser
        coEvery { authRepository.isAdmin() } returns true

        val viewModel = SnoProfileViewModel(savedState(), snoRepository, eventRepository, authRepository)
        testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertThat(state.canManage).isTrue()
        assertThat(state.isAdmin).isTrue()
    }

    // ── Membership tests ─────────────────────────────────────

    @Test
    fun `requestMembership success sets PENDING status`() = runTest {
        coEvery { snoRepository.getById("sno-1") } returns testSno
        coEvery { authRepository.getCurrentUser() } returns testUser
        coEvery { authRepository.isAdmin() } returns false
        coEvery { snoRepository.requestMembership("sno-1") } returns Result.success(Unit)

        val viewModel = SnoProfileViewModel(savedState(), snoRepository, eventRepository, authRepository)
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onEvent(SnoProfileEvent.RequestMembership)
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.membershipStatus).isEqualTo(ApplicationStatus.PENDING)
        assertThat(viewModel.uiState.value.isMembershipLoading).isFalse()
    }

    @Test
    fun `requestMembership failure shows error`() = runTest {
        coEvery { snoRepository.getById("sno-1") } returns testSno
        coEvery { authRepository.getCurrentUser() } returns testUser
        coEvery { authRepository.isAdmin() } returns false
        coEvery { snoRepository.requestMembership("sno-1") } returns
            Result.failure(RuntimeException("Already member"))

        val viewModel = SnoProfileViewModel(savedState(), snoRepository, eventRepository, authRepository)
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onEvent(SnoProfileEvent.RequestMembership)
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.errorMessage).isNotNull()
        assertThat(viewModel.uiState.value.membershipStatus).isNull()
    }

    // ── Retry ────────────────────────────────────────────────

    @Test
    fun `retry reloads sno profile`() = runTest {
        var callCount = 0
        coEvery { snoRepository.getById("sno-1") } answers {
            callCount++
            if (callCount == 1) throw RuntimeException("fail")
            else testSno
        }
        coEvery { authRepository.getCurrentUser() } returns testUser
        coEvery { authRepository.isAdmin() } returns false

        val viewModel = SnoProfileViewModel(savedState(), snoRepository, eventRepository, authRepository)
        testDispatcher.scheduler.advanceUntilIdle()
        assertThat(viewModel.uiState.value.errorMessage).isNotNull()

        viewModel.retry()
        testDispatcher.scheduler.advanceUntilIdle()
        assertThat(viewModel.uiState.value.sno).isNotNull()
        assertThat(viewModel.uiState.value.errorMessage).isNull()
    }
}
