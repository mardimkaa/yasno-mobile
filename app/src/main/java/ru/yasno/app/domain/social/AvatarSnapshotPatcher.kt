package ru.yasno.app.domain.social

fun SocialPost.withUserAvatarSnapshot(
    userId: String,
    avatarUrl: String?,
): SocialPost =
    copy(
        authorProfileImageUrl = if (authorUserId == userId) avatarUrl.asAvatarSnapshotUrl() else authorProfileImageUrl,
        commentsPreview =
            commentsPreview.map { comment ->
                if (comment.authorUserId == userId) {
                    comment.copy(authorProfileImageUrl = avatarUrl.asAvatarSnapshotUrl())
                } else {
                    comment
                }
            },
        repostOf = repostOf?.withUserAvatarSnapshot(userId, avatarUrl),
    )

fun SocialPost.withSnoAvatarSnapshot(
    snoId: String,
    avatarUrl: String?,
): SocialPost =
    copy(
        snoProfileImageUrl = if (this.snoId == snoId) avatarUrl.asAvatarSnapshotUrl() else snoProfileImageUrl,
        repostOf = repostOf?.withSnoAvatarSnapshot(snoId, avatarUrl),
    )

fun FeedItem.withUserAvatarSnapshot(
    userId: String,
    avatarUrl: String?,
): FeedItem = copy(post = post?.withUserAvatarSnapshot(userId, avatarUrl))

fun FeedItem.withSnoAvatarSnapshot(
    snoId: String,
    avatarUrl: String?,
): FeedItem = copy(post = post?.withSnoAvatarSnapshot(snoId, avatarUrl))

fun WallItem.withUserAvatarSnapshot(
    userId: String,
    avatarUrl: String?,
): WallItem = copy(post = post?.withUserAvatarSnapshot(userId, avatarUrl))

fun WallItem.withSnoAvatarSnapshot(
    snoId: String,
    avatarUrl: String?,
): WallItem = copy(post = post?.withSnoAvatarSnapshot(snoId, avatarUrl))

private fun RepostedPostPreview.withUserAvatarSnapshot(
    userId: String,
    avatarUrl: String?,
): RepostedPostPreview =
    copy(
        authorProfileImageUrl = if (authorUserId == userId) avatarUrl.asAvatarSnapshotUrl() else authorProfileImageUrl,
    )

private fun RepostedPostPreview.withSnoAvatarSnapshot(
    snoId: String,
    avatarUrl: String?,
): RepostedPostPreview =
    copy(
        snoProfileImageUrl = if (this.snoId == snoId) avatarUrl.asAvatarSnapshotUrl() else snoProfileImageUrl,
    )

private fun String?.asAvatarSnapshotUrl(): String? = this?.takeIf { it.isNotBlank() }
