package ru.yasno.app.ui.screen.home

import androidx.compose.runtime.Composable
import ru.yasno.app.auth.AuthUser
import ru.yasno.app.data.SampleData
import ru.yasno.app.domain.social.FeedItem
import ru.yasno.app.ui.preview.DevicePreviews
import ru.yasno.app.ui.theme.YasnoTheme

@DevicePreviews
@Composable
internal fun HomeContentPreview() {
    val sampleUser = SampleData.currentUser
    val event = SampleData.events.first()
    YasnoTheme {
        HomeContent(
            uiState =
                HomeUiState(
                    authUser =
                        AuthUser(
                            id = "preview",
                            email = sampleUser.email,
                            firstName = sampleUser.firstName,
                            lastName = sampleUser.lastName,
                            middleName = sampleUser.middleName,
                        ),
                    socialFeedItems =
                        listOf(
                            FeedItem(
                                id = "preview-event",
                                itemType = "EVENT_CREATED",
                                sourceType = "SNO",
                                sourceId = event.snoId,
                                sourceName = event.snoName,
                                targetType = "EVENT",
                                targetId = event.id,
                                eventId = event.id,
                                summary = event.title,
                                createdAt = "2026-04-22T08:00:00Z",
                                event = event,
                            ),
                        ),
                ),
            onEventClick = {},
        )
    }
}
