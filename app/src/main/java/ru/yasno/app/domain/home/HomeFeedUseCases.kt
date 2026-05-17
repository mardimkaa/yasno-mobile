package ru.yasno.app.domain.home

import ru.yasno.app.domain.events.Event
import ru.yasno.app.domain.events.EventCategory
import ru.yasno.app.domain.events.EventsRepository
import ru.yasno.app.domain.events.toEventCategory
import ru.yasno.app.domain.session.UserRelationsRepository
import ru.yasno.app.domain.social.FeedItem
import ru.yasno.app.domain.social.SocialRepository
import javax.inject.Inject

enum class HomeFeedFormat {
    ONLINE,
    OFFLINE,
}

data class HomeFeedFilter(
    val query: String = "",
    val selectedCategory: String? = null,
    val selectedFormat: HomeFeedFormat? = null,
    val selectedLocation: String? = null,
    val selectedTags: Set<String> = emptySet(),
)

data class HomeFeedData(
    val allEvents: List<Event>,
    val socialFeedItems: List<FeedItem>,
    val socialFeedNextCursor: String? = null,
    val socialFeedHasMore: Boolean = false,
    val availableTags: List<String>,
    val availableCategories: List<String>,
    val availableLocations: List<String>,
)

data class HomeFeedSections(
    val featuredEvents: List<Event>,
    val recommendedEvents: List<Event>,
    val nearbyEvents: List<Event>,
    val filteredEvents: List<Event>,
    val hasActiveFilters: Boolean,
    val activeFilterCount: Int,
)

class LoadHomeFeedUseCase
    @Inject
    constructor(
        private val eventsRepository: EventsRepository,
        private val userRelationsRepository: UserRelationsRepository,
        private val socialRepository: SocialRepository,
    ) {
        suspend operator fun invoke(forceRefresh: Boolean = false): Result<HomeFeedData> {
            userRelationsRepository.syncUserRelations()
            return eventsRepository.getEvents(forceRefresh = forceRefresh).map { events ->
                val socialPage = socialRepository.getFeed(limit = 20).getOrNull()
                HomeFeedData(
                    allEvents = events,
                    socialFeedItems = socialPage?.items.orEmpty().filter { it.hasPublicContent() },
                    socialFeedNextCursor = socialPage?.nextCursor,
                    socialFeedHasMore = socialPage?.hasMore == true,
                    availableTags = events.flatMap { it.tags }.distinct().sorted(),
                    availableCategories =
                        EventCategory.entries
                            .map { it.code }
                            .filter { category -> events.any { it.category.toEventCategory().code == category } },
                    availableLocations =
                        events
                            .filter { !it.isOnline && it.location.isNotBlank() }
                            .map { it.location }
                            .distinct()
                            .sorted(),
                )
            }
        }
    }

private fun FeedItem.hasPublicContent(): Boolean = post != null || event != null

class FilterHomeFeedUseCase
    @Inject
    constructor() {
        operator fun invoke(
            allEvents: List<Event>,
            filter: HomeFeedFilter,
        ): HomeFeedSections {
            val query = filter.query.trim().lowercase()

            val filtered =
                allEvents.filter { event ->
                    val matchesQuery =
                        query.isEmpty() ||
                            event.title.lowercase().contains(query) ||
                            event.description.lowercase().contains(query) ||
                            event.snoName.lowercase().contains(query) ||
                            event.tags.any { it.lowercase().contains(query) }

                    val matchesCategory =
                        filter.selectedCategory == null ||
                            event.category.toEventCategory().code == filter.selectedCategory

                    val matchesFormat =
                        filter.selectedFormat == null ||
                            when (filter.selectedFormat) {
                                HomeFeedFormat.ONLINE -> event.isOnline
                                HomeFeedFormat.OFFLINE -> !event.isOnline
                            }

                    val matchesLocation =
                        filter.selectedLocation == null ||
                            event.location == filter.selectedLocation

                    val matchesTags =
                        filter.selectedTags.isEmpty() ||
                            filter.selectedTags.any { it in event.tags }

                    matchesQuery && matchesCategory && matchesFormat && matchesLocation && matchesTags
                }

            val hasActiveFilters =
                query.isNotEmpty() ||
                    filter.selectedCategory != null ||
                    filter.selectedFormat != null ||
                    filter.selectedLocation != null ||
                    filter.selectedTags.isNotEmpty()

            return HomeFeedSections(
                featuredEvents = emptyList(),
                recommendedEvents = emptyList(),
                nearbyEvents = emptyList(),
                filteredEvents = filtered,
                hasActiveFilters = hasActiveFilters,
                activeFilterCount =
                    listOfNotNull(
                        filter.selectedCategory,
                        filter.selectedFormat,
                        filter.selectedLocation,
                    ).size + filter.selectedTags.size + if (query.isNotEmpty()) 1 else 0,
            )
        }
    }
