package ru.yasno.api.repository

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import org.jetbrains.exposed.sql.Op
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.greaterEq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.inList
import org.jetbrains.exposed.sql.SqlExpressionBuilder.neq
import org.jetbrains.exposed.sql.SortOrder
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.select
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import ru.yasno.api.model.EventApplications
import ru.yasno.api.model.EventDto
import ru.yasno.api.model.EventResponsibilities
import ru.yasno.api.model.Events
import ru.yasno.api.model.PaginatedResponse
import ru.yasno.api.model.SnoMembers
import ru.yasno.api.model.SnoSubscriptions
import ru.yasno.api.model.Snos
import ru.yasno.api.model.Universities
import ru.yasno.api.model.Users
import java.time.Duration
import java.time.Instant
import kotlin.math.min

object EventRecommendationService {
    fun findRecommendations(
        page: Int,
        size: Int,
        viewerUserId: String,
    ): PaginatedResponse<EventDto> = transaction {
        val now = Instant.now()
        val candidateRows =
            Events.selectAll()
                .where { recommendationEligibilityCondition(now) }
                .orderBy(Events.startDateTime, SortOrder.ASC)
                .orderBy(Events.id, SortOrder.ASC)
                .toList()

        if (candidateRows.isEmpty()) {
            return@transaction PaginatedResponse(
                content = emptyList(),
                page = page,
                size = size,
                totalElements = 0,
                totalPages = 0,
            )
        }

        val eventIds = candidateRows.map { it[Events.id] }
        val snoIds = candidateRows.map { it[Events.snoId] }.distinct()
        val snoSignalsById = loadSnoSignals(snoIds)
        val applicationStatsByEvent = loadApplicationStats(eventIds)
        val viewerApplicationsByEvent = loadViewerApplications(viewerUserId, eventIds)
        val signals = loadViewerSignals(viewerUserId)

        val rowsById = candidateRows.associateBy { it[Events.id] }
        val candidates =
            candidateRows.map { row ->
                val eventId = row[Events.id]
                val snoSignal = snoSignalsById[row[Events.snoId]]
                val stats = applicationStatsByEvent[eventId] ?: ApplicationStats()
                EventRecommendationCandidate(
                    id = eventId,
                    snoId = row[Events.snoId],
                    category = row[Events.category],
                    tags = decodeTags(row[Events.tags]).toSet(),
                    startDateTime = row[Events.startDateTime],
                    endDateTime = row[Events.endDateTime],
                    approvalStatus = row[Events.approvalStatus],
                    visibility = row[Events.visibility],
                    isArchived = row[Events.isArchived],
                    status = row[Events.status],
                    maxParticipants = row[Events.maxParticipants],
                    eventCity = snoSignal?.city,
                    activeApplicationCount = stats.active,
                    approvedApplicationCount = stats.approved,
                    pendingApplicationCount = stats.pending,
                    viewerApplicationStatus = viewerApplicationsByEvent[eventId],
                )
            }

        val ranked = rankCandidates(candidates, signals, now)
        val safePage = page.coerceAtLeast(0)
        val safeSize = size.coerceAtLeast(1)
        val pageItems =
            ranked
                .drop(safePage * safeSize)
                .take(safeSize)
                .mapNotNull { scored -> rowsById[scored.candidate.id]?.toEventDto(viewerUserId) }

        PaginatedResponse(
            content = pageItems,
            page = safePage,
            size = safeSize,
            totalElements = ranked.size.toLong(),
            totalPages = ((ranked.size + safeSize - 1) / safeSize),
        )
    }

    private fun recommendationEligibilityCondition(now: Instant): Op<Boolean> =
        (Events.approvalStatus eq RECOMMENDATION_STATUS_APPROVED) and
            (Events.visibility eq RECOMMENDATION_VISIBILITY_VISIBLE) and
            (Events.isArchived eq false) and
            (Events.status neq RECOMMENDATION_STATUS_CANCELLED) and
            (Events.endDateTime greaterEq now)

    private fun loadSnoSignals(snoIds: List<String>): Map<String, SnoSignal> {
        if (snoIds.isEmpty()) return emptyMap()

        val snoRows =
            Snos.selectAll()
                .where { Snos.id inList snoIds }
                .toList()
        val universityIds = snoRows.map { it[Snos.universityId] }.distinct()
        val cityByUniversityId =
            if (universityIds.isEmpty()) {
                emptyMap()
            } else {
                Universities.selectAll()
                    .where { Universities.id inList universityIds }
                    .associate { row -> row[Universities.id] to row[Universities.city].normalizeSignal() }
            }

        return snoRows.associate { row ->
            val universityId = row[Snos.universityId]
            row[Snos.id] to
                SnoSignal(
                    universityId = universityId,
                    city = cityByUniversityId[universityId],
                )
        }
    }

    private fun loadApplicationStats(eventIds: List<String>): Map<String, ApplicationStats> {
        if (eventIds.isEmpty()) return emptyMap()

        val mutableStats = mutableMapOf<String, ApplicationStats>()
        EventApplications.selectAll()
            .where { EventApplications.eventId inList eventIds }
            .forEach { row ->
                val eventId = row[EventApplications.eventId]
                val current = mutableStats[eventId] ?: ApplicationStats()
                val updated =
                    when (row[EventApplications.status]) {
                        RECOMMENDATION_STATUS_APPROVED -> current.copy(approved = current.approved + 1, active = current.active + 1)
                        RECOMMENDATION_STATUS_PENDING -> current.copy(pending = current.pending + 1, active = current.active + 1)
                        else -> current
                    }
                mutableStats[eventId] = updated
            }
        return mutableStats
    }

    private fun loadViewerApplications(
        viewerUserId: String,
        eventIds: List<String>,
    ): Map<String, String> {
        if (eventIds.isEmpty()) return emptyMap()
        return EventApplications.selectAll()
            .where {
                (EventApplications.userId eq viewerUserId) and
                    (EventApplications.eventId inList eventIds)
            }
            .associate { row -> row[EventApplications.eventId] to row[EventApplications.status] }
    }

    private fun loadViewerSignals(viewerUserId: String): EventRecommendationSignals {
        val viewerUniversityId =
            Users.select(Users.universityId)
                .where { Users.id eq viewerUserId }
                .singleOrNull()
                ?.get(Users.universityId)
        val viewerCity =
            viewerUniversityId?.let { universityId ->
                Universities.select(Universities.city)
                    .where { Universities.id eq universityId }
                    .singleOrNull()
                    ?.get(Universities.city)
                    .normalizeSignal()
            }

        val approvedMemberSnoIds = mutableSetOf<String>()
        val pendingMemberSnoIds = mutableSetOf<String>()
        SnoMembers.selectAll()
            .where { SnoMembers.userId eq viewerUserId }
            .forEach { row ->
                when (row[SnoMembers.status]) {
                    RECOMMENDATION_STATUS_APPROVED -> approvedMemberSnoIds += row[SnoMembers.snoId]
                    RECOMMENDATION_STATUS_PENDING -> pendingMemberSnoIds += row[SnoMembers.snoId]
                }
            }

        val subscribedSnoIds =
            SnoSubscriptions.selectAll()
                .where { SnoSubscriptions.userId eq viewerUserId }
                .map { it[SnoSubscriptions.snoId] }
                .toSet()

        val responsibleSnoIds =
            EventResponsibilities.selectAll()
                .where { EventResponsibilities.userId eq viewerUserId }
                .map { it[EventResponsibilities.snoId] }
                .toSet()

        val historicalEventIds =
            EventApplications.selectAll()
                .where {
                    (EventApplications.userId eq viewerUserId) and
                        (EventApplications.status neq RECOMMENDATION_STATUS_REJECTED)
                }
                .map { it[EventApplications.eventId] }
                .distinct()

        val historySnoIds = mutableSetOf<String>()
        val historyCategories = mutableSetOf<String>()
        val historyTags = mutableSetOf<String>()
        if (historicalEventIds.isNotEmpty()) {
            Events.selectAll()
                .where { Events.id inList historicalEventIds }
                .forEach { row ->
                    historySnoIds += row[Events.snoId]
                    row[Events.category]?.let { historyCategories += it }
                    historyTags += decodeTags(row[Events.tags])
                }
        }

        return EventRecommendationSignals(
            viewerCity = viewerCity,
            approvedMemberSnoIds = approvedMemberSnoIds,
            pendingMemberSnoIds = pendingMemberSnoIds,
            subscribedSnoIds = subscribedSnoIds,
            responsibleSnoIds = responsibleSnoIds,
            historySnoIds = historySnoIds,
            historyCategories = historyCategories,
            historyTags = historyTags,
        )
    }
}

internal data class EventRecommendationCandidate(
    val id: String,
    val snoId: String,
    val category: String? = null,
    val tags: Set<String> = emptySet(),
    val startDateTime: Instant,
    val endDateTime: Instant,
    val approvalStatus: String = RECOMMENDATION_STATUS_APPROVED,
    val visibility: String = RECOMMENDATION_VISIBILITY_VISIBLE,
    val isArchived: Boolean = false,
    val status: String = "PLANNED",
    val maxParticipants: Int = 0,
    val eventCity: String? = null,
    val activeApplicationCount: Int = 0,
    val approvedApplicationCount: Int = 0,
    val pendingApplicationCount: Int = 0,
    val viewerApplicationStatus: String? = null,
)

internal data class EventRecommendationSignals(
    val viewerCity: String? = null,
    val approvedMemberSnoIds: Set<String> = emptySet(),
    val pendingMemberSnoIds: Set<String> = emptySet(),
    val subscribedSnoIds: Set<String> = emptySet(),
    val responsibleSnoIds: Set<String> = emptySet(),
    val historySnoIds: Set<String> = emptySet(),
    val historyCategories: Set<String> = emptySet(),
    val historyTags: Set<String> = emptySet(),
)

internal data class ScoredEventRecommendation(
    val candidate: EventRecommendationCandidate,
    val score: Double,
)

internal fun rankCandidates(
    candidates: List<EventRecommendationCandidate>,
    signals: EventRecommendationSignals,
    now: Instant,
): List<ScoredEventRecommendation> =
    candidates
        .filter { isRecommendationEligible(it, now) }
        .map { candidate -> ScoredEventRecommendation(candidate, scoreCandidate(candidate, signals, now)) }
        .sortedWith(
            compareByDescending<ScoredEventRecommendation> { it.score }
                .thenBy { it.candidate.startDateTime }
                .thenBy { it.candidate.id },
        )

internal fun isRecommendationEligible(
    candidate: EventRecommendationCandidate,
    now: Instant,
): Boolean =
    candidate.approvalStatus == RECOMMENDATION_STATUS_APPROVED &&
        candidate.visibility == RECOMMENDATION_VISIBILITY_VISIBLE &&
        !candidate.isArchived &&
        candidate.status != RECOMMENDATION_STATUS_CANCELLED &&
        !candidate.endDateTime.isBefore(now)

internal fun scoreCandidate(
    candidate: EventRecommendationCandidate,
    signals: EventRecommendationSignals,
    now: Instant,
): Double {
    var score = 10.0

    if (signals.viewerCity != null && candidate.eventCity == signals.viewerCity) {
        score += 18.0
    }
    if (candidate.snoId in signals.approvedMemberSnoIds) {
        score += 22.0
    }
    if (candidate.snoId in signals.pendingMemberSnoIds) {
        score += 8.0
    }
    if (candidate.snoId in signals.subscribedSnoIds) {
        score += 12.0
    }
    if (candidate.snoId in signals.responsibleSnoIds) {
        score += 14.0
    }
    if (candidate.snoId in signals.historySnoIds) {
        score += 12.0
    }
    if (candidate.category != null && candidate.category in signals.historyCategories) {
        score += 10.0
    }

    val tagOverlap = candidate.tags.intersect(signals.historyTags).size
    score += min(tagOverlap, 3) * 4.0

    score += min(candidate.activeApplicationCount, 20) * 0.5
    score += dateProximityScore(candidate.startDateTime, now)

    when (candidate.viewerApplicationStatus) {
        RECOMMENDATION_STATUS_APPROVED -> score -= 35.0
        RECOMMENDATION_STATUS_PENDING -> score -= 22.0
    }

    score += capacityScore(candidate)

    return score
}

private fun dateProximityScore(
    startDateTime: Instant,
    now: Instant,
): Double {
    val daysUntilStart = Duration.between(now, startDateTime).toHours() / 24.0
    return when {
        daysUntilStart <= 0.0 -> 8.0
        daysUntilStart <= 3.0 -> 14.0
        daysUntilStart <= 14.0 -> 9.0
        daysUntilStart <= 45.0 -> 4.0
        daysUntilStart > 120.0 -> -8.0
        daysUntilStart > 90.0 -> -4.0
        else -> 0.0
    }
}

private fun capacityScore(candidate: EventRecommendationCandidate): Double {
    val maxParticipants = candidate.maxParticipants
    if (maxParticipants <= 0) return 0.0

    val fillRatio = candidate.activeApplicationCount.toDouble() / maxParticipants
    return when {
        fillRatio >= 1.0 -> -30.0
        fillRatio >= 0.9 -> -10.0
        fillRatio >= 0.75 -> -4.0
        fillRatio in 0.2..0.7 -> 2.0
        else -> 0.0
    }
}

private data class ApplicationStats(
    val approved: Int = 0,
    val pending: Int = 0,
    val active: Int = 0,
)

private data class SnoSignal(
    val universityId: String,
    val city: String?,
)

private val RecommendationTagListSerializer = ListSerializer(String.serializer())

private fun decodeTags(value: String): List<String> =
    try {
        Json.decodeFromString(RecommendationTagListSerializer, value)
    } catch (_: Exception) {
        emptyList()
    }

private fun String?.normalizeSignal(): String? = this?.trim()?.lowercase()?.takeIf { it.isNotBlank() }

internal const val RECOMMENDATION_STATUS_APPROVED = "APPROVED"
internal const val RECOMMENDATION_STATUS_PENDING = "PENDING"
private const val RECOMMENDATION_STATUS_REJECTED = "REJECTED"
internal const val RECOMMENDATION_STATUS_CANCELLED = "CANCELLED"
internal const val RECOMMENDATION_VISIBILITY_VISIBLE = "VISIBLE"
