package ru.yasno.app.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import ru.yasno.app.domain.events.Event
import ru.yasno.app.domain.social.SocialPost
import ru.yasno.app.domain.social.WallItem
import ru.yasno.app.ui.theme.YasnoSpacing

@Composable
fun WallItemCard(
    item: WallItem,
    onPostClick: (String) -> Unit,
    onEventClick: (String) -> Unit,
    onToggleEventRegistration: (Event) -> Unit = {},
    onUserClick: (String) -> Unit = {},
    onSnoClick: (String) -> Unit = {},
    onReactionClick: (String) -> Unit = {},
    onCommentClick: (String) -> Unit = {},
    onShareClick: (SocialPost) -> Unit = {},
    onMediaClick: (String, Int) -> Unit = { _, _ -> },
    onMessageClick: (String) -> Unit = {},
    onDeleteClick: (SocialPost) -> Unit = {},
    currentUserId: String? = null,
    modifier: Modifier = Modifier,
) {
    item.post?.let { post ->
        SocialPostCard(
            post = post,
            currentUserId = currentUserId,
            modifier = modifier.padding(horizontal = YasnoSpacing.space20, vertical = YasnoSpacing.space6),
            sourceName = item.snoName.ifBlank { item.actorName }.ifBlank { post.snoName ?: post.authorName },
            onClick = { onPostClick(post.id.ifBlank { item.postId.ifBlank { item.targetId } }) },
            onAuthorClick = onUserClick,
            onSnoClick = onSnoClick,
            onAttachedEventClick = onEventClick,
            onReactionClick = onReactionClick,
            onCommentClick = onCommentClick,
            onShareClick = onShareClick,
            onMediaClick = onMediaClick,
            onMessageClick = onMessageClick,
            onDeleteClick = onDeleteClick,
        )
        return
    }

    item.event?.let { event ->
        FeedEventCard(
            event = event,
            modifier = modifier.padding(horizontal = YasnoSpacing.space20, vertical = YasnoSpacing.space6),
            sourceName = item.snoName.ifBlank { event.snoName },
            onToggleRegistration = onToggleEventRegistration,
            onClick = { onEventClick(event.id.ifBlank { item.eventId.ifBlank { item.targetId } }) },
        )
    }
}
