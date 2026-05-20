package ru.yasno.app.ui.components.post

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import ru.yasno.app.domain.events.Event
import ru.yasno.app.domain.social.PostMedia
import ru.yasno.app.domain.social.SocialPost
import ru.yasno.app.ui.components.YasnoAvatar
import ru.yasno.app.ui.components.YasnoSnoAvatar
import ru.yasno.app.ui.components.yasnoCardShape
import ru.yasno.app.ui.components.yasnoSurfaceCardColors
import ru.yasno.app.ui.components.yasnoSurfaceCardElevation
import ru.yasno.app.ui.theme.YasnoRadius
import ru.yasno.app.ui.theme.YasnoSpacing

/**
 * Actions a viewer can perform on a post. Each handler is null for callers that don't
 * support that action (e.g. profile screens won't expose pin/unpin). The card hides
 * the corresponding UI element when its handler is null OR when the post's `can*` flag
 * says the viewer doesn't have permission server-side.
 */
data class PostActions(
    val onOpen: (() -> Unit)? = null,
    val onAuthorClick: (() -> Unit)? = null,
    val onSnoClick: (() -> Unit)? = null,
    val onLikeToggle: (() -> Unit)? = null,
    val onComment: (() -> Unit)? = null,
    val onRepost: (() -> Unit)? = null,
    val onEdit: (() -> Unit)? = null,
    val onDelete: (() -> Unit)? = null,
    val onPin: (() -> Unit)? = null,
    val onUnpin: (() -> Unit)? = null,
    val onMediaClick: ((index: Int) -> Unit)? = null,
    val onAttachedEventClick: ((Event) -> Unit)? = null,
)

/**
 * Reusable post renderer used on every wall (profile, SNO, feed, post detail).
 *
 * Header: avatar + author/SNO + relative time + "📌 Закреплено"
 * Body: text (clamped to 6 lines on first render — caller passes the post to a detail screen
 *       to show the full body). Hidden when blank.
 * Media: 1 → full width, 2 → split, 3+ → 2×2 grid with "+N" overlay.
 * Attached event: compact card with cover, title, datetime, location.
 * Repost block: collapsed preview of original.
 * Action row: Like, Comment, Repost, …menu (Edit/Delete/Pin/Unpin per [PostActions] flags).
 */
@Composable
fun SocialPostCard(
    post: SocialPost,
    actions: PostActions = PostActions(),
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = yasnoSurfaceCardColors(),
        elevation = yasnoSurfaceCardElevation(),
        shape = yasnoCardShape(),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clickable(enabled = actions.onOpen != null) { actions.onOpen?.invoke() }
                    .padding(YasnoSpacing.space12),
        ) {
            PostHeader(post = post, actions = actions)
            if (!post.body.isNullOrBlank()) {
                Spacer(Modifier.height(YasnoSpacing.space8))
                Text(
                    text = post.body,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 6,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (post.media.isNotEmpty()) {
                Spacer(Modifier.height(YasnoSpacing.space8))
                MediaGrid(media = post.media, onMediaClick = actions.onMediaClick)
            }
            post.attachedEvent?.let { event ->
                Spacer(Modifier.height(YasnoSpacing.space8))
                AttachedEventBlock(event = event, onClick = { actions.onAttachedEventClick?.invoke(event) })
            }
            post.repostOf?.let { repost ->
                Spacer(Modifier.height(YasnoSpacing.space8))
                RepostPreview(repost = repost)
            }
            Spacer(Modifier.height(YasnoSpacing.space8))
            PostActionRow(post = post, actions = actions)
        }
    }
}

@Composable
private fun PostHeader(
    post: SocialPost,
    actions: PostActions,
) {
    val title = post.snoName?.takeIf { it.isNotBlank() } ?: post.authorName
    val avatarUrl =
        if (!post.snoName.isNullOrBlank()) {
            post.snoProfileImageUrl.takeUnlessBlank() ?: post.authorProfileImageUrl.takeUnlessBlank()
        } else {
            post.authorProfileImageUrl.takeUnlessBlank()
        }
    val onAvatarClick =
        if (!post.snoId.isNullOrBlank() && !post.snoName.isNullOrBlank()) {
            actions.onSnoClick
        } else {
            actions.onAuthorClick
        }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(
            modifier =
                Modifier
                    .clickable(enabled = onAvatarClick != null) { onAvatarClick?.invoke() },
            contentAlignment = Alignment.Center,
        ) {
            if (!post.snoName.isNullOrBlank()) {
                YasnoSnoAvatar(seed = title, avatarUrl = avatarUrl, size = 40.dp)
            } else {
                YasnoAvatar(seed = title, avatarUrl = avatarUrl, size = 40.dp)
            }
        }
        Spacer(Modifier.width(YasnoSpacing.space10))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier =
                        Modifier
                            .weight(1f, fill = false)
                            .clickable(enabled = post.snoId != null && actions.onSnoClick != null) {
                                actions.onSnoClick?.invoke()
                            },
                )
                if (post.isPinned) {
                    Spacer(Modifier.width(YasnoSpacing.space6))
                    Icon(
                        imageVector = Icons.Filled.PushPin,
                        contentDescription = "Закреплено",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
            if (post.snoName != null && post.snoName.isNotBlank() && post.authorName.isNotBlank()) {
                Text(
                    text = "${post.authorName} · ${post.createdAt.shortDateTime()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                Text(
                    text = post.createdAt.shortDateTime(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        PostHeaderMenu(post = post, actions = actions)
    }
}

@Composable
private fun PostHeaderMenu(
    post: SocialPost,
    actions: PostActions,
) {
    var expanded by remember { mutableStateOf(false) }
    val canEdit = post.canEdit && actions.onEdit != null
    val canDelete = post.canDelete && actions.onDelete != null
    val canPin = post.canPin && !post.isPinned && actions.onPin != null
    val canUnpin = post.canPin && post.isPinned && actions.onUnpin != null
    if (!canEdit && !canDelete && !canPin && !canUnpin) return
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.Filled.MoreVert, contentDescription = "Действия")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            if (canEdit) {
                DropdownMenuItem(
                    text = { Text("Редактировать") },
                    onClick = {
                        expanded = false
                        actions.onEdit?.invoke()
                    },
                    leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                )
            }
            if (canPin) {
                DropdownMenuItem(
                    text = { Text("Закрепить") },
                    onClick = {
                        expanded = false
                        actions.onPin?.invoke()
                    },
                    leadingIcon = { Icon(Icons.Filled.PushPin, contentDescription = null) },
                )
            }
            if (canUnpin) {
                DropdownMenuItem(
                    text = { Text("Открепить") },
                    onClick = {
                        expanded = false
                        actions.onUnpin?.invoke()
                    },
                    leadingIcon = { Icon(Icons.Filled.PushPin, contentDescription = null) },
                )
            }
            if (canDelete) {
                DropdownMenuItem(
                    text = { Text("Удалить", color = MaterialTheme.colorScheme.error) },
                    onClick = {
                        expanded = false
                        actions.onDelete?.invoke()
                    },
                )
            }
        }
    }
}

@Composable
private fun PostActionRow(
    post: SocialPost,
    actions: PostActions,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(YasnoSpacing.space4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val liked = post.viewerReaction == "LIKE"
        IconButton(
            onClick = { actions.onLikeToggle?.invoke() },
            enabled = actions.onLikeToggle != null,
        ) {
            Icon(
                imageVector = if (liked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                contentDescription = "Нравится",
                tint = if (liked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
        }
        if (post.reactionSummary.likesCount > 0) {
            Text(
                text = post.reactionSummary.likesCount.toString(),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Spacer(Modifier.width(YasnoSpacing.space8))
        IconButton(
            onClick = { actions.onComment?.invoke() },
            enabled = post.canComment && actions.onComment != null,
        ) {
            Icon(Icons.AutoMirrored.Filled.Comment, contentDescription = "Комментарии")
        }
        if (post.commentsCount > 0) {
            Text(
                text = post.commentsCount.toString(),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Spacer(Modifier.width(YasnoSpacing.space8))
        if (actions.onRepost != null && post.canRepost) {
            IconButton(onClick = { actions.onRepost.invoke() }) {
                Icon(Icons.Filled.Repeat, contentDescription = "Поделиться")
            }
            if (post.repostsCount > 0) {
                Text(
                    text = post.repostsCount.toString(),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun MediaGrid(
    media: List<PostMedia>,
    onMediaClick: ((Int) -> Unit)? = null,
) {
    val configuration = LocalConfiguration.current
    val maxWidth = configuration.screenWidthDp.dp - YasnoSpacing.space24
    val cellSize = maxWidth / 2
    val rounded = RoundedCornerShape(YasnoRadius.radius8)
    when (media.size) {
        1 -> {
            AsyncImage(
                model = media[0].url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .background(MaterialTheme.colorScheme.surfaceVariant, rounded)
                        .clickable(enabled = onMediaClick != null) { onMediaClick?.invoke(0) },
            )
        }
        2 -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(YasnoSpacing.space4),
            ) {
                media.forEachIndexed { idx, item ->
                    AsyncImage(
                        model = item.url,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier =
                            Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .background(MaterialTheme.colorScheme.surfaceVariant, rounded)
                                .clickable(enabled = onMediaClick != null) { onMediaClick?.invoke(idx) },
                    )
                }
            }
        }
        else -> {
            // 3+: 2x2 grid; if more than 4, last cell shows "+N".
            val visible = media.take(4)
            val overflow = (media.size - 4).coerceAtLeast(0)
            Column(verticalArrangement = Arrangement.spacedBy(YasnoSpacing.space4)) {
                Row(horizontalArrangement = Arrangement.spacedBy(YasnoSpacing.space4)) {
                    MediaCell(visible.getOrNull(0), cellSize, rounded, 0, onMediaClick)
                    MediaCell(visible.getOrNull(1), cellSize, rounded, 1, onMediaClick)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(YasnoSpacing.space4)) {
                    MediaCell(visible.getOrNull(2), cellSize, rounded, 2, onMediaClick)
                    MediaCellWithOverflow(visible.getOrNull(3), overflow, cellSize, rounded, 3, onMediaClick)
                }
            }
        }
    }
}

@Composable
private fun MediaCell(
    media: PostMedia?,
    size: Dp,
    shape: RoundedCornerShape,
    index: Int,
    onMediaClick: ((Int) -> Unit)?,
) {
    if (media == null) return
    AsyncImage(
        model = media.url,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier =
            Modifier
                .size(size)
                .background(MaterialTheme.colorScheme.surfaceVariant, shape)
                .clickable(enabled = onMediaClick != null) { onMediaClick?.invoke(index) },
    )
}

@Composable
private fun MediaCellWithOverflow(
    media: PostMedia?,
    overflowCount: Int,
    size: Dp,
    shape: RoundedCornerShape,
    index: Int,
    onMediaClick: ((Int) -> Unit)?,
) {
    if (media == null) return
    Box(
        modifier =
            Modifier
                .size(size)
                .background(MaterialTheme.colorScheme.surfaceVariant, shape)
                .clickable(enabled = onMediaClick != null) { onMediaClick?.invoke(index) },
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = media.url,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(size),
        )
        if (overflowCount > 0) {
            Box(
                modifier =
                    Modifier
                        .size(size)
                        .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.45f), shape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "+$overflowCount",
                    color = MaterialTheme.colorScheme.onPrimary,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun AttachedEventBlock(
    event: Event,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(YasnoRadius.radius8),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(YasnoSpacing.space10)) {
            if (event.bannerUrl.isNotBlank()) {
                AsyncImage(
                    model = event.bannerUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(YasnoRadius.radius8)),
                )
                Spacer(Modifier.height(YasnoSpacing.space8))
            }
            Text(
                text = event.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(YasnoSpacing.space4))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.CalendarMonth,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(YasnoSpacing.space4))
                Text(
                    text = "${event.date} · ${event.time}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (event.location.isNotBlank()) {
                Spacer(Modifier.height(YasnoSpacing.space2))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.LocationOn,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(YasnoSpacing.space4))
                    Text(
                        text = event.location,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun RepostPreview(repost: ru.yasno.app.domain.social.RepostedPostPreview) {
    Surface(
        shape = RoundedCornerShape(YasnoRadius.radius8),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(YasnoSpacing.space10)) {
            val title = repost.snoName?.takeIf { it.isNotBlank() } ?: repost.authorName
            val avatarUrl =
                if (!repost.snoName.isNullOrBlank()) {
                    repost.snoProfileImageUrl.takeUnlessBlank() ?: repost.authorProfileImageUrl.takeUnlessBlank()
                } else {
                    repost.authorProfileImageUrl.takeUnlessBlank()
                }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!repost.snoName.isNullOrBlank()) {
                    YasnoSnoAvatar(seed = title, avatarUrl = avatarUrl, size = 28.dp)
                } else {
                    YasnoAvatar(seed = title, avatarUrl = avatarUrl, size = 28.dp)
                }
                Spacer(Modifier.width(YasnoSpacing.space8))
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (repost.body.isNotBlank()) {
                Spacer(Modifier.height(YasnoSpacing.space4))
                Text(
                    text = repost.body,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (repost.media.isNotEmpty()) {
                Spacer(Modifier.height(YasnoSpacing.space6))
                AsyncImage(
                    model = repost.media[0].url,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(YasnoRadius.radius8)),
                )
            }
        }
    }
}

private fun String?.takeUnlessBlank(): String? = this?.takeIf { it.isNotBlank() }

private fun String.shortDateTime(): String {
    // Server returns ISO-8601; trim seconds and TZ for compactness in the post header.
    val tIndex = indexOf('T').takeIf { it > 0 } ?: return this
    val date = substring(0, tIndex)
    val timeRaw = substring(tIndex + 1)
    val time = timeRaw.takeWhile { it != '.' && it != '+' && it != 'Z' }
    val hhmm = time.split(':').take(2).joinToString(":")
    return "$date $hhmm".trim()
}
