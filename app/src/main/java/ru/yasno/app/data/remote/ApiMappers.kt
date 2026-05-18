package ru.yasno.app.data.remote

import ru.yasno.app.auth.AuthUser
import ru.yasno.app.domain.chat.ChatAttachment
import ru.yasno.app.domain.chat.ChatEvent
import ru.yasno.app.domain.chat.ChatEventsPage
import ru.yasno.app.domain.chat.ChatMessage
import ru.yasno.app.domain.chat.ChatMessagesPage
import ru.yasno.app.domain.chat.ChatReadState
import ru.yasno.app.domain.chat.ChatSummary
import ru.yasno.app.domain.common.SocialLink
import ru.yasno.app.domain.events.ApplicationStatus
import ru.yasno.app.domain.events.ApprovalStatus
import ru.yasno.app.domain.events.Event
import ru.yasno.app.domain.events.EventApplication
import ru.yasno.app.domain.events.EventFormat
import ru.yasno.app.domain.events.EventResponsibilityInvite
import ru.yasno.app.domain.events.EventResponsible
import ru.yasno.app.domain.events.MyEvents
import ru.yasno.app.domain.events.RegistrationFieldConfig
import ru.yasno.app.domain.events.RegistrationFieldKey
import ru.yasno.app.domain.events.RegistrationStatus
import ru.yasno.app.domain.events.toEventCategory
import ru.yasno.app.domain.events.toEventStatus
import ru.yasno.app.domain.notifications.AppNotification
import ru.yasno.app.domain.profile.PublicUserSearchResult
import ru.yasno.app.domain.profile.UserProfile
import ru.yasno.app.domain.sno.PublicSnoMember
import ru.yasno.app.domain.sno.Sno
import ru.yasno.app.domain.sno.SnoCabinetSummary
import ru.yasno.app.domain.sno.SnoMembershipRosterEntry
import ru.yasno.app.domain.sno.SnoMembershipStatus
import ru.yasno.app.domain.sno.SnoRole
import ru.yasno.app.domain.sno.SnoSubscriber
import ru.yasno.app.domain.social.ActivityEntry
import ru.yasno.app.domain.social.AuditEntry
import ru.yasno.app.domain.social.CursorPage
import ru.yasno.app.domain.social.FeedItem
import ru.yasno.app.domain.social.ModerationCase
import ru.yasno.app.domain.social.PostComment
import ru.yasno.app.domain.social.PostMedia
import ru.yasno.app.domain.social.PostReactionSummary
import ru.yasno.app.domain.social.ReactionActor
import ru.yasno.app.domain.social.RepostedPostPreview
import ru.yasno.app.domain.social.SocialPost
import ru.yasno.app.domain.social.WallItem
import ru.yasno.app.domain.university.University
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val serverAssetUrlResolver = ServerAssetUrlResolver()

fun UserResponse.toAuthUser(): AuthUser =
    AuthUser(
        id = id,
        email = email,
        firstName = firstName,
        lastName = lastName,
        middleName = middleName,
        university = universityName ?: universityId.orEmpty(),
        about = profileDescription.orEmpty(),
        avatarUri = serverAssetUrlResolver.toDisplayUrl(profileImageUrl),
    )

fun UserResponse.toUserProfile(): UserProfile =
    UserProfile(
        id = id,
        firstName = firstName,
        lastName = lastName,
        middleName = middleName.orEmpty(),
        email = email,
        university = universityName ?: universityId.orEmpty(),
        role = role,
        profileDescription = profileDescription.orEmpty(),
        socialLinks = socialLinks.map { SocialLink(it.platform, it.url) },
        avatarUrl = serverAssetUrlResolver.toDisplayUrl(profileImageUrl),
    )

fun PublicUserProfileResponse.toUserProfile(): UserProfile =
    UserProfile(
        id = id,
        firstName = firstName,
        lastName = lastName,
        middleName = middleName.orEmpty(),
        email = "",
        university = universityName ?: universityId.orEmpty(),
        profileDescription = profileDescription.orEmpty(),
        socialLinks = socialLinks.map { SocialLink(it.platform, it.url) },
        responsibleEvents = responsibleEvents.map { it.toEvent() },
        posts = posts.map { it.toSocialPost() },
        avatarUrl = serverAssetUrlResolver.toDisplayUrl(profileImageUrl),
    )

fun PublicUserSearchResponse.toPublicUserSearchResult(): PublicUserSearchResult =
    PublicUserSearchResult(
        id = id,
        firstName = firstName,
        lastName = lastName,
        middleName = middleName.orEmpty(),
        university = universityName ?: universityId.orEmpty(),
        about = profileDescription.orEmpty(),
        avatarUrl = serverAssetUrlResolver.toDisplayUrl(profileImageUrl),
    )

fun UniversityResponse.toUniversity(): University =
    University(
        id = id,
        name = name,
        fullName = name,
        shortName = name,
        city = city.orEmpty(),
    )

fun EventResponse.toEvent(): Event {
    val mappedApplicationStatus = applicationStatus?.toApplicationStatus()
    return Event(
        id = id,
        title = title,
        shortDescription = shortDescription.orEmpty(),
        description = description.orEmpty(),
        date = startDateTime.toDisplayDate(),
        time = startDateTime.toDisplayTime(),
        endDate = endDateTime.toDisplayDate(),
        endTime = endDateTime.toDisplayTime(),
        location = location.orEmpty(),
        isOnline = isOnline,
        format = format.toEventFormat(isOnline),
        onlineLink = onlineLink.orEmpty(),
        universityId = universityId.orEmpty(),
        universityName = universityName.orEmpty(),
        organizerUserId = organizerId,
        organizerName = organizerName.orEmpty(),
        snoName = snoName.orEmpty(),
        snoId = snoId,
        category = category.toEventCategory().code,
        tags = tags,
        status = status.toEventStatus(),
        registrationStatus = registrationStatus.toRegistrationStatus(registrationDeadline, endDateTime),
        approvalStatus = approvalStatus.toApprovalStatus(),
        registrationDeadline = registrationDeadline?.toDisplayDateTime().orEmpty(),
        participantsCount = approvedParticipantCount ?: participantCount,
        maxParticipants = maxParticipants,
        bannerUrl = serverAssetUrlResolver.toDisplayUrl(bannerImageUrl),
        contactName = contactName.orEmpty(),
        contactEmail = contactEmail.orEmpty(),
        contactTelegram = contactTelegram.orEmpty(),
        participantRequirements = participantRequirements.orEmpty(),
        program = program.orEmpty(),
        certificateInfo = certificateInfo.orEmpty(),
        isPast = endDateTime.isPast(),
        responsibles = responsibles.map { it.toEventResponsible() },
        version = version,
        responsibilitiesVersion = responsibilitiesVersion,
        visibility = visibility,
        applicationId = applicationId,
        applicationStatus = mappedApplicationStatus,
        pendingApplicationsCount = pendingApplicationCount,
        isRegistered = mappedApplicationStatus == ApplicationStatus.APPROVED,
        canViewHistory = canViewHistory,
        registrationFields = registrationFields.mapNotNull { it.toDomain() },
    )
}

private fun RegistrationFieldConfigResponse.toDomain(): RegistrationFieldConfig? {
    val fieldKey = runCatching { RegistrationFieldKey.valueOf(key) }.getOrNull() ?: return null
    return RegistrationFieldConfig(key = fieldKey, required = required)
}

fun ApplicationResponse.toEventApplication(): EventApplication =
    listOfNotNull(
        fullName,
        userName,
        listOfNotNull(lastName, firstName, middleName).joinToString(" "),
    ).firstOrNull { it.isNotBlank() }
        .orEmpty()
        .ifBlank { "Пользователь" }
        .let { displayName ->
            EventApplication(
                id = id,
                eventId = eventId,
                userId = userId,
                userName = displayName,
                fullName = displayName,
                universityId = universityId.orEmpty(),
                universityName = universityName.orEmpty(),
                groupOrCourse = groupOrCourse.orEmpty(),
                email = email.orEmpty(),
                contact = contact.orEmpty(),
                snoId = snoId.orEmpty(),
                comment = comment.orEmpty(),
                passportData = passportData.orEmpty(),
                snils = snils.orEmpty(),
                personalDataConsent = personalDataConsent,
                status = status.toApplicationStatus(),
                reviewedBy = reviewedBy.orEmpty(),
                reviewComment = reviewComment.orEmpty(),
                createdAt = createdAt,
                updatedAt = updatedAt ?: createdAt,
                profileImageUrl = serverAssetUrlResolver.toDisplayUrl(profileImageUrl),
            )
        }

fun EventResponsibleResponse.toEventResponsible(): EventResponsible =
    EventResponsible(
        userId = userId,
        firstName = firstName,
        lastName = lastName,
        middleName = middleName.orEmpty(),
        profileImageUrl = serverAssetUrlResolver.toDisplayUrl(profileImageUrl),
        displayName = displayName,
        contributionOrder = contributionOrder,
        isPrimary = isPrimary,
    )

fun EventResponsibilityInviteResponse.toEventResponsibilityInvite(): EventResponsibilityInvite =
    EventResponsibilityInvite(
        id = id,
        eventId = eventId,
        eventTitle = eventTitle,
        snoId = snoId,
        snoName = snoName,
        inviterUserId = inviterUserId,
        inviterName = inviterName,
        inviteeUserId = inviteeUserId,
        inviteeName = inviteeName,
        status = status,
        message = message.orEmpty(),
        createdAt = createdAt,
        resolvedAt = resolvedAt.orEmpty(),
    )

fun MyEventsResponse.toMyEvents(): MyEvents =
    MyEvents(
        responsiblePlanned = responsiblePlanned.map { it.toEvent() },
        responsibleCompleted = responsibleCompleted.map { it.toEvent() },
        registeredEvents = registeredEvents.map { it.toEvent() },
        pendingResponsibilityInvites = pendingResponsibilityInvites.map { it.toEventResponsibilityInvite() },
    )

fun SnoResponse.toSno(): Sno =
    Sno(
        id = id,
        name = fullName,
        description = description.orEmpty(),
        university = universityName ?: universityId,
        headName = headName.orEmpty(),
        membersCount = memberCount,
        eventsCount = eventCount,
        avatarUrl = serverAssetUrlResolver.toDisplayUrl(profileImageUrl),
        subscribersCount = subscribersCount,
        viewerIsSubscribed = viewerIsSubscribed,
        socialLinks = socialLinks.map { SocialLink(it.platform, it.url) },
        category = category.orEmpty(),
        tags = tags,
    )

fun PublicSnoMemberResponse.toPublicSnoMember(): PublicSnoMember =
    PublicSnoMember(
        userId = userId,
        firstName = firstName,
        lastName = lastName,
        middleName = middleName.orEmpty(),
        avatarUrl = serverAssetUrlResolver.toDisplayUrl(profileImageUrl),
        role = role.orEmpty().toSnoRole(isOwner),
        isOwner = isOwner,
        createdAt = createdAt,
    )

fun SnoSubscriberResponse.toSnoSubscriber(): SnoSubscriber =
    SnoSubscriber(
        userId = userId,
        firstName = firstName,
        lastName = lastName,
        middleName = middleName.orEmpty(),
        avatarUrl = serverAssetUrlResolver.toDisplayUrl(profileImageUrl),
        createdAt = createdAt,
    )

fun SnoMembershipRosterEntryResponse.toSnoMembershipRosterEntry(): SnoMembershipRosterEntry =
    SnoMembershipRosterEntry(
        membershipId = membershipId,
        snoId = snoId,
        userId = userId,
        email = email,
        firstName = firstName,
        lastName = lastName,
        middleName = middleName.orEmpty(),
        avatarUrl = serverAssetUrlResolver.toDisplayUrl(profileImageUrl),
        status = status.toSnoMembershipStatus(),
        role = role.ifBlank { position }.toSnoRole(isOwner),
        isOwner = isOwner,
        createdAt = createdAt,
    )

fun SnoCabinetSummaryResponse.toSnoCabinetSummary(): SnoCabinetSummary =
    SnoCabinetSummary(
        membersCount = membersCount,
        pendingCount = pendingCount,
        upcomingEventsCount = upcomingEventsCount,
        postsWeekCount = postsWeekCount,
        latestPosts = latestPosts.map { it.toSocialPost() },
        upcomingEvents = upcomingEvents.map { it.toEvent() },
    )

fun NotificationResponse.toNotification(): AppNotification =
    AppNotification(
        id = id,
        title = title,
        body = body.orEmpty(),
        timestamp = createdAt.toEpochMillis(),
        isRead = isRead,
        targetType = targetType.orEmpty(),
        targetId = targetId.orEmpty(),
    )

fun PostResponse.toSocialPost(): SocialPost =
    SocialPost(
        id = id,
        authorUserId = authorUserId,
        authorName = authorName,
        authorProfileImageUrl = serverAssetUrlResolver.toDisplayUrl(authorProfileImageUrl),
        snoId = snoId,
        snoName = snoName,
        snoProfileImageUrl = serverAssetUrlResolver.toDisplayUrl(snoProfileImageUrl),
        body = body.orEmpty(),
        media = media.map { it.toPostMedia() },
        attachedEvent = attachedEvent?.toEvent(),
        reactionSummary = reactionSummary.toPostReactionSummary(),
        viewerReaction = viewerReaction,
        commentsCount = commentsCount,
        commentsPreview = commentsPreview.map { it.toPostComment() },
        repostsCount = repostsCount,
        repostOf = (repostOf ?: originalPost)?.toRepostedPostPreview(),
        visibility = visibility,
        version = version,
        pinnedAt = pinnedAt,
        createdAt = createdAt,
        updatedAt = updatedAt,
        canEdit = canEdit,
        canDelete = canDelete,
        canHide = canHide,
        canRestore = canRestore,
        canComment = canComment,
        canRepost = canRepost,
        canViewHistory = canViewHistory,
        isPinned = isPinned,
        canPin = canPin,
    )

fun PostMediaResponse.toPostMedia(): PostMedia =
    PostMedia(
        id = id,
        url = serverAssetUrlResolver.toDisplayUrl(url),
        mimeType = mimeType,
        sha256 = sha256,
        sizeBytes = sizeBytes,
        width = width,
        height = height,
        sortOrder = sortOrder,
    )

fun PostReactionSummaryResponse.toPostReactionSummary(): PostReactionSummary = PostReactionSummary(likesCount = likesCount)

fun RepostedPostPreviewResponse.toRepostedPostPreview(): RepostedPostPreview =
    RepostedPostPreview(
        id = id,
        authorUserId = authorUserId,
        authorName = authorName,
        authorProfileImageUrl = serverAssetUrlResolver.toDisplayUrl(authorProfileImageUrl),
        snoId = snoId,
        snoName = snoName,
        snoProfileImageUrl = serverAssetUrlResolver.toDisplayUrl(snoProfileImageUrl),
        body = body.orEmpty(),
        media = media.map { it.toPostMedia() },
        attachedEvent = attachedEvent?.toEvent(),
        createdAt = createdAt,
        canViewHistory = canViewHistory,
    )

fun PostCommentResponse.toPostComment(): PostComment =
    PostComment(
        id = id,
        postId = postId,
        authorUserId = authorUserId,
        authorName = authorName,
        authorProfileImageUrl = serverAssetUrlResolver.toDisplayUrl(authorProfileImageUrl),
        body = body,
        version = version,
        createdAt = createdAt,
        updatedAt = updatedAt,
        reactionSummary = reactionSummary.toPostReactionSummary(),
        viewerReaction = viewerReaction,
        canDelete = canDelete,
        canEdit = canEdit,
    )

fun ReactionActorResponse.toReactionActor(): ReactionActor =
    ReactionActor(
        userId = userId,
        userName = userName,
        profileImageUrl = serverAssetUrlResolver.toDisplayUrl(profileImageUrl),
        type = type,
        createdAt = createdAt,
    )

fun ChatSummaryResponse.toChatSummary(): ChatSummary =
    ChatSummary(
        id = id,
        chatType = chatType,
        snoId = snoId,
        snoName = snoName,
        title = title.ifBlank { peerName ?: snoName.orEmpty() },
        peerUserId = peerUserId,
        peerName = peerName,
        peerAvatarUrl = serverAssetUrlResolver.toDisplayUrl(peerAvatarUrl),
        lastMessagePreview = lastMessagePreview.orEmpty(),
        lastMessageAt = lastMessageAt.orEmpty(),
        unreadCount = unreadCount,
        lastReadAt = lastReadAt.orEmpty(),
        participantsCount = participantsCount,
        canRead = canRead,
        canWrite = canWrite,
    )

fun ChatAttachmentResponse.toChatAttachment(): ChatAttachment =
    ChatAttachment(
        id = id,
        url = serverAssetUrlResolver.toDisplayUrl(url),
        mimeType = mimeType,
        width = width,
        height = height,
        sortOrder = sortOrder,
    )

fun ChatMessageResponse.toChatMessage(): ChatMessage =
    ChatMessage(
        id = id,
        chatId = chatId,
        authorUserId = authorUserId,
        authorName = authorName.orEmpty(),
        body = body,
        attachments = attachments.map { it.toChatAttachment() },
        version = version,
        createdAt = createdAt,
        updatedAt = updatedAt ?: createdAt,
        visibility = visibility,
        deletedAt = deletedAt.orEmpty(),
        canEdit = canEdit,
        canDelete = canDelete,
        canReport = canReport,
        readByCount = readByCount,
        isMine = isMine,
    )

fun CursorPageResponse<ChatMessageResponse>.toChatMessagesPage(): ChatMessagesPage =
    ChatMessagesPage(
        items = items.map { it.toChatMessage() },
        nextCursor = nextCursor,
        hasMore = hasMore,
    )

fun ChatReadStateResponse.toChatReadState(): ChatReadState =
    ChatReadState(
        chatId = chatId,
        userId = userId,
        lastReadMessageId = lastReadMessageId.orEmpty(),
        lastReadAt = lastReadAt.orEmpty(),
    )

fun ChatEventResponse.toChatEvent(): ChatEvent =
    ChatEvent(
        id = id,
        chatId = chatId,
        type = type,
        actorUserId = actorUserId,
        messageId = messageId.orEmpty(),
        message = message?.toChatMessage(),
        readState = readState?.toChatReadState(),
        payload = payload,
        createdAt = createdAt,
        cursor = cursor.orEmpty(),
    )

fun CursorPageResponse<ChatEventResponse>.toChatEventsPage(): ChatEventsPage =
    ChatEventsPage(
        items = items.map { it.toChatEvent() },
        nextCursor = nextCursor,
        hasMore = hasMore,
    )

fun FeedItemResponse.toFeedItem(): FeedItem =
    FeedItem(
        id = id,
        itemType = itemType,
        sourceType = sourceType,
        sourceId = sourceId,
        sourceName = sourceName.orEmpty(),
        targetType = targetType,
        targetId = targetId,
        actorUserId = actorUserId.orEmpty(),
        actorName = actorName.orEmpty(),
        snoId = snoId.orEmpty(),
        snoName = snoName.orEmpty(),
        eventId = eventId.orEmpty(),
        postId = postId.orEmpty(),
        summary = summary,
        createdAt = createdAt,
        post = post?.toSocialPost(),
        event = event?.toEvent(),
    )

fun WallItemResponse.toWallItem(): WallItem =
    WallItem(
        id = id,
        itemType = itemType,
        targetType = targetType,
        targetId = targetId,
        actorUserId = actorUserId.orEmpty(),
        actorName = actorName.orEmpty(),
        snoId = snoId.orEmpty(),
        snoName = snoName.orEmpty(),
        eventId = eventId.orEmpty(),
        postId = postId.orEmpty(),
        summary = summary,
        createdAt = createdAt,
        rankTime = rankTime,
        post = post?.toSocialPost(),
        event = event?.toEvent(),
        activity = activity?.toActivityEntry(),
    )

fun ActivityEntryResponse.toActivityEntry(): ActivityEntry =
    ActivityEntry(
        id = id,
        scopeType = scopeType,
        scopeId = scopeId,
        actorUserId = actorUserId.orEmpty(),
        actorName = actorName.orEmpty(),
        type = type,
        targetType = targetType,
        targetId = targetId,
        summary = summary,
        visibility = visibility,
        createdAt = createdAt,
    )

fun AuditEntryResponse.toAuditEntry(): AuditEntry =
    AuditEntry(
        id = id,
        actorUserId = actorUserId.orEmpty(),
        actorName = actorName.orEmpty(),
        action = action,
        targetType = targetType,
        targetId = targetId,
        before = before,
        after = after,
        metadata = metadata,
        createdAt = createdAt,
    )

fun ModerationCaseResponse.toModerationCase(): ModerationCase =
    ModerationCase(
        id = id,
        targetType = targetType,
        targetId = targetId,
        scopeType = scopeType,
        scopeId = scopeId,
        status = status,
        reason = reason,
        version = version,
    )

fun <R, T> CursorPageResponse<R>.toCursorPage(mapper: (R) -> T): CursorPage<T> =
    CursorPage(
        items = items.map(mapper),
        nextCursor = nextCursor,
        hasMore = hasMore,
    )

private fun String.toDisplayDate(): String =
    runCatching {
        Instant.parse(this)
            .atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("dd.MM.yyyy", Locale("ru")))
    }.getOrDefault(this)

private fun String.toDisplayTime(): String =
    runCatching {
        Instant.parse(this)
            .atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("HH:mm", Locale("ru")))
    }.getOrDefault("")

private fun String.toDisplayDateTime(): String {
    val date = toDisplayDate()
    val time = toDisplayTime()
    return if (time.isBlank()) date else "$date $time"
}

private fun String.toEpochMillis(): Long =
    runCatching { Instant.parse(this).toEpochMilli() }
        .getOrDefault(System.currentTimeMillis())

private fun String.isPast(): Boolean =
    runCatching { Instant.parse(this).isBefore(Instant.now()) }
        .getOrDefault(false)

fun String.toApplicationStatus(): ApplicationStatus =
    when (uppercase()) {
        "NOT_APPLIED" -> ApplicationStatus.NOT_APPLIED
        "PENDING" -> ApplicationStatus.PENDING
        "APPROVED" -> ApplicationStatus.APPROVED
        "REJECTED" -> ApplicationStatus.REJECTED
        "WITHDRAWN" -> ApplicationStatus.WITHDRAWN
        else -> ApplicationStatus.UNKNOWN
    }

private fun String?.toEventFormat(isOnline: Boolean): EventFormat =
    when (orEmpty().uppercase()) {
        "OFFLINE" -> EventFormat.OFFLINE
        "ONLINE" -> EventFormat.ONLINE
        "HYBRID" -> EventFormat.HYBRID
        else -> if (isOnline) EventFormat.ONLINE else EventFormat.OFFLINE
    }

private fun String?.toRegistrationStatus(
    registrationDeadline: String?,
    endDateTime: String,
): RegistrationStatus =
    when (orEmpty().uppercase()) {
        "OPEN" -> RegistrationStatus.OPEN
        "CLOSED" -> RegistrationStatus.CLOSED
        "FINISHED" -> RegistrationStatus.FINISHED
        else -> {
            val eventFinished = runCatching { Instant.parse(endDateTime).isBefore(Instant.now()) }.getOrDefault(false)
            val registrationClosed =
                registrationDeadline?.let { deadline ->
                    runCatching { Instant.parse(deadline).isBefore(Instant.now()) }.getOrDefault(false)
                } ?: false
            when {
                eventFinished -> RegistrationStatus.FINISHED
                registrationClosed -> RegistrationStatus.CLOSED
                else -> RegistrationStatus.OPEN
            }
        }
    }

private fun String.toApprovalStatus(): ApprovalStatus =
    when (uppercase()) {
        "PENDING" -> ApprovalStatus.PENDING
        "APPROVED" -> ApprovalStatus.APPROVED
        "REJECTED" -> ApprovalStatus.REJECTED
        else -> ApprovalStatus.UNKNOWN
    }

private fun String.toSnoMembershipStatus(): SnoMembershipStatus =
    when (uppercase()) {
        "PENDING" -> SnoMembershipStatus.PENDING
        "REJECTED" -> SnoMembershipStatus.REJECTED
        else -> SnoMembershipStatus.APPROVED
    }

private fun String.toSnoRole(isOwner: Boolean): SnoRole =
    when {
        isOwner -> SnoRole.LEADER
        uppercase() in setOf("OWNER", "LEADER", "CHAIRMAN") -> SnoRole.LEADER
        uppercase() in setOf("ADMIN", "DEPUTY", "SECRETARY") -> SnoRole.ADMIN
        else -> SnoRole.MEMBER
    }
