package ru.yasno.app.domain.profile

import ru.yasno.app.domain.common.SocialLink
import ru.yasno.app.domain.events.Event
import ru.yasno.app.domain.social.SocialPost

data class UserProfile(
    val id: String,
    val firstName: String,
    val lastName: String,
    val middleName: String = "",
    val email: String,
    val university: String = "",
    val snoName: String = "",
    val role: String = "Студент",
    val scientificSupervisor: String = "",
    val profileDescription: String = "",
    val socialLinks: List<SocialLink> = emptyList(),
    val responsibleEvents: List<Event> = emptyList(),
    val posts: List<SocialPost> = emptyList(),
    val avatarUrl: String = "",
)

data class PublicUserSearchResult(
    val id: String,
    val firstName: String,
    val lastName: String,
    val middleName: String = "",
    val university: String = "",
    val about: String = "",
    val avatarUrl: String = "",
) {
    val displayName: String
        get() =
            listOf(lastName, firstName, middleName)
                .filter { it.isNotBlank() }
                .joinToString(" ")
}
