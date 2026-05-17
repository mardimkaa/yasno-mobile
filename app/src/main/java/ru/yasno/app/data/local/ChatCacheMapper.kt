package ru.yasno.app.data.local

import ru.yasno.app.data.remote.ServerAssetUrlResolver
import ru.yasno.app.domain.chat.ChatAttachment
import ru.yasno.app.domain.chat.ChatMessage
import ru.yasno.app.domain.chat.ChatReadState
import ru.yasno.app.domain.chat.ChatSummary

private val chatCacheAssetUrlResolver = ServerAssetUrlResolver()

fun ChatSummary.toEntity(userId: String): ChatSummaryEntity =
    ChatSummaryEntity(
        userId = userId,
        id = id,
        chatType = chatType,
        snoId = snoId,
        snoName = snoName,
        title = title,
        peerUserId = peerUserId,
        peerName = peerName,
        peerAvatarUrl = peerAvatarUrl?.takeIf { it.isNotBlank() }?.let(chatCacheAssetUrlResolver::toPortableUploadReference),
        lastMessagePreview = lastMessagePreview,
        lastMessageAt = lastMessageAt,
        unreadCount = unreadCount,
        lastReadAt = lastReadAt,
        participantsCount = participantsCount,
        canRead = canRead,
        canWrite = canWrite,
    )

fun ChatSummaryEntity.toModel(): ChatSummary =
    ChatSummary(
        id = id,
        chatType = chatType,
        snoId = snoId,
        snoName = snoName,
        title = title,
        peerUserId = peerUserId,
        peerName = peerName,
        peerAvatarUrl = chatCacheAssetUrlResolver.toDisplayUrl(peerAvatarUrl).takeIf { it.isNotBlank() },
        lastMessagePreview = lastMessagePreview,
        lastMessageAt = lastMessageAt,
        unreadCount = unreadCount,
        lastReadAt = lastReadAt,
        participantsCount = participantsCount,
        canRead = canRead,
        canWrite = canWrite,
    )

fun ChatMessage.toEntity(userId: String): ChatMessageEntity =
    ChatMessageEntity(
        userId = userId,
        id = id,
        chatId = chatId,
        authorUserId = authorUserId,
        authorName = authorName,
        body = body,
        version = version,
        createdAt = createdAt,
        updatedAt = updatedAt,
        visibility = visibility,
        deletedAt = deletedAt,
        canEdit = canEdit,
        canDelete = canDelete,
        canReport = canReport,
        readByCount = readByCount,
        isMine = isMine,
    )

fun ChatMessageEntity.toModel(attachments: List<ChatAttachment> = emptyList()): ChatMessage =
    ChatMessage(
        id = id,
        chatId = chatId,
        authorUserId = authorUserId,
        authorName = authorName,
        body = body,
        attachments = attachments,
        version = version,
        createdAt = createdAt,
        updatedAt = updatedAt,
        visibility = visibility,
        deletedAt = deletedAt,
        canEdit = canEdit,
        canDelete = canDelete,
        canReport = canReport,
        readByCount = readByCount,
        isMine = isMine,
    )

fun ChatAttachment.toEntity(
    userId: String,
    messageId: String,
): ChatAttachmentEntity =
    ChatAttachmentEntity(
        userId = userId,
        id = id,
        messageId = messageId,
        url = url.takeIf { it.isNotBlank() }?.let(chatCacheAssetUrlResolver::toPortableUploadReference).orEmpty(),
        mimeType = mimeType,
        width = width,
        height = height,
        sortOrder = sortOrder,
    )

fun ChatAttachmentEntity.toModel(): ChatAttachment =
    ChatAttachment(
        id = id,
        url = chatCacheAssetUrlResolver.toDisplayUrl(url),
        mimeType = mimeType,
        width = width,
        height = height,
        sortOrder = sortOrder,
    )

fun ChatReadState.toEntity(cacheUserId: String): ChatReadStateEntity =
    ChatReadStateEntity(
        userId = cacheUserId,
        chatId = chatId,
        serverUserId = userId,
        lastReadMessageId = lastReadMessageId,
        lastReadAt = lastReadAt,
    )

fun ChatReadStateEntity.toModel(): ChatReadState =
    ChatReadState(
        chatId = chatId,
        userId = serverUserId,
        lastReadMessageId = lastReadMessageId,
        lastReadAt = lastReadAt,
    )
