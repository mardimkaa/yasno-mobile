package ru.yasno.api.service

import ru.yasno.api.model.EventApplicationsExportPageResponse
import ru.yasno.api.plugins.AuthorizationException
import ru.yasno.api.plugins.NotFoundException
import ru.yasno.api.repository.ApplicationRepository
import ru.yasno.api.repository.EventResponsibilityRepository
import java.time.Instant

interface EventApplicationsExportDataSource {
    fun exportPage(
        eventId: String,
        requesterUserId: String,
        requesterRole: String,
        status: String?,
        cursor: String?,
        limit: Int?,
        includeSensitive: Boolean,
    ): EventApplicationsExportPageResponse
}

object EventApplicationsExportService : EventApplicationsExportDataSource {
    private const val DEFAULT_LIMIT = 100
    private const val MAX_LIMIT = 500

    override fun exportPage(
        eventId: String,
        requesterUserId: String,
        requesterRole: String,
        status: String?,
        cursor: String?,
        limit: Int?,
        includeSensitive: Boolean,
    ): EventApplicationsExportPageResponse {
        val event = ApplicationRepository.findExportEventInfo(eventId)
            ?: throw NotFoundException("Event not found")

        if (!EventResponsibilityRepository.canEditEvent(requesterUserId, eventId, requesterRole)) {
            throw AuthorizationException()
        }

        val safeLimit = (limit ?: DEFAULT_LIMIT).coerceIn(1, MAX_LIMIT)

        // Sensitive export needs a separate, explicit permission model. Until that exists,
        // passportData/snils are never selected into the response even when requested.
        val allowSensitiveExport = includeSensitive && canExportSensitiveApplications()
        val page =
            ApplicationRepository.findExportPage(
                eventId = eventId,
                status = status,
                cursor = cursor,
                limit = safeLimit,
                includeSensitive = allowSensitiveExport,
            )

        return EventApplicationsExportPageResponse(
            event = event,
            applications = page.applications,
            nextCursor = page.nextCursor,
            hasMore = page.hasMore,
            generatedAt = Instant.now().toString(),
        )
    }

    private fun canExportSensitiveApplications(): Boolean = false
}
