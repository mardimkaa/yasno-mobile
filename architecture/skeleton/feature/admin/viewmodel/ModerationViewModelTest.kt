package app.yasno.feature.admin.viewmodel

import app.yasno.core.domain.model.ApplicationStatus
import app.yasno.core.domain.model.Event
import app.yasno.core.domain.model.EventApplication
import app.yasno.core.domain.model.User
import app.yasno.core.domain.repository.ApplicationRepository
import app.yasno.core.domain.repository.AuthRepository
import app.yasno.core.domain.repository.EventRepository
import app.yasno.core.domain.repository.UserRepository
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
class ModerationViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val authRepository = mockk<AuthRepository>()
    private val applicationRepository = mockk<ApplicationRepository>()
    private val eventRepository = mockk<EventRepository>()
    private val userRepository = mockk<UserRepository>()

    private val testUser = User(
        id = "u-1",
        email = "ivanov@uni.ru",
        firstName = "Пётр",
        lastName = "Иванов",
    )

    private val testEvent = Event(
        id = "e-1",
        title = "Конференция ML",
        startDateTime = Instant.parse("2026-06-01T10:00:00Z"),
        endDateTime = Instant.parse("2026-06-01T18:00:00Z"),
        organizerId = "u-org",
        snoId = "sno-1",
    )

    private val testApplications = listOf(
        EventApplication(
            id = "a-1",
            userId = "u-1",
            eventId = "e-1",
            status = ApplicationStatus.PENDING,
            createdAt = Instant.parse("2026-05-01T12:00:00Z"),
        ),
        EventApplication(
            id = "a-2",
            userId = "u-2",
            eventId = "e-1",
            status = ApplicationStatus.APPROVED,
            createdAt = Instant.parse("2026-05-02T12:00:00Z"),
        ),
        EventApplication(
            id = "a-3",
            userId = "u-3",
            eventId = "e-1",
            status = ApplicationStatus.PENDING,
            createdAt = Instant.parse("2026-05-03T12:00:00Z"),
        ),
    )

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        coEvery { authRepository.isAdmin() } returns true
        every { applicationRepository.observeAll() } returns flowOf(testApplications)
        coEvery { userRepository.getById(any()) } returns testUser
        coEvery { eventRepository.getById(any()) } returns testEvent
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel() = ModerationViewModel(
        authRepository = authRepository,
        applicationRepository = applicationRepository,
        eventRepository = eventRepository,
        userRepository = userRepository,
    )

    // ── Access control ───────────────────────────────────────

    @Test
    fun `non-admin user sees access denied`() = runTest {
        coEvery { authRepository.isAdmin() } returns false

        val viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertThat(state.isAccessDenied).isTrue()
        assertThat(state.isLoading).isFalse()
    }

    @Test
    fun `admin user loads applications`() = runTest {
        val viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertThat(state.isAccessDenied).isFalse()
        assertThat(state.isLoading).isFalse()
        assertThat(state.allApplications).hasSize(3)
    }

    // ── Default filter is PENDING ────────────────────────────

    @Test
    fun `default filter shows only pending applications`() = runTest {
        val viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertThat(state.currentFilter).isEqualTo(ApplicationFilter.PENDING)
        assertThat(state.filteredApplications).hasSize(2)
        assertThat(state.filteredApplications.all {
            it.status == ApplicationStatus.PENDING
        }).isTrue()
    }

    // ── Filter switching ─────────────────────────────────────

    @Test
    fun `filter ALL shows all applications`() = runTest {
        val viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onEvent(ModerationEvent.FilterChanged(ApplicationFilter.ALL))

        val state = viewModel.uiState.value
        assertThat(state.currentFilter).isEqualTo(ApplicationFilter.ALL)
        assertThat(state.filteredApplications).hasSize(3)
    }

    @Test
    fun `filter APPROVED shows only approved applications`() = runTest {
        val viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onEvent(ModerationEvent.FilterChanged(ApplicationFilter.APPROVED))

        val state = viewModel.uiState.value
        assertThat(state.filteredApplications).hasSize(1)
        assertThat(state.filteredApplications[0].status).isEqualTo(ApplicationStatus.APPROVED)
    }

    // ── Approve flow ─────────────────────────────────────────

    @Test
    fun `approve calls updateStatus with APPROVED`() = runTest {
        coEvery {
            applicationRepository.updateStatus("a-1", ApplicationStatus.APPROVED)
        } returns Result.success(Unit)

        val viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onEvent(ModerationEvent.Approve("a-1"))
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify { applicationRepository.updateStatus("a-1", ApplicationStatus.APPROVED) }
    }

    @Test
    fun `approve updates application status in state`() = runTest {
        coEvery {
            applicationRepository.updateStatus("a-1", ApplicationStatus.APPROVED)
        } returns Result.success(Unit)

        val viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onEvent(ModerationEvent.Approve("a-1"))
        testDispatcher.scheduler.advanceUntilIdle()

        val approved = viewModel.uiState.value.allApplications.first { it.id == "a-1" }
        assertThat(approved.status).isEqualTo(ApplicationStatus.APPROVED)
    }

    @Test
    fun `approve removes application from pending filter`() = runTest {
        coEvery {
            applicationRepository.updateStatus("a-1", ApplicationStatus.APPROVED)
        } returns Result.success(Unit)

        val viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        // Default filter is PENDING — should have 2 items
        assertThat(viewModel.uiState.value.filteredApplications).hasSize(2)

        viewModel.onEvent(ModerationEvent.Approve("a-1"))
        testDispatcher.scheduler.advanceUntilIdle()

        // After approving a-1, only a-3 remains in PENDING filter
        assertThat(viewModel.uiState.value.filteredApplications).hasSize(1)
        assertThat(viewModel.uiState.value.filteredApplications[0].id).isEqualTo("a-3")
    }

    // ── Reject flow ──────────────────────────────────────────

    @Test
    fun `reject calls updateStatus with REJECTED`() = runTest {
        coEvery {
            applicationRepository.updateStatus("a-1", ApplicationStatus.REJECTED)
        } returns Result.success(Unit)

        val viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onEvent(ModerationEvent.Reject("a-1"))
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify { applicationRepository.updateStatus("a-1", ApplicationStatus.REJECTED) }
    }

    // ── Processing indicator ─────────────────────────────────

    @Test
    fun `processing indicator is set during status update`() = runTest {
        coEvery {
            applicationRepository.updateStatus("a-1", ApplicationStatus.APPROVED)
        } returns Result.success(Unit)

        val viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onEvent(ModerationEvent.Approve("a-1"))

        // Before dispatching — processingApplicationId should be set
        assertThat(viewModel.uiState.value.processingApplicationId).isEqualTo("a-1")

        testDispatcher.scheduler.advanceUntilIdle()

        // After completion — processingApplicationId should be cleared
        assertThat(viewModel.uiState.value.processingApplicationId).isNull()
    }

    // ── Error handling ───────────────────────────────────────

    @Test
    fun `updateStatus failure shows error and clears processing`() = runTest {
        coEvery {
            applicationRepository.updateStatus("a-1", ApplicationStatus.APPROVED)
        } returns Result.failure(RuntimeException("Network error"))

        val viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onEvent(ModerationEvent.Approve("a-1"))
        testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertThat(state.errorMessage).isNotNull()
        assertThat(state.processingApplicationId).isNull()
    }

    @Test
    fun `clearError removes error message`() = runTest {
        coEvery {
            applicationRepository.updateStatus("a-1", ApplicationStatus.APPROVED)
        } returns Result.failure(RuntimeException("Error"))

        val viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onEvent(ModerationEvent.Approve("a-1"))
        testDispatcher.scheduler.advanceUntilIdle()
        assertThat(viewModel.uiState.value.errorMessage).isNotNull()

        viewModel.onEvent(ModerationEvent.ClearError)

        assertThat(viewModel.uiState.value.errorMessage).isNull()
    }

    // ── isEmpty ──────────────────────────────────────────────

    @Test
    fun `isEmpty returns true when filtered list is empty`() = runTest {
        val viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onEvent(ModerationEvent.FilterChanged(ApplicationFilter.REJECTED))

        assertThat(viewModel.uiState.value.isEmpty).isTrue()
    }

    @Test
    fun `isEmpty returns false when filtered list has items`() = runTest {
        val viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.isEmpty).isFalse()
    }

    // ── Enrichment ───────────────────────────────────────────

    @Test
    fun `applications are enriched with user and event data`() = runTest {
        val viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        val first = viewModel.uiState.value.allApplications.first()
        assertThat(first.userName).isEqualTo("Иванов Пётр")
        assertThat(first.userEmail).isEqualTo("ivanov@uni.ru")
        assertThat(first.eventTitle).isEqualTo("Конференция ML")
    }
}
