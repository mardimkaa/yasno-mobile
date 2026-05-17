package ru.yasno.app.domain.search

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import ru.yasno.app.domain.events.Event
import ru.yasno.app.domain.events.EventsRepository
import ru.yasno.app.domain.events.toEventCategory
import ru.yasno.app.domain.profile.PublicProfileRepository
import ru.yasno.app.domain.profile.PublicUserSearchResult
import ru.yasno.app.domain.session.UserRelationsRepository
import ru.yasno.app.domain.sno.Sno
import ru.yasno.app.domain.sno.SnoRepository
import javax.inject.Inject

enum class SearchContentSort {
    RELEVANCE,
    DATE,
}

data class SearchContentLoadResult(
    val events: List<Event>,
    val snoList: List<Sno>,
    val users: List<PublicUserSearchResult> = emptyList(),
    val error: String? = null,
)

data class SearchContentQuery(
    val query: String = "",
    val sort: SearchContentSort = SearchContentSort.RELEVANCE,
    val snoId: String = "",
)

data class SearchContentResult(
    val filteredEvents: List<Event>,
    val filteredSnoList: List<Sno>,
    val filteredUsers: List<PublicUserSearchResult>,
)

class LoadSearchContentUseCase
    @Inject
    constructor(
        private val eventsRepository: EventsRepository,
        private val snoRepository: SnoRepository,
        private val publicProfileRepository: PublicProfileRepository,
        private val userRelationsRepository: UserRelationsRepository,
    ) {
        suspend operator fun invoke(): SearchContentLoadResult =
            coroutineScope {
                userRelationsRepository.syncUserRelations()
                val eventsResultDeferred = async { eventsRepository.getEvents() }
                val snoResultDeferred = async { snoRepository.getSnoList() }
                val usersResultDeferred = async { publicProfileRepository.searchUsers(query = "", limit = 50) }

                val eventsResult = eventsResultDeferred.await()
                val snoResult = snoResultDeferred.await()
                val usersResult = usersResultDeferred.await()

                val error =
                    when {
                        eventsResult.isFailure && snoResult.isFailure -> "Не удалось загрузить данные"
                        eventsResult.isFailure -> "Не удалось загрузить мероприятия"
                        snoResult.isFailure -> "Не удалось загрузить сообщества"
                        else -> null
                    }

                SearchContentLoadResult(
                    events = eventsResult.getOrDefault(emptyList()),
                    snoList = snoResult.getOrDefault(emptyList()),
                    users = usersResult.getOrDefault(emptyList()),
                    error = error,
                )
            }
    }

class SearchContentUseCase
    @Inject
    constructor() {
        operator fun invoke(
            events: List<Event>,
            snoList: List<Sno>,
            users: List<PublicUserSearchResult>,
            query: SearchContentQuery,
        ): SearchContentResult {
            val normalizedQuery = query.query.lowercase().trim()

            val scopeFilteredEvents =
                if (query.snoId.isBlank()) {
                    events
                } else {
                    events.filter { it.snoId == query.snoId }
                }

            val filteredEvents =
                if (normalizedQuery.isBlank()) {
                    scopeFilteredEvents
                } else {
                    scopeFilteredEvents.filter {
                        it.title.lowercase().contains(normalizedQuery) ||
                            it.description.lowercase().contains(normalizedQuery) ||
                            it.category.toEventCategory().matchesQuery(normalizedQuery) ||
                            it.tags.any { tag -> tag.lowercase().contains(normalizedQuery) }
                    }
                }

            val sortedEvents =
                when (query.sort) {
                    SearchContentSort.RELEVANCE -> filteredEvents
                    SearchContentSort.DATE -> filteredEvents.sortedBy { it.date }
                }

            val filteredSnoList =
                if (normalizedQuery.isBlank()) {
                    snoList
                } else {
                    snoList.filter {
                        it.name.lowercase().contains(normalizedQuery) ||
                            it.description.lowercase().contains(normalizedQuery) ||
                            it.university.lowercase().contains(normalizedQuery) ||
                            it.category.lowercase().contains(normalizedQuery)
                    }
                }

            val filteredUsers =
                if (normalizedQuery.isBlank()) {
                    users
                } else {
                    users.filter {
                        it.displayName.lowercase().contains(normalizedQuery) ||
                            it.university.lowercase().contains(normalizedQuery) ||
                            it.about.lowercase().contains(normalizedQuery)
                    }
                }

            return SearchContentResult(
                filteredEvents = sortedEvents,
                filteredSnoList = filteredSnoList,
                filteredUsers = filteredUsers,
            )
        }
    }
