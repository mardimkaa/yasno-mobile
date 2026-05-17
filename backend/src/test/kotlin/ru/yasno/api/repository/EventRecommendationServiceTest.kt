package ru.yasno.api.repository

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EventRecommendationServiceTest {
    private val now = Instant.parse("2026-05-04T09:00:00Z")

    @Test
    fun rankCandidates_excludesPastHiddenCancelledAndUnapprovedEvents() {
        val ranked = rankCandidates(
            candidates =
                listOf(
                    candidate(id = "ok", endDateTime = Instant.parse("2026-05-05T09:00:00Z")),
                    candidate(id = "past", endDateTime = Instant.parse("2026-05-03T09:00:00Z")),
                    candidate(id = "hidden", visibility = "HIDDEN"),
                    candidate(id = "cancelled", status = RECOMMENDATION_STATUS_CANCELLED),
                    candidate(id = "pending", approvalStatus = RECOMMENDATION_STATUS_PENDING),
                ),
            signals = EventRecommendationSignals(),
            now = now,
        )

        assertEquals(listOf("ok"), ranked.map { it.candidate.id })
    }

    @Test
    fun rankCandidates_putsSameCityEventAboveOtherCity() {
        val ranked = rankCandidates(
            candidates =
                listOf(
                    candidate(id = "other-city", eventCity = "kazan"),
                    candidate(id = "same-city", eventCity = "moscow"),
                ),
            signals = EventRecommendationSignals(viewerCity = "moscow"),
            now = now,
        )

        assertEquals("same-city", ranked.first().candidate.id)
    }

    @Test
    fun rankCandidates_boostsSnoMembershipAndSubscription() {
        val ranked = rankCandidates(
            candidates =
                listOf(
                    candidate(id = "plain", snoId = "sno-plain"),
                    candidate(id = "member", snoId = "sno-member"),
                    candidate(id = "subscribed", snoId = "sno-subscribed"),
                ),
            signals =
                EventRecommendationSignals(
                    approvedMemberSnoIds = setOf("sno-member"),
                    subscribedSnoIds = setOf("sno-subscribed"),
                ),
            now = now,
        )

        assertEquals("member", ranked.first().candidate.id)
        assertTrue(ranked.indexOfFirst { it.candidate.id == "subscribed" } < ranked.indexOfFirst { it.candidate.id == "plain" })
    }

    @Test
    fun rankCandidates_boostsCategoryAndTagHistory() {
        val ranked = rankCandidates(
            candidates =
                listOf(
                    candidate(id = "generic", category = "conference", tags = setOf("backend")),
                    candidate(id = "history", category = "workshop", tags = setOf("ai", "mobile")),
                ),
            signals =
                EventRecommendationSignals(
                    historyCategories = setOf("workshop"),
                    historyTags = setOf("ai"),
                ),
            now = now,
        )

        assertEquals("history", ranked.first().candidate.id)
    }

    @Test
    fun rankCandidates_doesNotLetPopularFullEventBeatAvailableRelevantEvent() {
        val ranked = rankCandidates(
            candidates =
                listOf(
                    candidate(
                        id = "popular-full",
                        eventCity = "moscow",
                        activeApplicationCount = 50,
                        maxParticipants = 50,
                    ),
                    candidate(
                        id = "available-relevant",
                        eventCity = "moscow",
                        category = "workshop",
                        activeApplicationCount = 5,
                        maxParticipants = 50,
                    ),
                ),
            signals =
                EventRecommendationSignals(
                    viewerCity = "moscow",
                    historyCategories = setOf("workshop"),
                ),
            now = now,
        )

        assertEquals("available-relevant", ranked.first().candidate.id)
    }

    @Test
    fun rankCandidates_usesDeterministicTieBreaker() {
        val ranked = rankCandidates(
            candidates =
                listOf(
                    candidate(id = "b", startDateTime = Instant.parse("2026-05-06T09:00:00Z")),
                    candidate(id = "c", startDateTime = Instant.parse("2026-05-05T09:00:00Z")),
                    candidate(id = "a", startDateTime = Instant.parse("2026-05-05T09:00:00Z")),
                ),
            signals = EventRecommendationSignals(),
            now = now,
        )

        assertEquals(listOf("a", "c", "b"), ranked.map { it.candidate.id })
    }

    private fun candidate(
        id: String,
        snoId: String = "sno-1",
        category: String? = null,
        tags: Set<String> = emptySet(),
        startDateTime: Instant = Instant.parse("2026-05-10T09:00:00Z"),
        endDateTime: Instant = Instant.parse("2026-05-10T12:00:00Z"),
        approvalStatus: String = RECOMMENDATION_STATUS_APPROVED,
        visibility: String = RECOMMENDATION_VISIBILITY_VISIBLE,
        isArchived: Boolean = false,
        status: String = "PLANNED",
        maxParticipants: Int = 0,
        eventCity: String? = null,
        activeApplicationCount: Int = 0,
        approvedApplicationCount: Int = 0,
        pendingApplicationCount: Int = 0,
        viewerApplicationStatus: String? = null,
    ): EventRecommendationCandidate =
        EventRecommendationCandidate(
            id = id,
            snoId = snoId,
            category = category,
            tags = tags,
            startDateTime = startDateTime,
            endDateTime = endDateTime,
            approvalStatus = approvalStatus,
            visibility = visibility,
            isArchived = isArchived,
            status = status,
            maxParticipants = maxParticipants,
            eventCity = eventCity,
            activeApplicationCount = activeApplicationCount,
            approvedApplicationCount = approvedApplicationCount,
            pendingApplicationCount = pendingApplicationCount,
            viewerApplicationStatus = viewerApplicationStatus,
        )
}
