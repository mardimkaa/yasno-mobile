package ru.yasno.app.data.local

import ru.yasno.app.data.remote.ServerAssetUrlResolver
import ru.yasno.app.domain.events.ApplicationStatus
import ru.yasno.app.domain.events.ApprovalStatus
import ru.yasno.app.domain.events.Event
import ru.yasno.app.domain.events.EventFormat
import ru.yasno.app.domain.events.RegistrationStatus
import ru.yasno.app.domain.events.toEventCategory
import ru.yasno.app.domain.events.toEventStatus

private val eventCacheAssetUrlResolver = ServerAssetUrlResolver()

fun Event.toEntity(): EventCacheEntity =
    EventCacheEntity(
        id = id,
        title = title,
        shortDescription = shortDescription,
        description = description,
        date = date,
        time = time,
        endDate = endDate,
        endTime = endTime,
        location = location,
        isOnline = isOnline,
        format = format.name,
        onlineLink = onlineLink,
        universityId = universityId,
        universityName = universityName,
        organizerUserId = organizerUserId,
        organizerName = organizerName,
        snoName = snoName,
        snoId = snoId,
        category = category.toEventCategory().code,
        tags = tags.joinToString(","),
        status = status.name,
        registrationStatus = registrationStatus.name,
        approvalStatus = approvalStatus.name,
        registrationDeadline = registrationDeadline,
        participantsCount = participantsCount,
        maxParticipants = maxParticipants,
        isFeatured = isFeatured,
        isRecommended = isRecommended,
        latitude = latitude,
        longitude = longitude,
        bannerUrl = bannerUrl.takeIf { it.isNotBlank() }?.let(eventCacheAssetUrlResolver::toPortableUploadReference).orEmpty(),
        organizerEmail = organizerEmail,
        organizerPhone = organizerPhone,
        contactName = contactName,
        contactEmail = contactEmail,
        contactTelegram = contactTelegram,
        participantRequirements = participantRequirements,
        program = program,
        certificateInfo = certificateInfo,
        participantNames = participantNames.joinToString(","),
        isPast = isPast,
        applicationId = applicationId,
        applicationStatus = applicationStatus?.name,
        pendingApplicationsCount = pendingApplicationsCount,
        isRegistered = isRegistered,
        canViewHistory = canViewHistory,
    )

fun EventCacheEntity.toEvent(): Event =
    Event(
        id = id,
        title = title,
        shortDescription = shortDescription,
        description = description,
        date = date,
        time = time,
        endDate = endDate,
        endTime = endTime,
        location = location,
        isOnline = isOnline,
        format = format.toEventFormat(isOnline),
        onlineLink = onlineLink,
        universityId = universityId,
        universityName = universityName,
        organizerUserId = organizerUserId,
        organizerName = organizerName,
        snoName = snoName,
        snoId = snoId,
        category = category.toEventCategory().code,
        tags = if (tags.isBlank()) emptyList() else tags.split(","),
        status = status.toEventStatus(),
        registrationStatus = registrationStatus.toRegistrationStatus(),
        approvalStatus = approvalStatus.toApprovalStatus(),
        registrationDeadline = registrationDeadline,
        participantsCount = participantsCount,
        maxParticipants = maxParticipants,
        isFeatured = isFeatured,
        isRecommended = isRecommended,
        latitude = latitude,
        longitude = longitude,
        bannerUrl = eventCacheAssetUrlResolver.toDisplayUrl(bannerUrl),
        organizerEmail = organizerEmail,
        organizerPhone = organizerPhone,
        contactName = contactName,
        contactEmail = contactEmail,
        contactTelegram = contactTelegram,
        participantRequirements = participantRequirements,
        program = program,
        certificateInfo = certificateInfo,
        participantNames = if (participantNames.isBlank()) emptyList() else participantNames.split(","),
        isPast = isPast,
        applicationId = applicationId,
        applicationStatus = applicationStatus?.toStoredApplicationStatus(),
        pendingApplicationsCount = pendingApplicationsCount,
        isRegistered = isRegistered,
        canViewHistory = canViewHistory,
    )

private fun String.toStoredApplicationStatus(): ApplicationStatus =
    when (uppercase()) {
        ApplicationStatus.NOT_APPLIED.name -> ApplicationStatus.NOT_APPLIED
        ApplicationStatus.PENDING.name -> ApplicationStatus.PENDING
        ApplicationStatus.APPROVED.name -> ApplicationStatus.APPROVED
        ApplicationStatus.REJECTED.name -> ApplicationStatus.REJECTED
        ApplicationStatus.WITHDRAWN.name -> ApplicationStatus.WITHDRAWN
        else -> ApplicationStatus.UNKNOWN
    }

private fun String.toEventFormat(isOnline: Boolean): EventFormat =
    when (uppercase()) {
        EventFormat.OFFLINE.name -> EventFormat.OFFLINE
        EventFormat.ONLINE.name -> EventFormat.ONLINE
        EventFormat.HYBRID.name -> EventFormat.HYBRID
        else -> if (isOnline) EventFormat.ONLINE else EventFormat.OFFLINE
    }

private fun String.toRegistrationStatus(): RegistrationStatus =
    when (uppercase()) {
        RegistrationStatus.OPEN.name -> RegistrationStatus.OPEN
        RegistrationStatus.CLOSED.name -> RegistrationStatus.CLOSED
        RegistrationStatus.FINISHED.name -> RegistrationStatus.FINISHED
        else -> RegistrationStatus.UNKNOWN
    }

private fun String.toApprovalStatus(): ApprovalStatus =
    when (uppercase()) {
        ApprovalStatus.PENDING.name -> ApprovalStatus.PENDING
        ApprovalStatus.APPROVED.name -> ApprovalStatus.APPROVED
        ApprovalStatus.REJECTED.name -> ApprovalStatus.REJECTED
        else -> ApprovalStatus.UNKNOWN
    }
