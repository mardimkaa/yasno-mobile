package ru.yasno.app.domain.sno

import ru.yasno.app.domain.common.Contact
import ru.yasno.app.domain.common.SocialLink
import ru.yasno.app.domain.events.Event
import ru.yasno.app.domain.social.SocialPost

data class Sno(
    val id: String,
    val name: String,
    val description: String,
    val university: String,
    val headName: String,
    val membersCount: Int,
    val eventsCount: Int,
    val avatarUrl: String = "",
    val subscribersCount: Int = 0,
    val viewerIsSubscribed: Boolean = false,
    val socialLinks: List<SocialLink> = emptyList(),
    val contacts: List<Contact> = emptyList(),
    val category: String = "",
    val tags: List<String> = emptyList(),
    val createdAt: String = "",
    val announcements: List<String> = emptyList(),
    val memberNames: List<String> = emptyList(),
    val email: String = "",
    val phone: String = "",
)

data class PublicSnoMember(
    val userId: String,
    val firstName: String,
    val lastName: String,
    val middleName: String = "",
    val avatarUrl: String = "",
    val role: SnoRole = SnoRole.MEMBER,
    val isOwner: Boolean = false,
    val createdAt: String = "",
) {
    val displayName: String
        get() =
            listOf(lastName, firstName, middleName)
                .filter { it.isNotBlank() }
                .joinToString(" ")
}

data class SnoSubscriber(
    val userId: String,
    val firstName: String,
    val lastName: String,
    val middleName: String = "",
    val avatarUrl: String = "",
    val createdAt: String = "",
) {
    val displayName: String
        get() =
            listOf(lastName, firstName, middleName)
                .filter { it.isNotBlank() }
                .joinToString(" ")
}

data class SnoUpdateInput(
    val description: String? = null,
    val avatarUrl: String? = null,
    val socialLinks: List<SocialLink>? = null,
)

data class SnoCabinetSummary(
    val membersCount: Int,
    val pendingCount: Int,
    val upcomingEventsCount: Int,
    val postsWeekCount: Int,
    val latestPosts: List<SocialPost> = emptyList(),
    val upcomingEvents: List<Event> = emptyList(),
)
