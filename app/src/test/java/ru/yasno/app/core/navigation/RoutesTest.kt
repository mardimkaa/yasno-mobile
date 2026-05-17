package ru.yasno.app.core.navigation

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class RoutesTest {
    @Test
    fun resetPassword_buildsEncodedDeepLinkRoute() {
        val route = Routes.resetPassword("token with spaces/+")

        assertThat(route).isEqualTo("reset-password?token=token%20with%20spaces%2F%2B")
    }

    @Test
    fun activityHistory_buildsEncodedScopedRoute() {
        val route = Routes.eventActivity("event 1", "История события")

        assertThat(
            route,
        ).isEqualTo(
            "activity/EVENT/event%201?title=%D0%98%D1%81%D1%82%D0%BE%D1%80%D0%B8%D1%8F%20%D1%81%D0%BE%D0%B1%D1%8B%D1%82%D0%B8%D1%8F",
        )
    }

    @Test
    fun profileEvents_returnsLiteralRoute() {
        assertThat(Routes.profileEvents()).isEqualTo("profile/events")
    }

    @Test
    fun profileAccountRoutes_areLiteralRoutes() {
        assertThat(Routes.EDIT_PROFILE).isEqualTo("profile/edit")
        assertThat(Routes.SETTINGS).isEqualTo("settings")
    }

    @Test
    fun messages_routeTemplate_containsPeerQueryArgument() {
        assertThat(Routes.MESSAGES).isEqualTo("messages?peerUserId={peerUserId}")
    }

    @Test
    fun messages_buildsEncodedRoute() {
        val route = Routes.messages("user id/+")

        assertThat(route).isEqualTo("messages?peerUserId=user%20id%2F%2B")
    }

    @Test
    fun eventCatalog_returnsLiteralRoute() {
        assertThat(Routes.eventCatalog()).isEqualTo("events")
    }

    @Test
    fun chat_buildsEncodedRoute() {
        val route = Routes.chat("chat id/+")

        assertThat(route).isEqualTo("chat/chat%20id%2F%2B")
    }

    @Test
    fun chatDeepLinks_includeCustomSchemeAndWebRoutes() {
        val patterns = Routes.DeepLink.chat.map { it.uriPattern }

        assertThat(patterns).containsExactly(
            "yasno://chat/{chatId}",
            "https://api.yasno.ru/chat/{chatId}",
            "https://yasno.ru/chat/{chatId}",
        )
    }

    @Test
    fun createPost_buildsEncodedRoute() {
        val route =
            Routes.createPost(
                targetType = Routes.CREATE_POST_TARGET_SNO,
                targetId = "sno id/+",
                attachedEventId = "event id/+",
            )

        assertThat(route).isEqualTo("create_post?targetType=SNO&targetId=sno%20id%2F%2B&attachedEventId=event%20id%2F%2B")
    }

    @Test
    fun postDetail_buildsRouteWithFocusComments() {
        val route = Routes.postDetail("post 1", focusComments = true)

        assertThat(route).isEqualTo("post/post 1?focusComments=true")
    }

    @Test
    fun postActivity_buildsEncodedScopedRoute() {
        val route = Routes.activityHistory("POST", "post 1", "История публикации")
        val expectedRoute =
            "activity/POST/post%201?title=" +
                "%D0%98%D1%81%D1%82%D0%BE%D1%80%D0%B8%D1%8F%20%D0%BF%D1%83%D0%B1%D0%BB%D0%B8%D0%BA%D0%B0%D1%86%D0%B8%D0%B8"

        assertThat(route).isEqualTo(expectedRoute)
    }

    @Test
    fun profileEventsDeepLinks_includeCustomSchemeAndWebRoutes() {
        val patterns = Routes.DeepLink.profileEvents.map { it.uriPattern }

        assertThat(patterns).containsExactly(
            "yasno://profile/events",
            "https://api.yasno.ru/profile/events",
            "https://yasno.ru/profile/events",
        )
    }
}
