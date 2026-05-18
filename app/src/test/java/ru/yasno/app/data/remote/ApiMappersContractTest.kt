package ru.yasno.app.data.remote

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import ru.yasno.app.domain.events.ApplicationStatus
import ru.yasno.app.domain.events.EventStatus
import ru.yasno.app.domain.sno.SnoMembershipStatus
import ru.yasno.app.domain.sno.SnoRole

class ApiMappersContractTest {
    @Test
    fun eventMapper_survivesInvalidDates_withoutCrashing() {
        val mapped =
            EventResponse(
                id = "event-1",
                title = "Edge event",
                description = null,
                startDateTime = "not-an-instant",
                endDateTime = "also-not-an-instant",
                location = null,
                isOnline = true,
                onlineLink = null,
                organizerId = "user-1",
                organizerName = null,
                snoId = "sno-1",
                snoName = null,
                category = null,
                tags = emptyList(),
                maxParticipants = 120,
            ).toEvent()

        assertThat(mapped.date).isEqualTo("not-an-instant")
        assertThat(mapped.time).isEmpty()
        assertThat(mapped.isPast).isFalse()
        assertThat(mapped.maxParticipants).isEqualTo(120)
        assertThat(mapped.category).isEqualTo("other")
        assertThat(mapped.status).isEqualTo(EventStatus.PLANNED)
    }

    @Test
    fun eventMapper_normalizesLegacyCategoryLabels() {
        val mapped =
            EventResponse(
                id = "event-1",
                title = "Round table",
                description = null,
                startDateTime = "2026-06-12T10:00:00Z",
                endDateTime = "2026-06-12T12:00:00Z",
                location = null,
                isOnline = false,
                onlineLink = null,
                organizerId = "user-1",
                organizerName = null,
                snoId = "sno-1",
                snoName = null,
                category = "Круглый стол",
                tags = emptyList(),
            ).toEvent()

        assertThat(mapped.category).isEqualTo("round_table")
    }

    @Test
    fun eventMapper_usesApplicationStatusAsRegistrationSourceOfTruth() {
        val pending =
            EventResponse(
                id = "event-1",
                title = "Pending event",
                startDateTime = "2026-06-12T10:00:00Z",
                endDateTime = "2026-06-12T12:00:00Z",
                isOnline = false,
                organizerId = "user-1",
                snoId = "sno-1",
                participantCount = 7,
                approvedParticipantCount = 5,
                pendingApplicationCount = 2,
                isRegistered = true,
                applicationId = "application-1",
                applicationStatus = "PENDING",
            ).toEvent()
        val unknown =
            EventResponse(
                id = "event-2",
                title = "Unknown event",
                startDateTime = "2026-06-12T10:00:00Z",
                endDateTime = "2026-06-12T12:00:00Z",
                isOnline = false,
                organizerId = "user-1",
                snoId = "sno-1",
                isRegistered = true,
                applicationStatus = "WAITING",
            ).toEvent()

        assertThat(pending.applicationStatus).isEqualTo(ApplicationStatus.PENDING)
        assertThat(pending.isRegistered).isFalse()
        assertThat(pending.participantsCount).isEqualTo(5)
        assertThat(pending.pendingApplicationsCount).isEqualTo(2)
        assertThat(unknown.applicationStatus).isEqualTo(ApplicationStatus.UNKNOWN)
        assertThat(unknown.isRegistered).isFalse()
    }

    @Test
    fun eventMapper_mapsBackendEventStatusCodes() {
        val cancelled =
            EventResponse(
                id = "event-1",
                title = "Cancelled event",
                startDateTime = "2026-06-12T10:00:00Z",
                endDateTime = "2026-06-12T12:00:00Z",
                isOnline = false,
                organizerId = "user-1",
                snoId = "sno-1",
                status = "CANCELLED",
            ).toEvent()
        val inProgress =
            EventResponse(
                id = "event-2",
                title = "Live event",
                startDateTime = "2026-06-12T10:00:00Z",
                endDateTime = "2026-06-12T12:00:00Z",
                isOnline = true,
                organizerId = "user-1",
                snoId = "sno-1",
                status = "IN_PROGRESS",
            ).toEvent()

        assertThat(cancelled.status).isEqualTo(EventStatus.CANCELLED)
        assertThat(inProgress.status).isEqualTo(EventStatus.IN_PROGRESS)
    }

    @Test
    fun applicationMapper_mapsStatusesAndApplicantName() {
        val mapped =
            ApplicationResponse(
                id = "application-1",
                userId = "user-1",
                userName = null,
                firstName = "Иван",
                lastName = "Петров",
                middleName = "Игоревич",
                eventId = "event-1",
                status = "APPROVED",
                createdAt = "2026-05-01T10:00:00Z",
            ).toEventApplication()

        assertThat(mapped.status).isEqualTo(ApplicationStatus.APPROVED)
        assertThat(mapped.userName).isEqualTo("Петров Иван Игоревич")
    }

    @Test
    fun applicationMapper_prefersSubmittedApplicationDetails() {
        val mapped =
            ApplicationResponse(
                id = "application-1",
                userId = "4e6fb3ec-bdce-4a89-8f15-2ce2351531cd",
                fullName = "Дмитренко Марина",
                userName = "Профильное имя",
                universityName = "Московский Политех",
                groupOrCourse = "221-321",
                email = "marina@example.com",
                contact = "@marina",
                comment = "Хочу принять участие",
                personalDataConsent = true,
                eventId = "event-1",
                status = "PENDING",
                createdAt = "2026-05-01T10:00:00Z",
            ).toEventApplication()

        assertThat(mapped.userName).isEqualTo("Дмитренко Марина")
        assertThat(mapped.fullName).isEqualTo("Дмитренко Марина")
        assertThat(mapped.universityName).isEqualTo("Московский Политех")
        assertThat(mapped.groupOrCourse).isEqualTo("221-321")
        assertThat(mapped.email).isEqualTo("marina@example.com")
        assertThat(mapped.contact).isEqualTo("@marina")
        assertThat(mapped.comment).isEqualTo("Хочу принять участие")
        assertThat(mapped.personalDataConsent).isTrue()
    }

    @Test
    fun applicationMapper_doesNotUseUuidAsDisplayName() {
        val mapped =
            ApplicationResponse(
                id = "application-1",
                userId = "4e6fb3ec-bdce-4a89-8f15-2ce2351531cd",
                eventId = "event-1",
                status = "PENDING",
                createdAt = "2026-05-01T10:00:00Z",
            ).toEventApplication()

        assertThat(mapped.userName).isEqualTo("Пользователь")
        assertThat(mapped.fullName).isEqualTo("Пользователь")
        assertThat(mapped.userName).doesNotContain("4e6fb3ec")
    }

    @Test
    fun notificationMapper_fallsBackForInvalidTimestamp() {
        val before = System.currentTimeMillis()
        val mapped =
            NotificationResponse(
                id = "notification-1",
                userId = "user-1",
                type = "SYSTEM",
                title = "Edge notification",
                body = null,
                payload = emptyMap(),
                isRead = false,
                createdAt = "invalid-time",
            ).toNotification()
        val after = System.currentTimeMillis()

        assertThat(mapped.body).isEmpty()
        assertThat(mapped.timestamp).isAtLeast(before)
        assertThat(mapped.timestamp).isAtMost(after)
    }

    @Test
    fun postMapper_mapsMediaAndAttachedEvent_withoutLeakingDto() {
        val mapped =
            PostResponse(
                id = "post-1",
                authorUserId = "user-1",
                authorName = "Ivan Petrov",
                authorProfileImageUrl = "/uploads/images/user-avatar.jpg",
                snoId = "sno-1",
                snoName = "AI Club",
                snoProfileImageUrl = "/uploads/images/sno-avatar.jpg",
                body = null,
                media =
                    listOf(
                        PostMediaResponse(
                            id = "media-1",
                            url = "http://localhost:8080/uploads/images/post.jpg",
                            mimeType = "image/jpeg",
                            width = 640,
                            height = 480,
                            sortOrder = 2,
                        ),
                    ),
                attachedEvent =
                    EventResponse(
                        id = "event-1",
                        title = "Attached event",
                        description = "Desc",
                        startDateTime = "2026-06-12T10:00:00Z",
                        endDateTime = "2026-06-12T12:00:00Z",
                        location = "Hall",
                        isOnline = false,
                        onlineLink = null,
                        organizerId = "user-1",
                        organizerName = "Ivan Petrov",
                        snoId = "sno-1",
                        snoName = "AI Club",
                        category = "conference",
                        tags = emptyList(),
                    ),
                commentsPreview =
                    listOf(
                        PostCommentResponse(
                            id = "comment-1",
                            postId = "post-1",
                            authorUserId = "user-2",
                            authorName = "Comment Author",
                            authorProfileImageUrl = "/uploads/images/comment-avatar.jpg",
                            body = "Comment",
                            createdAt = "2026-04-18T10:01:00Z",
                            updatedAt = "2026-04-18T10:01:00Z",
                        ),
                    ),
                createdAt = "2026-04-18T10:00:00Z",
                updatedAt = "2026-04-18T10:00:00Z",
            ).toSocialPost()

        assertThat(mapped.body).isEmpty()
        assertThat(mapped.authorProfileImageUrl).isEqualTo(
            ServerAssetUrlResolver().toDisplayUrl("/uploads/images/user-avatar.jpg"),
        )
        assertThat(mapped.snoProfileImageUrl).isEqualTo(
            ServerAssetUrlResolver().toDisplayUrl("/uploads/images/sno-avatar.jpg"),
        )
        assertThat(mapped.commentsPreview.first().authorProfileImageUrl).isEqualTo(
            ServerAssetUrlResolver().toDisplayUrl("/uploads/images/comment-avatar.jpg"),
        )
        assertThat(mapped.media).hasSize(1)
        assertThat(mapped.media.first().url).isEqualTo(
            ServerAssetUrlResolver().toDisplayUrl("http://localhost:8080/uploads/images/post.jpg"),
        )
        assertThat(mapped.media.first().mimeType).isEqualTo("image/jpeg")
        assertThat(mapped.media.first().sortOrder).isEqualTo(2)
        assertThat(mapped.attachedEvent?.id).isEqualTo("event-1")
        assertThat(mapped.attachedEvent?.title).isEqualTo("Attached event")
    }

    @Test
    fun feedItemMapper_keepsNestedPostMedia_forFeedUi() {
        val mapped =
            FeedItemResponse(
                id = "feed-1",
                itemType = "POST_CREATED",
                sourceType = "USER",
                sourceId = "user-1",
                targetType = "POST",
                targetId = "post-1",
                postId = "post-1",
                summary = "Публикация",
                createdAt = "2026-04-18T10:00:00Z",
                post =
                    PostResponse(
                        id = "post-1",
                        authorUserId = "user-1",
                        authorName = "Ivan Petrov",
                        body = "Body",
                        media =
                            listOf(
                                PostMediaResponse(
                                    id = "media-1",
                                    url = "/uploads/images/post.jpg",
                                    mimeType = "image/jpeg",
                                    sortOrder = 0,
                                ),
                            ),
                        createdAt = "2026-04-18T10:00:00Z",
                        updatedAt = "2026-04-18T10:00:00Z",
                    ),
            ).toFeedItem()

        assertThat(mapped.post).isNotNull()
        assertThat(mapped.post?.media).hasSize(1)
        assertThat(mapped.post?.media?.first()?.url).isEqualTo(
            ServerAssetUrlResolver().toDisplayUrl("/uploads/images/post.jpg"),
        )
    }

    @Test
    fun snoMapper_handlesPartialPayload() {
        val mapped =
            SnoResponse(
                id = "sno-1",
                fullName = "Partial SNO",
                description = null,
                universityId = "uni-1",
                universityName = null,
                headId = "head-1",
                headName = null,
                profileImageUrl = "/uploads/images/sno-avatar.jpg",
                socialLinks = emptyList(),
                category = "Информационные технологии",
                tags = listOf("AI", "mobile"),
                memberCount = 0,
                eventCount = 0,
            ).toSno()

        assertThat(mapped.name).isEqualTo("Partial SNO")
        assertThat(mapped.university).isEqualTo("uni-1")
        assertThat(mapped.headName).isEmpty()
        assertThat(mapped.description).isEmpty()
        assertThat(mapped.avatarUrl).isEqualTo(
            ServerAssetUrlResolver().toDisplayUrl("/uploads/images/sno-avatar.jpg"),
        )
        assertThat(mapped.category).isEqualTo("Информационные технологии")
        assertThat(mapped.tags).containsExactly("AI", "mobile").inOrder()
    }

    @Test
    fun universityMapper_handlesOptionalCity() {
        val mapped =
            UniversityResponse(
                id = "university-1",
                name = "Test University",
                city = null,
                status = "ACTIVE",
                createdAt = "2026-04-17T00:00:00Z",
            ).toUniversity()

        assertThat(mapped.id).isEqualTo("university-1")
        assertThat(mapped.name).isEqualTo("Test University")
        assertThat(mapped.city).isEmpty()
    }

    @Test
    fun snoMembershipRosterMapper_mapsOwnerAndPendingStatuses() {
        val owner =
            SnoMembershipRosterEntryResponse(
                membershipId = null,
                snoId = "sno-1",
                userId = "user-owner",
                email = "owner@example.com",
                firstName = "Owner",
                lastName = "Lead",
                middleName = null,
                profileImageUrl = "/uploads/images/owner-avatar.jpg",
                status = "APPROVED",
                position = "leader",
                isOwner = true,
                createdAt = "2026-04-17T00:00:00Z",
            ).toSnoMembershipRosterEntry()
        val applicant =
            SnoMembershipRosterEntryResponse(
                membershipId = "membership-1",
                snoId = "sno-1",
                userId = "user-2",
                email = "student@example.com",
                firstName = "Student",
                lastName = "Applicant",
                middleName = null,
                profileImageUrl = "/uploads/images/applicant-avatar.jpg",
                status = "PENDING",
                position = "member",
                isOwner = false,
                createdAt = "2026-04-17T00:00:00Z",
            ).toSnoMembershipRosterEntry()

        assertThat(owner.role).isEqualTo(SnoRole.LEADER)
        assertThat(owner.status).isEqualTo(SnoMembershipStatus.APPROVED)
        assertThat(owner.avatarUrl).isEqualTo(
            ServerAssetUrlResolver().toDisplayUrl("/uploads/images/owner-avatar.jpg"),
        )
        assertThat(applicant.role).isEqualTo(SnoRole.MEMBER)
        assertThat(applicant.status).isEqualTo(SnoMembershipStatus.PENDING)
        assertThat(applicant.avatarUrl).isEqualTo(
            ServerAssetUrlResolver().toDisplayUrl("/uploads/images/applicant-avatar.jpg"),
        )
    }
}
