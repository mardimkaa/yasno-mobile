package ru.yasno.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.ImageNotSupported
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.compose.SubcomposeAsyncImageContent
import ru.yasno.app.R
import ru.yasno.app.domain.events.ApplicationStatus
import ru.yasno.app.domain.events.Event
import ru.yasno.app.domain.events.EventStatus
import ru.yasno.app.domain.social.PostMedia
import ru.yasno.app.domain.social.RepostedPostPreview
import ru.yasno.app.domain.social.SocialPost
import ru.yasno.app.ui.theme.YasnoRadius
import ru.yasno.app.ui.theme.YasnoSpacing
import timber.log.Timber
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun SocialPostCard(
    post: SocialPost,
    modifier: Modifier = Modifier,
    sourceName: String? = null,
    currentUserId: String? = null,
    maxBodyLines: Int = 5,
    onClick: (() -> Unit)? = null,
    onAuthorClick: ((String) -> Unit)? = null,
    onSnoClick: ((String) -> Unit)? = null,
    onAttachedEventClick: ((String) -> Unit)? = null,
    onReactionClick: ((String) -> Unit)? = null,
    onCommentClick: ((String) -> Unit)? = null,
    onShareClick: ((SocialPost) -> Unit)? = null,
    onMediaClick: ((postId: String, index: Int) -> Unit)? = null,
    onMessageClick: ((String) -> Unit)? = null,
    onDeleteClick: ((SocialPost) -> Unit)? = null,
) {
    val clickableModifier =
        if (onClick != null) {
            modifier.clickable(role = Role.Button, onClick = onClick)
        } else {
            modifier
        }
    val snoTitle = post.snoName?.takeIf { it.isNotBlank() }
    val isSnoContext = sourceName?.takeIf { it.isNotBlank() } == snoTitle
    val primaryTitle =
        if (isSnoContext) {
            snoTitle.orEmpty()
        } else {
            post.authorName.ifBlank {
                sourceName ?: snoTitle ?: stringResource(R.string.nav_profile)
            }
        }
    val secondaryTitle =
        if (isSnoContext) {
            post.authorName.takeIf { it.isNotBlank() }
        } else {
            snoTitle
        }
            ?: sourceName?.takeIf { it.isNotBlank() && it != primaryTitle }
    val avatarUrl =
        if (isSnoContext) {
            post.snoProfileImageUrl.takeUnlessBlank() ?: post.authorProfileImageUrl.takeUnlessBlank()
        } else {
            post.authorProfileImageUrl.takeUnlessBlank()
        }
    var expanded by remember(post.id) { mutableStateOf(false) }
    val shouldOfferExpand = post.body.length > 220
    var showDeleteDialog by remember(post.id) { mutableStateOf(false) }

    if (showDeleteDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(stringResource(R.string.post_delete_title)) },
            text = { Text(stringResource(R.string.post_delete_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        onDeleteClick?.invoke(post)
                    },
                ) {
                    Text(
                        text = stringResource(R.string.post_delete_confirm),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text(stringResource(R.string.post_delete_cancel))
                }
            },
        )
    }

    Column(
        modifier =
            clickableModifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface),
    ) {
        Column(modifier = Modifier.padding(horizontal = YasnoSpacing.space16, vertical = YasnoSpacing.space12)) {
            SocialAuthorRow(
                primaryTitle = primaryTitle,
                secondaryTitle = secondaryTitle,
                timestamp = post.createdAt.toSocialTimestamp(),
                avatarSeed = primaryTitle,
                avatarUrl = avatarUrl,
                avatarIsSno = isSnoContext,
                onPrimaryClick =
                    if (isSnoContext) {
                        post.snoId?.let { snoId -> onSnoClick?.let { callback -> { callback(snoId) } } }
                    } else {
                        onAuthorClick?.let { callback -> { callback(post.authorUserId) } }
                    },
                onSecondaryClick =
                    if (isSnoContext) {
                        onAuthorClick?.let { callback -> { callback(post.authorUserId) } }
                    } else {
                        post.snoId?.let { snoId -> onSnoClick?.let { callback -> { callback(snoId) } } }
                    },
                onMessageClick =
                    onMessageClick
                        ?.takeIf { post.authorUserId.isNotBlank() && currentUserId != post.authorUserId }
                        ?.let { callback -> { callback(post.authorUserId) } },
                onDeleteClick =
                    if (post.canDelete && onDeleteClick != null) {
                        { showDeleteDialog = true }
                    } else {
                        null
                    },
            )

            if (post.visibility != "VISIBLE") {
                Spacer(modifier = Modifier.height(YasnoSpacing.space6))
                Text(
                    text = post.visibility,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            if (post.body.isNotBlank()) {
                Spacer(modifier = Modifier.height(YasnoSpacing.space8))
                Text(
                    text = post.body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = if (expanded) Int.MAX_VALUE else maxBodyLines,
                    overflow = TextOverflow.Ellipsis,
                )
                if (shouldOfferExpand) {
                    TextButton(
                        onClick = { expanded = !expanded },
                        modifier = Modifier.align(Alignment.Start),
                    ) {
                        Text(stringResource(if (expanded) R.string.post_show_less else R.string.post_show_more))
                    }
                }
            }

            if (post.media.isNotEmpty()) {
                Spacer(modifier = Modifier.height(YasnoSpacing.space8))
                PostMediaGrid(
                    media = post.media,
                    onMediaClick = { index -> onMediaClick?.invoke(post.id, index) },
                )
            }

            post.attachedEvent?.let { event ->
                Spacer(modifier = Modifier.height(YasnoSpacing.space8))
                AttachedEventBlock(
                    event = event,
                    onClick = onAttachedEventClick?.let { callback -> { callback(event.id) } },
                )
            }

            post.repostOf?.let { repost ->
                Spacer(modifier = Modifier.height(YasnoSpacing.space8))
                RepostedPostBlock(repost = repost, onMediaClick = null)
            }

            Spacer(modifier = Modifier.height(YasnoSpacing.space6))
            SocialActionRow(
                isLiked = post.viewerReaction == "LIKE",
                likesCount = post.reactionSummary.likesCount,
                commentsCount = post.commentsCount,
                repostsCount = post.repostsCount,
                canComment = post.canComment,
                canRepost = post.canRepost && onShareClick != null,
                onLikeClick = { onReactionClick?.invoke(post.id) },
                onCommentClick = { onCommentClick?.invoke(post.id) },
                onShareClick = { onShareClick?.invoke(post) },
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    }
}

/**
 * Карточка мероприятия в ленте на главном экране.
 *
 * Состоит из:
 *  - [SocialAuthorRow] сверху (как у поста — для визуальной консистентности ленты);
 *  - [EventHeroCard] (фото/градиент, title, СНО, капсула адреса/времени, теги,
 *    статус-бейдж и capacity-бейдж в header) — единый дизайн с каталогом;
 *  - footer-слот с двумя `TextButton`: «Открыть детали» и регистрационный CTA
 *    (зависящий от status / applicationStatus / capacity).
 */
@Composable
fun FeedEventCard(
    event: Event,
    modifier: Modifier = Modifier,
    sourceName: String = event.snoName,
    onToggleRegistration: ((Event) -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val isHidden = event.visibility.uppercase() != "VISIBLE"
    val isPending = event.applicationStatus == ApplicationStatus.PENDING
    val isRejected = event.applicationStatus == ApplicationStatus.REJECTED
    val isCancelled = event.status == EventStatus.CANCELLED
    val isCompleted = event.status == EventStatus.COMPLETED || event.isPast
    val isFull =
        event.maxParticipants > 0 &&
            event.participantsCount + event.pendingApplicationsCount >= event.maxParticipants &&
            !event.isRegistered
    val registrationEnabled = !isCompleted && !isCancelled && !isHidden
    val registrationLabel =
        when {
            isCancelled -> stringResource(R.string.event_status_cancelled)
            isCompleted -> stringResource(R.string.event_past)
            event.isRegistered -> stringResource(R.string.event_unregister_short)
            isPending -> stringResource(R.string.event_application_withdraw)
            isRejected -> stringResource(R.string.event_application_status_rejected)
            isFull -> stringResource(R.string.event_capacity_full)
            else -> stringResource(R.string.event_register_short)
        }
    val audienceLine =
        buildList {
            add(stringResource(R.string.event_participants_count, event.participantsCount))
            if (event.pendingApplicationsCount > 0) {
                add("${stringResource(R.string.event_pending_applications_label)}: ${event.pendingApplicationsCount}")
            }
        }.joinToString(" · ")

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier =
                Modifier.padding(
                    horizontal = YasnoSpacing.space16,
                    vertical = YasnoSpacing.space12,
                ),
        ) {
            SocialAuthorRow(
                primaryTitle = sourceName.ifBlank { event.snoName.ifBlank { event.organizerName } },
                secondaryTitle =
                    event.organizerName.takeIf {
                        it.isNotBlank() && it != sourceName && it != event.snoName
                    } ?: stringResource(R.string.nav_events),
                timestamp = event.date,
                avatarSeed = sourceName.ifBlank { event.title },
                onPrimaryClick = null,
            )
        }

        EventHeroCard(
            event = event,
            onClick = { onClick?.invoke() },
            contentPadding = PaddingValues(horizontal = YasnoSpacing.space16),
            footer = {
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal = YasnoSpacing.space16,
                                vertical = YasnoSpacing.space8,
                            ),
                    verticalArrangement = Arrangement.spacedBy(YasnoSpacing.space8),
                ) {
                    Text(
                        text = audienceLine,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(YasnoSpacing.space8),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(
                            onClick = { onClick?.invoke() },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(stringResource(R.string.event_open_details))
                        }
                        TextButton(
                            onClick = { onToggleRegistration?.invoke(event) },
                            enabled =
                                registrationEnabled &&
                                    !isRejected &&
                                    (!isFull || event.isRegistered || isPending),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(registrationLabel)
                        }
                    }
                }
            },
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    }
}

/**
 * Мини-карточка прикреплённого к посту мероприятия.
 *
 * Один и тот же визуальный язык, что и у [FeedEventCard] / `EventHeroCard`:
 * `clip + background(surface) + border(outlineVariant)`. Слева — квадратная
 * [EventThumbnail] (фото или категорийный градиент с иконкой Event), справа —
 * лейбл «Прикреплено мероприятие», title и meta-строка (дата · время · формат).
 */
@Composable
fun AttachedEventBlock(
    event: Event,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val clickableModifier =
        if (onClick != null) {
            modifier.clickable(role = Role.Button, onClick = onClick)
        } else {
            modifier
        }
    val cornerShape = RoundedCornerShape(YasnoRadius.radius12)
    val metaLine =
        buildList {
            add("${event.date} · ${event.time}")
            add(if (event.isOnline) stringResource(R.string.event_format_online) else event.location)
        }.filter { it.isNotBlank() }.joinToString(" · ")

    Row(
        modifier =
            clickableModifier
                .fillMaxWidth()
                .clip(cornerShape)
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, cornerShape)
                .padding(YasnoSpacing.space10),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EventThumbnail(event = event, size = 56.dp)
        Spacer(modifier = Modifier.width(YasnoSpacing.space12))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.post_attached_event),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = event.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (metaLine.isNotBlank()) {
                Text(
                    text = metaLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun PostMediaGrid(
    media: List<PostMedia>,
    modifier: Modifier = Modifier,
    onMediaClick: ((index: Int) -> Unit)? = null,
) {
    val sorted = remember(media) { media.sortedBy { it.sortOrder } }
    val visible = sorted.take(4)
    val rows =
        when (visible.size) {
            1 -> listOf(visible)
            2 -> listOf(visible)
            3 -> listOf(listOf(visible[0]), visible.drop(1))
            else -> visible.chunked(2)
        }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(YasnoSpacing.space6),
    ) {
        rows.forEach { rowMedia ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(YasnoSpacing.space6),
            ) {
                rowMedia.forEach { item ->
                    val index = sorted.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
                    Box(
                        modifier =
                            Modifier
                                .weight(1f)
                                .aspectRatio(if (visible.size == 1) 1.45f else 1f)
                                .clip(RoundedCornerShape(YasnoRadius.radius10))
                                .clickable(
                                    enabled = onMediaClick != null,
                                    role = Role.Button,
                                ) { onMediaClick?.invoke(index) },
                    ) {
                        PostMediaImage(
                            url = item.url,
                            modifier = Modifier.fillMaxSize(),
                        )
                        if (index == 3 && sorted.size > 4) {
                            Box(
                                modifier =
                                    Modifier
                                        .fillMaxSize()
                                        .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.48f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "+${sorted.size - 4}",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
                if (rowMedia.size == 1 && visible.size > 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun SocialAuthorRow(
    primaryTitle: String,
    secondaryTitle: String?,
    timestamp: String,
    avatarSeed: String,
    avatarUrl: String? = null,
    avatarIsSno: Boolean = false,
    onPrimaryClick: (() -> Unit)?,
    onSecondaryClick: (() -> Unit)? = null,
    onMessageClick: (() -> Unit)? = null,
    onDeleteClick: (() -> Unit)? = null,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    Row(
        modifier =
            Modifier
                .fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                Modifier.clickable(enabled = onPrimaryClick != null, role = Role.Button) {
                    onPrimaryClick?.invoke()
                },
        ) {
            SocialAvatar(seed = avatarSeed, avatarUrl = avatarUrl, isSno = avatarIsSno)
        }
        Spacer(modifier = Modifier.width(YasnoSpacing.space10))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = primaryTitle.ifBlank { secondaryTitle.orEmpty() },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier =
                    Modifier.clickable(enabled = onPrimaryClick != null, role = Role.Button) {
                        onPrimaryClick?.invoke()
                    },
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                secondaryTitle?.takeIf { it.isNotBlank() }?.let { title ->
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier =
                            Modifier.clickable(enabled = onSecondaryClick != null, role = Role.Button) {
                                onSecondaryClick?.invoke()
                            },
                    )
                    Text(
                        text = " · ",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f),
                    )
                }
                Text(
                    text = timestamp,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (onMessageClick != null) {
            IconButton(onClick = onMessageClick) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Chat,
                    contentDescription = stringResource(R.string.profile_public_message),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
        if (onDeleteClick != null) {
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = null,
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.post_delete_title)) },
                        onClick = {
                            menuExpanded = false
                            onDeleteClick()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SocialAvatar(
    seed: String,
    avatarUrl: String? = null,
    isSno: Boolean = false,
) {
    if (isSno) {
        YasnoSnoAvatar(seed = seed, avatarUrl = avatarUrl, size = 42.dp)
    } else {
        YasnoAvatar(seed = seed, avatarUrl = avatarUrl, size = 42.dp)
    }
}

@Composable
private fun AvatarFallback(seed: String) {
    val initials =
        seed
            .split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercaseChar().toString() }
            .ifBlank { "Я" }
    Text(
        text = initials,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onPrimary,
        fontWeight = FontWeight.Bold,
    )
}

@Composable
private fun SocialActionRow(
    isLiked: Boolean,
    likesCount: Int,
    commentsCount: Int,
    repostsCount: Int,
    canComment: Boolean,
    canRepost: Boolean,
    onLikeClick: () -> Unit,
    onCommentClick: () -> Unit,
    onShareClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(YasnoSpacing.space6),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SocialActionButton(
            icon = if (isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
            label = stringResource(if (isLiked) R.string.post_liked else R.string.post_like),
            count = likesCount,
            selected = isLiked,
            modifier = Modifier.weight(1f),
            onClick = onLikeClick,
        )
        SocialActionButton(
            icon = Icons.Default.ChatBubbleOutline,
            label = stringResource(R.string.post_comment),
            count = commentsCount,
            enabled = canComment,
            modifier = Modifier.weight(1f),
            onClick = onCommentClick,
        )
        SocialActionButton(
            icon = Icons.Default.Share,
            label = stringResource(R.string.post_share),
            count = repostsCount,
            enabled = canRepost,
            modifier = Modifier.weight(1f),
            onClick = onShareClick,
        )
    }
}

@Composable
private fun SocialActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    count: Int,
    selected: Boolean = false,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = YasnoSpacing.space8, vertical = YasnoSpacing.space6),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                modifier = Modifier.size(18.dp),
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.width(YasnoSpacing.space6))
            Text(
                text = if (count > 0) "$label $count" else label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun RepostedPostBlock(
    repost: RepostedPostPreview,
    onMediaClick: ((Int) -> Unit)?,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(YasnoRadius.radius10))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                .padding(YasnoSpacing.space12),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Repeat, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.width(YasnoSpacing.space8))
            Text(
                text = stringResource(R.string.post_repost_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.height(YasnoSpacing.space8))
        val repostTitle = repost.snoName ?: repost.authorName
        val repostAvatarUrl =
            if (!repost.snoName.isNullOrBlank()) {
                repost.snoProfileImageUrl.takeUnlessBlank() ?: repost.authorProfileImageUrl.takeUnlessBlank()
            } else {
                repost.authorProfileImageUrl.takeUnlessBlank()
            }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!repost.snoName.isNullOrBlank()) {
                YasnoSnoAvatar(seed = repostTitle, avatarUrl = repostAvatarUrl, size = 28.dp)
            } else {
                YasnoAvatar(seed = repostTitle, avatarUrl = repostAvatarUrl, size = 28.dp)
            }
            Spacer(modifier = Modifier.width(YasnoSpacing.space8))
            Text(
                text = repostTitle,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (repost.body.isNotBlank()) {
            Spacer(modifier = Modifier.height(YasnoSpacing.space6))
            Text(
                text = repost.body,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (repost.media.isNotEmpty()) {
            Spacer(modifier = Modifier.height(YasnoSpacing.space8))
            PostMediaGrid(media = repost.media, onMediaClick = onMediaClick)
        }
        repost.attachedEvent?.let {
            Spacer(modifier = Modifier.height(YasnoSpacing.space8))
            AttachedEventBlock(event = it)
        }
    }
}

private fun String?.takeUnlessBlank(): String? = this?.takeIf { it.isNotBlank() }

@Composable
private fun PostMediaImage(
    url: String,
    modifier: Modifier = Modifier,
) {
    if (url.isBlank()) {
        Timber.w("PostMediaImage: blank url")
        Column(
            modifier =
                modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(YasnoSpacing.space12),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = Icons.Default.ImageNotSupported,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(YasnoSpacing.space6))
            Text(
                text = stringResource(R.string.post_media_error),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        return
    }

    SubcomposeAsyncImage(
        model = url,
        contentDescription = stringResource(R.string.post_media_preview),
        modifier = modifier,
        contentScale = ContentScale.Crop,
        onError = { state ->
            Timber.w(
                state.result.throwable,
                "PostMediaImage: failed url=%s",
                url,
            )
        },
        loading = {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceVariant),
            )
        },
        error = {
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(YasnoSpacing.space12),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.ImageNotSupported,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(YasnoSpacing.space6))
                Text(
                    text = stringResource(R.string.post_media_error),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        success = { SubcomposeAsyncImageContent() },
    )
}

private fun String.toSocialTimestamp(): String =
    runCatching {
        Instant.parse(this)
            .atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm", Locale("ru")))
    }.getOrDefault(this)
