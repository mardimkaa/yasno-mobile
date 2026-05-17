package ru.yasno.app.core.navigation

import androidx.navigation.navDeepLink
import java.net.URLEncoder
import kotlin.text.Charsets.UTF_8

object Routes {
    object ResultKeys {
        const val LOGIN_MESSAGE = "login_message"
        const val PROFILE_MESSAGE = "profile_message"
        const val PUBLIC_PROFILE_MESSAGE = "public_profile_message"
        const val SNO_LIST_MESSAGE = "sno_list_message"
        const val SNO_DETAIL_MESSAGE = "sno_detail_message"
        const val HOME_MESSAGE = "home_message"
    }

    const val ONBOARDING = "onboarding"
    const val LOGIN = "login"
    const val REGISTER = "register"
    const val FORGOT_PASSWORD = "forgot_password"
    const val RESET_PASSWORD = "reset-password?token={token}"
    const val HOME = "home"
    const val EVENT_CATALOG = "events"
    const val MESSAGES = "messages?peerUserId={peerUserId}"
    const val CHAT = "chat/{chatId}"
    const val EVENT_DETAIL = "event/{eventId}"
    const val POST_DETAIL = "post/{postId}?focusComments={focusComments}"
    const val POST_MEDIA = "post/{postId}/media?index={index}"
    const val SNO_LIST = "sno_list"
    const val SNO_DETAIL = "sno/{snoId}"
    const val SNO_CABINET = "sno/{snoId}/cabinet?tab={tab}"
    const val SNO_AUDIT = "sno/{snoId}/audit"
    const val SNO_MEMBERS_MANAGEMENT = "sno/{snoId}/members"
    const val SNO_PEOPLE = "sno/{snoId}/people?tab={tab}"
    const val PROFILE = "profile"
    const val PROFILE_POSTS = "profile/posts"
    const val PROFILE_EVENTS = "profile/events"
    const val PROFILE_REGISTERED_EVENTS = "profile/registered-events"
    const val PROFILE_SNO = "profile/sno"
    const val EDIT_PROFILE = "profile/edit"
    const val SETTINGS = "settings"
    const val LINKED_ACCOUNTS = "settings/linked-accounts"
    const val PROFILE_SETUP = "profile/setup"
    const val PUBLIC_PROFILE = "user/{userId}/public"
    const val CHANGE_PASSWORD = "change_password"
    const val SEARCH = "search?query={query}&tab={tab}&snoId={snoId}"
    const val NOTIFICATIONS = "notifications"
    const val ACTIVITY_HISTORY = "activity/{scopeType}/{scopeId}?title={title}"
    const val MODERATION_CASE = "moderation/cases/{caseId}"
    const val CREATE_EVENT = "create_event?snoId={snoId}&eventId={eventId}"
    const val CREATE_POST = "create_post?targetType={targetType}&targetId={targetId}&attachedEventId={attachedEventId}"
    const val EDIT_POST = "post/{postId}/edit"
    const val POST_REPOST = "post/{postId}/repost"
    const val POST_REACTIONS = "post/{postId}/reactions"
    const val CREATE_SNO = "create_sno"

    const val CREATE_POST_TARGET_USER = "USER"
    const val CREATE_POST_TARGET_SNO = "SNO"

    fun eventDetail(eventId: String) = "event/$eventId"

    fun eventCatalog() = EVENT_CATALOG

    fun messages(peerUserId: String = ""): String {
        val encodedPeerUserId = URLEncoder.encode(peerUserId, UTF_8.name()).replace("+", "%20")
        return "messages?peerUserId=$encodedPeerUserId"
    }

    fun postDetail(
        postId: String,
        focusComments: Boolean = false,
    ) = "post/$postId?focusComments=$focusComments"

    fun postMedia(
        postId: String,
        index: Int = 0,
    ) = "post/$postId/media?index=$index"

    fun chat(chatId: String): String {
        val encodedChatId = URLEncoder.encode(chatId, UTF_8.name()).replace("+", "%20")
        return "chat/$encodedChatId"
    }

    fun snoDetail(snoId: String) = "sno/$snoId"

    fun snoCabinet(
        snoId: String,
        tab: String = "overview",
    ): String {
        val encodedSnoId = URLEncoder.encode(snoId, UTF_8.name()).replace("+", "%20")
        val encodedTab = URLEncoder.encode(tab, UTF_8.name()).replace("+", "%20")
        return "sno/$encodedSnoId/cabinet?tab=$encodedTab"
    }

    fun snoAudit(snoId: String) = "sno/${URLEncoder.encode(snoId, UTF_8.name()).replace("+", "%20")}/audit"

    fun snoPeople(
        snoId: String,
        tab: String = "members",
    ): String {
        val encodedSnoId = URLEncoder.encode(snoId, UTF_8.name()).replace("+", "%20")
        val encodedTab = URLEncoder.encode(tab, UTF_8.name()).replace("+", "%20")
        return "sno/$encodedSnoId/people?tab=$encodedTab"
    }

    fun moderationCase(caseId: String) = "moderation/cases/$caseId"

    fun activityHistory(
        scopeType: String,
        scopeId: String,
        title: String = "",
    ): String {
        val encodedScopeType = URLEncoder.encode(scopeType, UTF_8.name()).replace("+", "%20")
        val encodedScopeId = URLEncoder.encode(scopeId, UTF_8.name()).replace("+", "%20")
        val encodedTitle = URLEncoder.encode(title, UTF_8.name()).replace("+", "%20")
        return "activity/$encodedScopeType/$encodedScopeId?title=$encodedTitle"
    }

    fun userActivity(
        userId: String,
        title: String = "",
    ) = activityHistory("USER", userId, title)

    fun snoActivity(
        snoId: String,
        title: String = "",
    ) = activityHistory("SNO", snoId, title)

    fun eventActivity(
        eventId: String,
        title: String = "",
    ) = activityHistory("EVENT", eventId, title)

    fun snoMembersManagement(snoId: String) = "sno/$snoId/members"

    fun profilePosts() = PROFILE_POSTS

    fun profileEvents() = PROFILE_EVENTS

    fun profileRegisteredEvents() = PROFILE_REGISTERED_EVENTS

    fun profileSno() = PROFILE_SNO

    fun publicProfile(userId: String) = "user/$userId/public"

    fun search(
        query: String = "",
        tab: String = "events",
        snoId: String = "",
    ): String {
        val encodedQuery = URLEncoder.encode(query, UTF_8.name()).replace("+", "%20")
        val encodedTab = URLEncoder.encode(tab, UTF_8.name()).replace("+", "%20")
        val encodedSnoId = URLEncoder.encode(snoId, UTF_8.name()).replace("+", "%20")
        return "search?query=$encodedQuery&tab=$encodedTab&snoId=$encodedSnoId"
    }

    fun createEvent(
        snoId: String = "",
        eventId: String = "",
    ): String {
        val encodedSnoId = URLEncoder.encode(snoId, UTF_8.name()).replace("+", "%20")
        val encodedEventId = URLEncoder.encode(eventId, UTF_8.name()).replace("+", "%20")
        return "create_event?snoId=$encodedSnoId&eventId=$encodedEventId"
    }

    fun createPost(
        targetType: String = CREATE_POST_TARGET_USER,
        targetId: String = "",
        attachedEventId: String = "",
    ): String {
        val encodedTargetType = URLEncoder.encode(targetType, UTF_8.name()).replace("+", "%20")
        val encodedTargetId = URLEncoder.encode(targetId, UTF_8.name()).replace("+", "%20")
        val encodedAttachedEventId = URLEncoder.encode(attachedEventId, UTF_8.name()).replace("+", "%20")
        return "create_post?targetType=$encodedTargetType&targetId=$encodedTargetId&attachedEventId=$encodedAttachedEventId"
    }

    fun editEvent(eventId: String): String = createEvent(eventId = eventId)

    fun editPost(postId: String): String = "post/$postId/edit"

    fun repostPost(postId: String): String = "post/$postId/repost"

    fun postReactions(postId: String): String = "post/$postId/reactions"

    fun resetPassword(token: String): String {
        val encodedToken = URLEncoder.encode(token, UTF_8.name()).replace("+", "%20")
        return "reset-password?token=$encodedToken"
    }

    /** Deep link URI patterns that map to each route. */
    object DeepLink {
        private const val CUSTOM_SCHEME = "yasno"
        private const val PRIMARY_WEB_HOST = "api.yasno.ru"
        private const val LEGACY_WEB_HOST = "yasno.ru"

        private fun webLinks(pathPattern: String) =
            listOf(
                navDeepLink { uriPattern = "https://$PRIMARY_WEB_HOST/$pathPattern" },
                navDeepLink { uriPattern = "https://$LEGACY_WEB_HOST/$pathPattern" },
            )

        val event =
            listOf(
                navDeepLink { uriPattern = "$CUSTOM_SCHEME://event/{eventId}" },
            ) + webLinks("event/{eventId}")

        val post =
            listOf(
                navDeepLink { uriPattern = "$CUSTOM_SCHEME://post/{postId}" },
            ) + webLinks("post/{postId}")

        val chat =
            listOf(
                navDeepLink { uriPattern = "$CUSTOM_SCHEME://chat/{chatId}" },
            ) + webLinks("chat/{chatId}")

        val sno =
            listOf(
                navDeepLink { uriPattern = "$CUSTOM_SCHEME://sno/{snoId}" },
            ) + webLinks("sno/{snoId}")

        val profile =
            listOf(
                navDeepLink { uriPattern = "$CUSTOM_SCHEME://profile" },
            ) + webLinks("profile")

        val profileEvents =
            listOf(
                navDeepLink { uriPattern = "$CUSTOM_SCHEME://profile/events" },
            ) + webLinks("profile/events")

        val publicProfile =
            listOf(
                navDeepLink { uriPattern = "$CUSTOM_SCHEME://user/{userId}/public" },
            ) + webLinks("user/{userId}/public")

        val moderationCase =
            listOf(
                navDeepLink { uriPattern = "$CUSTOM_SCHEME://moderation/cases/{caseId}" },
            ) + webLinks("moderation/cases/{caseId}")

        val resetPassword =
            listOf(
                navDeepLink { uriPattern = "$CUSTOM_SCHEME://reset-password?token={token}" },
            ) + webLinks("reset-password?token={token}")
    }
}
