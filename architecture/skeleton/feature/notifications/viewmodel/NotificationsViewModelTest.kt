package app.yasno.feature.notifications.viewmodel

import app.yasno.core.domain.model.Notification
import app.yasno.core.domain.model.NotificationType
import app.yasno.core.domain.model.User
import app.yasno.core.domain.repository.AuthRepository
import app.yasno.core.domain.repository.NotificationRepository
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
class NotificationsViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val notificationRepository = mockk<NotificationRepository>()
    private val authRepository = mockk<AuthRepository>()

    private val testUser = User(
        id = "u-1",
        email = "test@yasno.ru",
        firstName = "Тест",
        lastName = "Тестов",
    )

    private val testNotifications = listOf(
        Notification(
            id = "n-1",
            userId = "u-1",
            type = NotificationType.EVENT_NEW,
            title = "Новое мероприятие",
            body = "Конференция ML",
            isRead = false,
            createdAt = Instant.parse("2026-05-01T12:00:00Z"),
        ),
        Notification(
            id = "n-2",
            userId = "u-1",
            type = NotificationType.APPLICATION_STATUS,
            title = "Заявка одобрена",
            isRead = false,
            createdAt = Instant.parse("2026-05-02T12:00:00Z"),
        ),
        Notification(
            id = "n-3",
            userId = "u-1",
            type = NotificationType.SYSTEM,
            title = "Обновление",
            isRead = true,
            createdAt = Instant.parse("2026-04-30T12:00:00Z"),
        ),
    )

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        coEvery { authRepository.getCurrentUser() } returns testUser
        every { notificationRepository.observeByUser("u-1") } returns flowOf(testNotifications)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel() = NotificationsViewModel(
        notificationRepository = notificationRepository,
        authRepository = authRepository,
    )

    // ── Loading ──────────────────────────────────────────────

    @Test
    fun `init loads notifications for current user`() = runTest {
        val viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertThat(state.isLoading).isFalse()
        assertThat(state.notifications).hasSize(3)
        assertThat(state.userId).isEqualTo("u-1")
    }

    @Test
    fun `unread count is computed correctly`() = runTest {
        val viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.unreadCount).isEqualTo(2)
    }

    @Test
    fun `null user shows error`() = runTest {
        coEvery { authRepository.getCurrentUser() } returns null

        val viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertThat(state.isLoading).isFalse()
        assertThat(state.errorMessage).isNotNull()
    }

    // ── Mark as read ─────────────────────────────────────────

    @Test
    fun `markAsRead calls repository`() = runTest {
        coEvery { notificationRepository.markAsRead("n-1") } returns Result.success(Unit)

        val viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onEvent(NotificationsEvent.MarkAsRead("n-1"))
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify { notificationRepository.markAsRead("n-1") }
    }

    @Test
    fun `markAsRead failure shows error`() = runTest {
        coEvery {
            notificationRepository.markAsRead("n-1")
        } returns Result.failure(RuntimeException("DB error"))

        val viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onEvent(NotificationsEvent.MarkAsRead("n-1"))
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.errorMessage).isNotNull()
    }

    // ── Mark all as read ─────────────────────────────────────

    @Test
    fun `markAllAsRead calls repository with userId`() = runTest {
        coEvery { notificationRepository.markAllAsRead("u-1") } returns Result.success(Unit)

        val viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onEvent(NotificationsEvent.MarkAllAsRead)
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify { notificationRepository.markAllAsRead("u-1") }
    }

    // ── Delete ───────────────────────────────────────────────

    @Test
    fun `delete calls repository`() = runTest {
        coEvery { notificationRepository.deleteById("n-1") } returns Result.success(Unit)

        val viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onEvent(NotificationsEvent.Delete("n-1"))
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify { notificationRepository.deleteById("n-1") }
    }

    @Test
    fun `delete failure shows error`() = runTest {
        coEvery {
            notificationRepository.deleteById("n-1")
        } returns Result.failure(RuntimeException("Error"))

        val viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onEvent(NotificationsEvent.Delete("n-1"))
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.errorMessage).isNotNull()
    }

    // ── isEmpty ──────────────────────────────────────────────

    @Test
    fun `isEmpty returns true when no notifications`() = runTest {
        every { notificationRepository.observeByUser("u-1") } returns flowOf(emptyList())

        val viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.isEmpty).isTrue()
    }

    @Test
    fun `isEmpty returns false when notifications exist`() = runTest {
        val viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.isEmpty).isFalse()
    }

    // ── ClearError ───────────────────────────────────────────

    @Test
    fun `clearError removes error message`() = runTest {
        coEvery {
            notificationRepository.markAsRead("n-1")
        } returns Result.failure(RuntimeException("Error"))

        val viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onEvent(NotificationsEvent.MarkAsRead("n-1"))
        testDispatcher.scheduler.advanceUntilIdle()
        assertThat(viewModel.uiState.value.errorMessage).isNotNull()

        viewModel.onEvent(NotificationsEvent.ClearError)
        assertThat(viewModel.uiState.value.errorMessage).isNull()
    }
}
