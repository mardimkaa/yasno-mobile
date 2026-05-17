package app.yasno.feature.home.viewmodel

import app.cash.turbine.test
import app.yasno.core.domain.model.ApprovalStatus
import app.yasno.core.domain.model.Event
import app.yasno.core.domain.model.EventStatus
import app.yasno.core.domain.repository.EventRepository
import com.google.common.truth.Truth.assertThat
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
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
class HomeViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val eventRepository = mockk<EventRepository>()

    private val testEvents = listOf(
        Event(
            id = "event-1",
            title = "Хакатон 2026",
            description = "Весенний хакатон",
            startDateTime = Instant.parse("2026-04-15T10:00:00Z"),
            endDateTime = Instant.parse("2026-04-16T18:00:00Z"),
            organizerId = "user-1",
            snoId = "sno-1",
            bannerImageUrl = "https://example.com/banner.jpg",
            status = EventStatus.PLANNED,
            approvalStatus = ApprovalStatus.APPROVED,
        ),
        Event(
            id = "event-2",
            title = "Семинар",
            startDateTime = Instant.parse("2026-04-20T14:00:00Z"),
            endDateTime = Instant.parse("2026-04-20T17:00:00Z"),
            organizerId = "user-2",
            snoId = "sno-1",
            status = EventStatus.PLANNED,
            approvalStatus = ApprovalStatus.APPROVED,
        ),
    )

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(): HomeViewModel {
        return HomeViewModel(eventRepository)
    }

    // ── Loading → Success ────────────────────────────────────

    @Test
    fun `initial state is loading then populates events`() = runTest {
        every { eventRepository.observeApprovedEvents() } returns flowOf(testEvents)

        val viewModel = createViewModel()

        viewModel.uiState.test {
            // Initial empty state
            val initial = awaitItem()
            assertThat(initial.isLoading).isFalse()
            assertThat(initial.events).isEmpty()

            // Loading
            val loading = awaitItem()
            assertThat(loading.isLoading).isTrue()

            // Success
            val success = awaitItem()
            assertThat(success.isLoading).isFalse()
            assertThat(success.events).hasSize(2)
            assertThat(success.events[0].title).isEqualTo("Хакатон 2026")
            assertThat(success.errorMessage).isNull()

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `featured events contain only events with bannerImageUrl`() = runTest {
        every { eventRepository.observeApprovedEvents() } returns flowOf(testEvents)

        val viewModel = createViewModel()

        viewModel.uiState.test {
            skipItems(2) // initial + loading

            val success = awaitItem()
            assertThat(success.featuredEvents).hasSize(1)
            assertThat(success.featuredEvents[0].id).isEqualTo("event-1")

            cancelAndIgnoreRemainingEvents()
        }
    }

    // ── Error state ──────────────────────────────────────────

    @Test
    fun `error from repository sets errorMessage`() = runTest {
        every { eventRepository.observeApprovedEvents() } returns flow {
            throw RuntimeException("Network error")
        }

        val viewModel = createViewModel()

        viewModel.uiState.test {
            skipItems(1) // initial

            val loading = awaitItem()
            assertThat(loading.isLoading).isTrue()

            val error = awaitItem()
            assertThat(error.isLoading).isFalse()
            assertThat(error.errorMessage).isNotNull()
            assertThat(error.events).isEmpty()

            cancelAndIgnoreRemainingEvents()
        }
    }

    // ── Empty state ──────────────────────────────────────────

    @Test
    fun `empty list shows isEmpty true`() = runTest {
        every { eventRepository.observeApprovedEvents() } returns flowOf(emptyList())

        val viewModel = createViewModel()

        viewModel.uiState.test {
            skipItems(2) // initial + loading

            val empty = awaitItem()
            assertThat(empty.isEmpty).isTrue()
            assertThat(empty.events).isEmpty()

            cancelAndIgnoreRemainingEvents()
        }
    }

    // ── Refresh ──────────────────────────────────────────────

    @Test
    fun `refresh sets isRefreshing and reloads events`() = runTest {
        val eventsFlow = MutableSharedFlow<List<Event>>()
        every { eventRepository.observeApprovedEvents() } returns eventsFlow

        val viewModel = createViewModel()

        viewModel.uiState.test {
            skipItems(1) // initial

            val loading = awaitItem()
            assertThat(loading.isLoading).isTrue()

            // Emit initial data
            eventsFlow.emit(testEvents)
            val loaded = awaitItem()
            assertThat(loaded.events).hasSize(2)

            // Trigger refresh
            viewModel.onEvent(HomeEvent.Refresh)
            val refreshing = awaitItem()
            assertThat(refreshing.isRefreshing).isTrue()

            cancelAndIgnoreRemainingEvents()
        }
    }

    // ── Retry ────────────────────────────────────────────────

    @Test
    fun `retry clears error and reloads`() = runTest {
        var callCount = 0
        every { eventRepository.observeApprovedEvents() } answers {
            callCount++
            if (callCount == 1) {
                flow { throw RuntimeException("Network error") }
            } else {
                flowOf(testEvents)
            }
        }

        val viewModel = createViewModel()

        viewModel.uiState.test {
            skipItems(1) // initial

            // First call: loading → error
            awaitItem() // loading
            val error = awaitItem()
            assertThat(error.errorMessage).isNotNull()

            // Retry
            viewModel.onEvent(HomeEvent.Retry)
            val retryLoading = awaitItem()
            assertThat(retryLoading.isLoading).isTrue()
            assertThat(retryLoading.errorMessage).isNull()

            // Second call succeeds
            // loading state from onStart
            val loading2 = awaitItem()

            val success = awaitItem()
            assertThat(success.events).hasSize(2)
            assertThat(success.errorMessage).isNull()

            cancelAndIgnoreRemainingEvents()
        }
    }

    // ── ClearError ───────────────────────────────────────────

    @Test
    fun `ClearError event clears errorMessage`() = runTest {
        every { eventRepository.observeApprovedEvents() } returns flow {
            throw RuntimeException("fail")
        }

        val viewModel = createViewModel()

        viewModel.uiState.test {
            skipItems(2) // initial + loading

            val error = awaitItem()
            assertThat(error.errorMessage).isNotNull()

            viewModel.onEvent(HomeEvent.ClearError)
            val cleared = awaitItem()
            assertThat(cleared.errorMessage).isNull()

            cancelAndIgnoreRemainingEvents()
        }
    }
}
