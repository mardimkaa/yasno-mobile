package ru.yasno.api.repository

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MixedFeedRankingTest {
    @Test
    fun deterministicFeedRandomScore_isStableForSameUserItemAndDay() {
        val first = deterministicFeedRandomScore("user-1", "post-1", "2026-05-18")
        val second = deterministicFeedRandomScore("user-1", "post-1", "2026-05-18")
        val nextDay = deterministicFeedRandomScore("user-1", "post-1", "2026-05-19")

        assertEquals(first, second)
        assertTrue(first in 0.0..1.0)
        assertTrue(nextDay in 0.0..1.0)
        assertTrue(first != nextDay)
    }

    @Test
    fun antiClusterMixedFeedCandidates_limitsSameSourceRunsWhenAlternativesExist() {
        val candidates =
            listOf(
                candidate("post-1", "POST", "sno-1"),
                candidate("post-2", "POST", "sno-1"),
                candidate("post-3", "POST", "sno-1"),
                candidate("event-1", "EVENT", "sno-2"),
                candidate("event-2", "EVENT", "sno-3"),
            )

        val mixed = antiClusterMixedFeedCandidates(candidates)

        assertTrue(
            mixed.windowed(3).none { window -> window.map { it.sourceClusterId }.distinct().size == 1 },
        )
        assertEquals(candidates.map { it.id }.toSet(), mixed.map { it.id }.toSet())
    }

    @Test
    fun rankMixedFeedCandidates_keepsPostsAndEventsInRankedResult() {
        val now = Instant.parse("2026-05-18T12:00:00Z")
        val ranked =
            rankMixedFeedCandidates(
                candidates =
                    listOf(
                        candidate("post-1", "POST", "sno-1", likesCount = 4, commentsCount = 2),
                        candidate("event-1", "EVENT", "sno-2", registrationsCount = 10, startAt = now.plusSeconds(86_400)),
                    ),
                signals = MixedFeedSignals(preferredSnoIds = setOf("sno-2")),
                viewerUserId = "user-1",
                seedDate = "2026-05-18",
                now = now,
            )

        assertEquals(setOf("POST", "EVENT"), ranked.map { it.targetType }.toSet())
    }

    private val MixedFeedCandidate.sourceClusterId: String
        get() = snoId ?: sourceId

    private fun candidate(
        id: String,
        targetType: String,
        snoId: String,
        likesCount: Int = 0,
        commentsCount: Int = 0,
        registrationsCount: Int = 0,
        startAt: Instant? = null,
    ): MixedFeedCandidate =
        MixedFeedCandidate(
            id = id,
            itemType = if (targetType == "EVENT") "EVENT_CREATED" else "POST_CREATED",
            sourceType = "SNO",
            sourceId = snoId,
            targetType = targetType,
            targetId = id,
            actorUserId = "user-1",
            snoId = snoId,
            postId = id.takeIf { targetType == "POST" },
            eventId = id.takeIf { targetType == "EVENT" },
            summary = id,
            createdAt = Instant.parse("2026-05-18T10:00:00Z"),
            rankTime = startAt ?: Instant.parse("2026-05-18T10:00:00Z"),
            likesCount = likesCount,
            commentsCount = commentsCount,
            registrationsCount = registrationsCount,
            startAt = startAt,
        )
}
