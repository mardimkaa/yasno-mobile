package ru.yasno.app.ui.screen.events

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import ru.yasno.app.domain.events.Event
import ru.yasno.app.domain.events.EventResponsibilityInvite
import ru.yasno.app.domain.events.EventResponsible
import ru.yasno.app.domain.events.EventTagCatalog
import ru.yasno.app.domain.events.EventsRepository
import ru.yasno.app.domain.events.MyEvents
import ru.yasno.app.domain.home.FilterHomeFeedUseCase
import ru.yasno.app.domain.sno.SnoMembershipRosterEntry
import ru.yasno.app.testutil.MainDispatcherRule

class EventCatalogViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun init_loadsEventsAndAvailableFilters() =
        runTest {
            val viewModel = createViewModel(events = catalogEvents())
            advanceUntilIdle()

            assertThat(viewModel.uiState.value.filteredEvents.map { it.id })
                .containsExactly("event-online", "event-offline", "event-past")
                .inOrder()
            assertThat(viewModel.uiState.value.availableCategories).containsExactly("conference", "workshop")
            assertThat(viewModel.uiState.value.availableLocations).containsExactly("Main hall")
            assertThat(viewModel.uiState.value.availableTags.map { it.id })
                .containsExactlyElementsIn(EventTagCatalog.tags.map { it.id })
                .inOrder()
        }

    @Test
    fun onFormatSelected_filtersOnlineEvents() =
        runTest {
            val viewModel = createViewModel(events = catalogEvents())
            advanceUntilIdle()

            viewModel.onFormatSelected(EventCatalogFormat.ONLINE)

            assertThat(viewModel.uiState.value.filteredEvents.map { it.id })
                .containsExactly("event-online", "event-past")
                .inOrder()
            assertThat(viewModel.uiState.value.hasActiveFilters).isTrue()
        }

    @Test
    fun onSearchQueryChange_filtersAfterDebounce() =
        runTest {
            val viewModel = createViewModel(events = catalogEvents())
            advanceUntilIdle()

            viewModel.onSearchQueryChange("workshop")
            advanceTimeBy(300)
            runCurrent()

            assertThat(viewModel.uiState.value.filteredEvents.map { it.id }).containsExactly("event-offline")
        }

    @Test
    fun clearFilters_restoresFullCatalog() =
        runTest {
            val viewModel = createViewModel(events = catalogEvents())
            advanceUntilIdle()

            viewModel.onCategorySelected("conference")
            viewModel.onTagToggled("ai")
            viewModel.clearFilters()

            assertThat(viewModel.uiState.value.hasActiveFilters).isFalse()
            assertThat(viewModel.uiState.value.filteredEvents.map { it.id })
                .containsExactly("event-online", "event-offline", "event-past")
                .inOrder()
        }

    private fun createViewModel(events: List<Event>): EventCatalogViewModel =
        EventCatalogViewModel(
            eventsRepository = FakeCatalogEventsRepository(events),
            filterHomeFeedUseCase = FilterHomeFeedUseCase(),
        )
}

private class FakeCatalogEventsRepository(
    private val events: List<Event>,
) : EventsRepository {
    override suspend fun getEvents(forceRefresh: Boolean): Result<List<Event>> = Result.success(events)

    override suspend fun getEvent(eventId: String): Result<Event> =
        events.firstOrNull { it.id == eventId }?.let { Result.success(it) }
            ?: Result.failure(IllegalArgumentException("Not found"))

    override suspend fun getMyEvents(): Result<MyEvents> = Result.success(MyEvents())

    override suspend fun getEventResponsibleCandidates(eventId: String): Result<List<SnoMembershipRosterEntry>> =
        Result.success(emptyList())

    override suspend fun inviteEventResponsible(
        eventId: String,
        inviteeUserId: String,
        message: String,
    ): Result<EventResponsibilityInvite> = Result.failure(UnsupportedOperationException())

    override suspend fun acceptEventResponsibilityInvite(
        eventId: String,
        inviteId: String,
    ): Result<EventResponsibilityInvite> = Result.failure(UnsupportedOperationException())

    override suspend fun declineEventResponsibilityInvite(
        eventId: String,
        inviteId: String,
    ): Result<EventResponsibilityInvite> = Result.failure(UnsupportedOperationException())

    override suspend fun reorderEventResponsibles(
        eventId: String,
        userIds: List<String>,
        expectedResponsibilitiesVersion: Int?,
    ): Result<List<EventResponsible>> = Result.success(emptyList())

    override suspend fun registerForEvent(eventId: String): Result<Unit> = Result.success(Unit)

    override suspend fun unregisterFromEvent(eventId: String): Result<Unit> = Result.success(Unit)

    override suspend fun isRegistered(eventId: String): Boolean = false

    override suspend fun setReminder(eventId: String): Boolean = true

    override suspend fun removeReminder(eventId: String) = Unit

    override suspend fun hasReminder(eventId: String): Boolean = false

    override suspend fun uploadEventBanner(localUri: String): Result<String> = Result.success("https://cdn.yasno.ru/test.jpg")

    override suspend fun createEvent(event: Event): Result<Event> = Result.success(event)

    override suspend fun updateEvent(
        event: Event,
        expectedVersion: Int,
    ): Result<Event> = Result.success(event)

    override suspend fun hideEventFromWall(
        eventId: String,
        expectedVersion: Int,
        reason: String,
    ): Result<Event> = getEvent(eventId)

    override suspend fun restoreEventToWall(
        eventId: String,
        expectedVersion: Int,
        reason: String,
    ): Result<Event> = getEvent(eventId)
}

private fun catalogEvents(): List<Event> =
    listOf(
        Event(
            id = "event-online",
            title = "AI conference",
            description = "Research talks",
            date = "24.04.2026",
            time = "10:00",
            location = "",
            isOnline = true,
            organizerName = "Ivan Petrov",
            snoName = "SNO AI",
            snoId = "sno-ai",
            category = "conference",
            tags = listOf("ai", "science"),
            isFeatured = true,
        ),
        Event(
            id = "event-offline",
            title = "Mobile workshop",
            description = "Android practice",
            date = "25.04.2026",
            time = "11:00",
            location = "Main hall",
            isOnline = false,
            organizerName = "Ivan Petrov",
            snoName = "SNO Mobile",
            snoId = "sno-mobile",
            category = "workshop",
            tags = listOf("mobile"),
            isRecommended = true,
        ),
        Event(
            id = "event-past",
            title = "Past conference",
            description = "Archive",
            date = "20.04.2026",
            time = "09:00",
            location = "",
            isOnline = true,
            organizerName = "Ivan Petrov",
            snoName = "SNO AI",
            snoId = "sno-ai",
            category = "conference",
            isPast = true,
        ),
    )
