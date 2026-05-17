package ru.yasno.app.ui.screen.notifications

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import ru.yasno.app.domain.notifications.AppNotification
import ru.yasno.app.domain.notifications.DeleteAllNotificationsUseCase
import ru.yasno.app.domain.notifications.DeleteNotificationUseCase
import ru.yasno.app.domain.notifications.LoadNotificationsPageUseCase
import ru.yasno.app.domain.notifications.MarkAllNotificationsReadUseCase
import ru.yasno.app.domain.notifications.MarkNotificationReadUseCase
import ru.yasno.app.domain.notifications.NotificationStatusFilter
import ru.yasno.app.domain.notifications.NotificationsRepository
import ru.yasno.app.domain.social.CursorPage
import ru.yasno.app.testutil.MainDispatcherRule

class NotificationsViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun init_loadsFirstPage() =
        runTest {
            val repository = FakeNotificationsRepository()
            repository.pages[PageKey(NotificationStatusFilter.ALL, null)] =
                CursorPage(
                    items = listOf(notification("n1")),
                    nextCursor = "cursor-2",
                    hasMore = true,
                )

            val viewModel = newViewModel(repository)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertThat(state.items.map { it.id }).containsExactly("n1")
            assertThat(state.nextCursor).isEqualTo("cursor-2")
            assertThat(state.hasMore).isTrue()
        }

    @Test
    fun loadMore_appendsNextPageWithoutDuplicates() =
        runTest {
            val repository = FakeNotificationsRepository()
            repository.pages[PageKey(NotificationStatusFilter.ALL, null)] =
                CursorPage(
                    items = listOf(notification("n1")),
                    nextCursor = "cursor-2",
                    hasMore = true,
                )
            repository.pages[PageKey(NotificationStatusFilter.ALL, "cursor-2")] =
                CursorPage(
                    items = listOf(notification("n1"), notification("n2")),
                    nextCursor = null,
                    hasMore = false,
                )

            val viewModel = newViewModel(repository)
            advanceUntilIdle()
            viewModel.loadMore()
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertThat(state.items.map { it.id }).containsExactly("n1", "n2").inOrder()
            assertThat(state.hasMore).isFalse()
        }

    @Test
    fun filterSwitch_loadsSelectedFilter() =
        runTest {
            val repository = FakeNotificationsRepository()
            repository.pages[PageKey(NotificationStatusFilter.ALL, null)] = CursorPage(listOf(notification("all")))
            repository.pages[PageKey(NotificationStatusFilter.UNREAD, null)] = CursorPage(listOf(notification("unread", isRead = false)))

            val viewModel = newViewModel(repository)
            advanceUntilIdle()
            viewModel.onFilterSelected(NotificationStatusFilter.UNREAD)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertThat(state.selectedFilter).isEqualTo(NotificationStatusFilter.UNREAD)
            assertThat(state.items.map { it.id }).containsExactly("unread")
        }

    @Test
    fun markRead_removesItemFromUnreadFilter() =
        runTest {
            val repository = FakeNotificationsRepository()
            repository.pages[PageKey(NotificationStatusFilter.ALL, null)] = CursorPage(emptyList())
            repository.pages[PageKey(NotificationStatusFilter.UNREAD, null)] = CursorPage(listOf(notification("n1", isRead = false)))

            val viewModel = newViewModel(repository)
            advanceUntilIdle()
            viewModel.onFilterSelected(NotificationStatusFilter.UNREAD)
            advanceUntilIdle()
            viewModel.onMarkRead("n1")
            advanceUntilIdle()

            assertThat(viewModel.uiState.value.items).isEmpty()
            assertThat(repository.markedRead).containsExactly("n1")
        }

    @Test
    fun delete_removesItemFromCurrentList() =
        runTest {
            val repository = FakeNotificationsRepository()
            repository.pages[PageKey(NotificationStatusFilter.ALL, null)] = CursorPage(listOf(notification("n1"), notification("n2")))

            val viewModel = newViewModel(repository)
            advanceUntilIdle()
            viewModel.onDelete("n1")
            advanceUntilIdle()

            assertThat(viewModel.uiState.value.items.map { it.id }).containsExactly("n2")
            assertThat(repository.deleted).containsExactly("n1")
        }

    private fun newViewModel(repository: FakeNotificationsRepository): NotificationsViewModel =
        NotificationsViewModel(
            loadNotificationsPageUseCase = LoadNotificationsPageUseCase(repository),
            markNotificationReadUseCase = MarkNotificationReadUseCase(repository),
            markAllNotificationsReadUseCase = MarkAllNotificationsReadUseCase(repository),
            deleteNotificationUseCase = DeleteNotificationUseCase(repository),
            deleteAllNotificationsUseCase = DeleteAllNotificationsUseCase(repository),
        )
}

private data class PageKey(
    val filter: NotificationStatusFilter,
    val cursor: String?,
)

private class FakeNotificationsRepository : NotificationsRepository {
    val pages = mutableMapOf<PageKey, CursorPage<AppNotification>>()
    val markedRead = mutableListOf<String>()
    val deleted = mutableListOf<String>()

    override suspend fun getNotifications(
        cursor: String?,
        limit: Int,
        filter: NotificationStatusFilter,
    ): Result<CursorPage<AppNotification>> = Result.success(pages[PageKey(filter, cursor)] ?: CursorPage(emptyList()))

    override suspend fun getUnreadCount(): Result<Long> = Result.success(0)

    override suspend fun markNotificationRead(id: String): Result<Unit> {
        markedRead += id
        return Result.success(Unit)
    }

    override suspend fun markAllNotificationsRead(): Result<Unit> = Result.success(Unit)

    override suspend fun deleteNotification(id: String): Result<Unit> {
        deleted += id
        return Result.success(Unit)
    }

    override suspend fun deleteAllNotifications(): Result<Unit> = Result.success(Unit)
}

private fun notification(
    id: String,
    isRead: Boolean = false,
): AppNotification =
    AppNotification(
        id = id,
        title = "Title $id",
        body = "Body $id",
        isRead = isRead,
    )
