package ru.yasno.app.data.events

import android.net.Uri
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import ru.yasno.app.core.common.toReadableRepositoryError
import ru.yasno.app.data.local.EventCacheDao
import ru.yasno.app.data.local.EventCacheEntity
import ru.yasno.app.data.local.SnoCacheDao
import ru.yasno.app.data.local.toEntity
import ru.yasno.app.data.local.toEvent
import ru.yasno.app.data.remote.ApplicationResponse
import ru.yasno.app.data.remote.CreateEventRequest
import ru.yasno.app.data.remote.CreateEventResponsibilityInviteRequest
import ru.yasno.app.data.remote.EventApplicationExportRowResponse
import ru.yasno.app.data.remote.EventApplicationRequest
import ru.yasno.app.data.remote.EventApplicationsExportPageResponse
import ru.yasno.app.data.remote.EventExportInfoResponse
import ru.yasno.app.data.remote.ModerationActionRequest
import ru.yasno.app.data.remote.RegistrationFieldConfigResponse
import ru.yasno.app.data.remote.ReorderEventResponsiblesRequest
import ru.yasno.app.data.remote.UpdateEventRequest
import ru.yasno.app.data.remote.UpdateStatusRequest
import ru.yasno.app.data.remote.YasnoApi
import ru.yasno.app.data.remote.toConflictAwareRepositoryError
import ru.yasno.app.data.remote.toEvent
import ru.yasno.app.data.remote.toEventApplication
import ru.yasno.app.data.remote.toEventResponsibilityInvite
import ru.yasno.app.data.remote.toEventResponsible
import ru.yasno.app.data.remote.toMyEvents
import ru.yasno.app.data.remote.toSno
import ru.yasno.app.data.remote.toSnoMembershipRosterEntry
import ru.yasno.app.data.shared.CachePolicy
import ru.yasno.app.data.shared.SessionStateStore
import ru.yasno.app.data.shared.isCacheWindowFresh
import ru.yasno.app.domain.events.ApplicationStatus
import ru.yasno.app.domain.events.Event
import ru.yasno.app.domain.events.EventApplication
import ru.yasno.app.domain.events.EventApplicationInput
import ru.yasno.app.domain.events.EventFormat
import ru.yasno.app.domain.events.EventResponsibilityInvite
import ru.yasno.app.domain.events.EventResponsible
import ru.yasno.app.domain.events.EventsRepository
import ru.yasno.app.domain.events.MyEvents
import ru.yasno.app.domain.events.RegistrationFieldConfig
import ru.yasno.app.domain.events.toEventCategory
import ru.yasno.app.domain.sno.Sno
import ru.yasno.app.domain.sno.SnoMembershipRosterEntry
import ru.yasno.app.domain.social.VersionConflict
import timber.log.Timber
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class EventsRepositoryImpl
    @Inject
    constructor(
        private val eventCacheDao: EventCacheDao,
        private val snoCacheDao: SnoCacheDao,
        private val api: YasnoApi,
        private val sessionStateStore: SessionStateStore,
        private val eventImageUploader: EventImageUploader,
        private val moshi: Moshi,
        private val exportFileManager: EventApplicationsFileExportManager,
        private val xlsxWriter: EventApplicationsXlsxWriter,
    ) : EventsRepository {
        override suspend fun getEvents(forceRefresh: Boolean): Result<List<Event>> {
            sessionStateStore.ensureLoaded()
            val cached = readCachedEventEntities()

            if (!forceRefresh && cached.isNotEmpty() && cached.map { it.cachedAt }.isCacheWindowFresh(CachePolicy.EVENTS_LIST_TTL_MS)) {
                return Result.success(cached.map { it.toEvent() })
            }

            return runCatching {
                val events = loadEventsFromRemote()
                cacheEvents(events, replaceAll = true)
                events
            }.fold(
                onSuccess = { Result.success(it) },
                onFailure = { error ->
                    if (cached.isNotEmpty()) {
                        Result.success(cached.map { it.toEvent() })
                    } else {
                        Result.failure(error.toReadableRepositoryError())
                    }
                },
            )
        }

        private suspend fun loadEventsFromRemote(): List<Event> {
            val events = mutableListOf<Event>()
            var page = 0
            do {
                val response = api.getEvents(page = page, size = EVENTS_PAGE_SIZE)
                events += response.content.map { it.toEvent() }
                page += 1
            } while (page < response.totalPages)
            return events
        }

        override suspend fun getEvent(eventId: String): Result<Event> {
            sessionStateStore.ensureLoaded()
            val cached =
                try {
                    eventCacheDao.getById(eventId)
                } catch (_: Exception) {
                    null
                }

            return runCatching {
                api.getEvent(eventId)
                    .toEvent()
                    .also { event -> cacheEvents(listOf(event)) }
            }.fold(
                onSuccess = { Result.success(it) },
                onFailure = { error ->
                    if (cached != null) {
                        Result.success(cached.toEvent())
                    } else {
                        Result.failure(error.toReadableRepositoryError())
                    }
                },
            )
        }

        override suspend fun getMyEvents(): Result<MyEvents> =
            runCatching {
                sessionStateStore.ensureLoaded()
                api.getMyEvents().toMyEvents()
            }.fold(
                onSuccess = { Result.success(it) },
                onFailure = { Result.failure(it.toConflictAwareEventError()) },
            )

        override suspend fun getEventResponsibleCandidates(eventId: String): Result<List<SnoMembershipRosterEntry>> =
            runCatching {
                sessionStateStore.ensureLoaded()
                api.getEventResponsibleCandidates(eventId).map { it.toSnoMembershipRosterEntry() }
            }.fold(
                onSuccess = { Result.success(it) },
                onFailure = { Result.failure(it.toConflictAwareEventError()) },
            )

        override suspend fun inviteEventResponsible(
            eventId: String,
            inviteeUserId: String,
            message: String,
        ): Result<EventResponsibilityInvite> =
            runCatching {
                sessionStateStore.ensureLoaded()
                api.inviteEventResponsible(
                    eventId = eventId,
                    body =
                        CreateEventResponsibilityInviteRequest(
                            inviteeUserId = inviteeUserId,
                            message = message.takeIf { it.isNotBlank() },
                        ),
                ).toEventResponsibilityInvite()
            }.fold(
                onSuccess = { Result.success(it) },
                onFailure = { Result.failure(it.toConflictAwareEventError()) },
            )

        override suspend fun acceptEventResponsibilityInvite(
            eventId: String,
            inviteId: String,
        ): Result<EventResponsibilityInvite> =
            runCatching {
                sessionStateStore.ensureLoaded()
                api.acceptEventResponsibilityInvite(eventId, inviteId).toEventResponsibilityInvite()
            }.fold(
                onSuccess = { Result.success(it) },
                onFailure = { Result.failure(it.toConflictAwareEventError()) },
            )

        override suspend fun declineEventResponsibilityInvite(
            eventId: String,
            inviteId: String,
        ): Result<EventResponsibilityInvite> =
            runCatching {
                sessionStateStore.ensureLoaded()
                api.declineEventResponsibilityInvite(eventId, inviteId).toEventResponsibilityInvite()
            }.fold(
                onSuccess = { Result.success(it) },
                onFailure = { Result.failure(it.toConflictAwareEventError()) },
            )

        override suspend fun reorderEventResponsibles(
            eventId: String,
            userIds: List<String>,
            expectedResponsibilitiesVersion: Int?,
        ): Result<List<EventResponsible>> =
            runCatching {
                sessionStateStore.ensureLoaded()
                api.reorderEventResponsibles(
                    eventId = eventId,
                    body =
                        ReorderEventResponsiblesRequest(
                            userIds = userIds,
                            expectedResponsibilitiesVersion = expectedResponsibilitiesVersion,
                        ),
                ).map { it.toEventResponsible() }
            }.fold(
                onSuccess = { Result.success(it) },
                onFailure = { Result.failure(it.toConflictAwareEventError()) },
            )

        override suspend fun applyForEvent(
            eventId: String,
            input: EventApplicationInput,
        ): Result<EventApplication> =
            runCatching {
                sessionStateStore.ensureLoaded()
                api.registerForEvent(eventId, input.toRequest())
                    .toEventApplication()
                    .also { application -> sessionStateStore.markEventApplication(application) }
            }.fold(
                onSuccess = { Result.success(it) },
                onFailure = { Result.failure(it.toReadableRepositoryError()) },
            )

        override suspend fun getEventApplications(eventId: String): Result<List<EventApplication>> =
            runCatching {
                sessionStateStore.ensureLoaded()
                api.getEventApplications(eventId).map { it.toEventApplication() }
            }.fold(
                onSuccess = { Result.success(it) },
                onFailure = { Result.failure(it.toConflictAwareEventError()) },
            )

        override suspend fun exportEventApplicationsToExcel(
            eventId: String,
            destinationUri: Uri,
            status: ApplicationStatus?,
            includeSensitive: Boolean,
            onProgress: (Int) -> Unit,
        ): Result<Unit> =
            runCatching {
                sessionStateStore.ensureLoaded()
                withContext(Dispatchers.IO) {
                    val statusQuery =
                        status
                            ?.takeUnless { it == ApplicationStatus.NOT_APPLIED || it == ApplicationStatus.UNKNOWN }
                            ?.name
                    val pages =
                        try {
                            loadExportPages(
                                eventId = eventId,
                                status = statusQuery,
                                includeSensitive = includeSensitive,
                            )
                        } catch (error: HttpException) {
                            if (error.code() == 404) {
                                loadLegacyExportPages(eventId = eventId, status = statusQuery)
                            } else {
                                throw error
                            }
                        }
                    exportFileManager.openOutputStream(destinationUri).use { outputStream ->
                        val remainingPages = pages.drop(1).iterator()
                        xlsxWriter.write(
                            outputStream = outputStream,
                            firstPage = pages.first(),
                            statusFilter = statusQuery,
                            loadNextPage = { _ -> remainingPages.next() },
                            onProgress = onProgress,
                        )
                    }
                }
            }.fold(
                onSuccess = { Result.success(Unit) },
                onFailure = { Result.failure(it.toExportError()) },
            )

        private suspend fun loadExportPages(
            eventId: String,
            status: String?,
            includeSensitive: Boolean,
        ): List<EventApplicationsExportPageResponse> {
            val pages = mutableListOf<EventApplicationsExportPageResponse>()
            var cursor: String? = null

            do {
                val page =
                    api.getEventApplicationsExportData(
                        eventId = eventId,
                        status = status,
                        cursor = cursor,
                        limit = EXPORT_PAGE_SIZE,
                        includeSensitive = includeSensitive,
                    )
                pages += page
                cursor = page.nextCursor
            } while (page.hasMore && !cursor.isNullOrBlank())

            return pages
        }

        private suspend fun loadLegacyExportPages(
            eventId: String,
            status: String?,
        ): List<EventApplicationsExportPageResponse> {
            val event = api.getEvent(eventId)
            val applications =
                api.getEventApplications(eventId)
                    .filter { application -> status == null || application.status.equals(status, ignoreCase = true) }
            return listOf(
                EventApplicationsExportPageResponse(
                    event =
                        EventExportInfoResponse(
                            eventId = event.id,
                            eventTitle = event.title,
                            eventDateTime = event.startDateTime,
                            snoName = event.snoName,
                            organizerName = event.organizerName,
                        ),
                    applications =
                        applications.mapIndexed { index, application ->
                            EventApplicationExportRowResponse(
                                rowNumber = index + 1,
                                applicationId = application.id,
                                status = application.status,
                                createdAt = application.createdAt,
                                updatedAt = application.updatedAt ?: application.createdAt,
                                userFullName = application.exportUserFullName(),
                                email = application.email,
                                phone = application.contact,
                                universityName = application.universityName,
                                groupOrCourse = application.groupOrCourse,
                                comment = application.comment,
                                personalDataConsent = application.personalDataConsent,
                                passportData = null,
                                snils = null,
                            )
                        },
                    generatedAt = Instant.now().toString(),
                ),
            )
        }

        override suspend fun approveEventApplication(applicationId: String): Result<EventApplication> =
            updateEventApplicationStatus(applicationId, "APPROVED")

        override suspend fun rejectEventApplication(applicationId: String): Result<EventApplication> =
            updateEventApplicationStatus(applicationId, "REJECTED")

        override suspend fun registerForEvent(eventId: String): Result<Unit> = applyForEvent(eventId).map { Unit }

        private suspend fun updateEventApplicationStatus(
            applicationId: String,
            status: String,
        ): Result<EventApplication> =
            runCatching {
                sessionStateStore.ensureLoaded()
                api.updateApplicationStatus(applicationId, UpdateStatusRequest(status))
                    .toEventApplication()
                    .also { application -> sessionStateStore.markEventApplication(application) }
            }.fold(
                onSuccess = { Result.success(it) },
                onFailure = { Result.failure(it.toConflictAwareEventError()) },
            )

        override suspend fun unregisterFromEvent(eventId: String): Result<Unit> =
            runCatching {
                sessionStateStore.ensureLoaded()
                api.unregisterFromEvent(eventId)
                sessionStateStore.markEventUnregistered(eventId)
            }.fold(
                onSuccess = { Result.success(Unit) },
                onFailure = { Result.failure(it.toReadableRepositoryError()) },
            )

        override suspend fun isRegistered(eventId: String): Boolean = sessionStateStore.isRegistered(eventId)

        override suspend fun eventApplicationStatus(eventId: String) = sessionStateStore.eventApplicationStatus(eventId)

        override suspend fun setReminder(eventId: String): Boolean = sessionStateStore.setReminder(eventId)

        override suspend fun removeReminder(eventId: String) = sessionStateStore.removeReminder(eventId)

        override suspend fun hasReminder(eventId: String): Boolean = sessionStateStore.hasReminder(eventId)

        override suspend fun uploadEventBanner(localUri: String): Result<String> =
            runCatching {
                sessionStateStore.ensureLoaded()
                eventImageUploader.upload(localUri)
            }.fold(
                onSuccess = { Result.success(it) },
                onFailure = { Result.failure(it.toReadableRepositoryError()) },
            )

        override suspend fun createEvent(event: Event): Result<Event> =
            runCatching {
                sessionStateStore.ensureLoaded()

                val snoId =
                    resolveSnoIdForCreate(event)
                        ?: throw IllegalStateException("Не удалось определить сообщество для публикации мероприятия")
                val startDateTime = event.toStartDateTimeIso()
                val endDateTime = event.toEndDateTimeIso()

                api.createEvent(
                    CreateEventRequest(
                        title = event.title,
                        shortDescription = event.shortDescription.takeIf { it.isNotBlank() },
                        description = event.description.takeIf { it.isNotBlank() },
                        startDateTime = startDateTime,
                        endDateTime = endDateTime,
                        location = event.location.takeIf { event.format != EventFormat.ONLINE && it.isNotBlank() },
                        isOnline = event.isOnline,
                        format = event.format.name,
                        onlineLink = event.onlineLink.takeIf { event.format != EventFormat.OFFLINE && it.isNotBlank() },
                        universityId = event.universityId.takeIf { it.isNotBlank() },
                        snoId = snoId,
                        category = event.category.toEventCategory().code,
                        tags = event.tags,
                        bannerImageUrl = event.bannerUrl.takeIf { it.isNotBlank() },
                        maxParticipants = event.maxParticipants.takeIf { it > 0 },
                        registrationDeadline = event.toRegistrationDeadlineIsoOrNull(),
                        contactName = event.contactName.takeIf { it.isNotBlank() },
                        contactEmail = event.contactEmail.takeIf { it.isNotBlank() },
                        contactTelegram = event.contactTelegram.takeIf { it.isNotBlank() },
                        participantRequirements = event.participantRequirements.takeIf { it.isNotBlank() },
                        program = event.program.takeIf { it.isNotBlank() },
                        certificateInfo = event.certificateInfo.takeIf { it.isNotBlank() },
                        registrationFields = event.registrationFields.map { it.toResponse() },
                    ),
                ).toEvent().also { created ->
                    cacheEvents(listOf(created))
                }
            }.fold(
                onSuccess = { Result.success(it) },
                onFailure = { Result.failure(it.toReadableRepositoryError()) },
            )

        override suspend fun updateEvent(
            event: Event,
            expectedVersion: Int,
        ): Result<Event> =
            runCatching {
                sessionStateStore.ensureLoaded()
                api.updateEvent(
                    eventId = event.id,
                    body =
                        UpdateEventRequest(
                            title = event.title,
                            shortDescription = event.shortDescription.takeIf { it.isNotBlank() },
                            description = event.description.takeIf { it.isNotBlank() },
                            startDateTime = event.toStartDateTimeIso(),
                            endDateTime = event.toEndDateTimeIso(),
                            location = event.location.takeIf { event.format != EventFormat.ONLINE && it.isNotBlank() },
                            isOnline = event.isOnline,
                            format = event.format.name,
                            onlineLink = event.onlineLink.takeIf { event.format != EventFormat.OFFLINE && it.isNotBlank() },
                            universityId = event.universityId.takeIf { it.isNotBlank() },
                            category = event.category.toEventCategory().code,
                            tags = event.tags,
                            bannerImageUrl = event.bannerUrl.takeIf { it.isNotBlank() },
                            maxParticipants = event.maxParticipants.takeIf { it > 0 },
                            registrationDeadline = event.toRegistrationDeadlineIsoOrNull(),
                            contactName = event.contactName.takeIf { it.isNotBlank() },
                            contactEmail = event.contactEmail.takeIf { it.isNotBlank() },
                            contactTelegram = event.contactTelegram.takeIf { it.isNotBlank() },
                            participantRequirements = event.participantRequirements.takeIf { it.isNotBlank() },
                            program = event.program.takeIf { it.isNotBlank() },
                            certificateInfo = event.certificateInfo.takeIf { it.isNotBlank() },
                            expectedVersion = expectedVersion,
                            registrationFields = event.registrationFields.map { it.toResponse() },
                        ),
                ).toEvent().also { updated ->
                    cacheEvents(listOf(updated))
                }
            }.fold(
                onSuccess = { Result.success(it) },
                onFailure = { Result.failure(it.toConflictAwareEventError()) },
            )

        override suspend fun hideEventFromWall(
            eventId: String,
            expectedVersion: Int,
            reason: String,
        ): Result<Event> =
            runCatching {
                sessionStateStore.ensureLoaded()
                api.hideEventFromWall(
                    eventId = eventId,
                    body = ModerationActionRequest(reason = reason, expectedVersion = expectedVersion),
                ).toEvent().also { cacheEvents(listOf(it)) }
            }.fold(
                onSuccess = { Result.success(it) },
                onFailure = { Result.failure(it.toConflictAwareEventError()) },
            )

        override suspend fun restoreEventToWall(
            eventId: String,
            expectedVersion: Int,
            reason: String,
        ): Result<Event> =
            runCatching {
                sessionStateStore.ensureLoaded()
                api.restoreEventToWall(
                    eventId = eventId,
                    body = ModerationActionRequest(reason = reason, expectedVersion = expectedVersion),
                ).toEvent().also { cacheEvents(listOf(it)) }
            }.fold(
                onSuccess = { Result.success(it) },
                onFailure = { Result.failure(it.toConflictAwareEventError()) },
            )

        override suspend fun deleteEvent(eventId: String): Result<Unit> =
            runCatching {
                sessionStateStore.ensureLoaded()
                api.deleteEvent(eventId)
                runCatching { eventCacheDao.deleteById(eventId) }
                Unit
            }.fold(
                onSuccess = { Result.success(Unit) },
                onFailure = { Result.failure(it.toReadableRepositoryError()) },
            )

        private suspend fun readCachedEventEntities(): List<EventCacheEntity> =
            try {
                eventCacheDao.getAll()
            } catch (e: Exception) {
                Timber.w(e, "Cache read failed")
                emptyList()
            }

        private suspend fun cacheEvents(
            events: List<Event>,
            replaceAll: Boolean = false,
        ) {
            try {
                if (replaceAll) eventCacheDao.deleteAll()
                eventCacheDao.upsertAll(events.map { it.toEntity() })
            } catch (e: Exception) {
                Timber.w(e, "Cache write failed")
            }
        }

        private suspend fun resolveSnoIdForCreate(event: Event): String? {
            if (event.snoId.isNotBlank()) return event.snoId

            if (event.snoName.isNotBlank()) {
                snoCacheDao.getAll()
                    .firstOrNull { it.name.equals(event.snoName, ignoreCase = true) }
                    ?.let { return it.id }

                val remoteMatch =
                    runCatching {
                        api.getSnoList()
                            .map { it.toSno() }
                            .firstOrNull { it.name.equals(event.snoName, ignoreCase = true) }
                    }.getOrNull()
                remoteMatch?.let { sno ->
                    cacheResolvedSno(sno)
                    return sno.id
                }
            }

            return sessionStateStore.firstJoinedSnoId()
        }

        private suspend fun cacheResolvedSno(sno: Sno) {
            runCatching { snoCacheDao.upsertAll(listOf(sno.toEntity())) }
        }

        private fun Throwable.toConflictAwareEventError(): Throwable =
            if (this is VersionConflict) this else toConflictAwareRepositoryError(moshi)

        private companion object {
            const val EVENTS_PAGE_SIZE = 100
            const val EXPORT_PAGE_SIZE = 100
        }
    }

private fun Throwable.toExportError(): Throwable =
    IllegalStateException(
        when (this) {
            is HttpException ->
                when (code()) {
                    401, 403 -> "Нет доступа к выгрузке заявок"
                    404 -> "Мероприятие не найдено"
                    else -> "Не удалось выгрузить заявки"
                }
            is IOException -> "Проблема с сетью или сохранением файла"
            else -> message ?: "Не удалось сохранить файл"
        },
        this,
    )

private fun Event.toStartDateTimeIso(): String {
    val date = parseUiDate(date)
    val time = parseUiTime(time)
    return LocalDateTime.of(date, time)
        .atZone(ZoneId.systemDefault())
        .toInstant()
        .toString()
}

private fun Event.toEndDateTimeIso(): String {
    val date = parseUiDate(endDate.ifBlank { date })
    val time = if (endTime.isBlank()) parseUiTime(time).plusHours(2) else parseUiTime(endTime)
    return LocalDateTime.of(date, time)
        .atZone(ZoneId.systemDefault())
        .toInstant()
        .toString()
}

private fun Event.toRegistrationDeadlineIsoOrNull(): String? {
    if (registrationDeadline.isBlank()) return null
    val parts = registrationDeadline.trim().split(" ")
    val date = parseUiDate(parts.first())
    val time = parseUiTime(parts.getOrNull(1).orEmpty().ifBlank { "23:59" })
    return LocalDateTime.of(date, time)
        .atZone(ZoneId.systemDefault())
        .toInstant()
        .toString()
}

private fun EventApplicationInput.toRequest(): EventApplicationRequest =
    EventApplicationRequest(
        fullName = fullName.takeIf { it.isNotBlank() },
        universityId = universityId.takeIf { it.isNotBlank() },
        universityName = universityName.takeIf { it.isNotBlank() },
        groupOrCourse = groupOrCourse.takeIf { it.isNotBlank() },
        email = email.takeIf { it.isNotBlank() },
        contact = contact.takeIf { it.isNotBlank() },
        snoId = snoId.takeIf { it.isNotBlank() },
        comment = comment.takeIf { it.isNotBlank() },
        passportData = passportData.takeIf { it.isNotBlank() },
        snils = snils.takeIf { it.isNotBlank() },
        // Send the consent flag explicitly: backend needs to know whether the user agreed
        // (true) or explicitly didn't (false). Sending null was hiding non-consent.
        personalDataConsent = personalDataConsent,
    )

private fun ApplicationResponse.exportUserFullName(): String =
    listOfNotNull(
        fullName,
        userName,
        listOfNotNull(lastName, firstName, middleName).joinToString(" "),
    ).firstOrNull { it.isNotBlank() }
        .orEmpty()
        .ifBlank { "Пользователь" }

private fun parseUiDate(value: String): LocalDate =
    try {
        LocalDate.parse(value, DateTimeFormatter.ofPattern("dd.MM.yyyy"))
    } catch (_: DateTimeParseException) {
        throw IllegalStateException("Некорректная дата мероприятия")
    }

private fun parseUiTime(value: String): LocalTime =
    try {
        if (value.isBlank()) {
            throw IllegalStateException(
                "Укажите время мероприятия",
            )
        } else {
            LocalTime.parse(value, DateTimeFormatter.ofPattern("HH:mm"))
        }
    } catch (_: DateTimeParseException) {
        throw IllegalStateException("Некорректное время мероприятия")
    }

private fun RegistrationFieldConfig.toResponse(): RegistrationFieldConfigResponse =
    RegistrationFieldConfigResponse(key = key.name, required = required)
