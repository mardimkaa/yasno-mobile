package ru.yasno.app.ui.screen.messages

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import ru.yasno.app.R
import ru.yasno.app.domain.chat.CHAT_TYPE_DIRECT
import ru.yasno.app.domain.chat.CHAT_VISIBILITY_DELETED
import ru.yasno.app.domain.chat.CHAT_VISIBILITY_HIDDEN
import ru.yasno.app.domain.chat.ChatMessage
import ru.yasno.app.domain.chat.ChatSummary
import ru.yasno.app.ui.components.ErrorState
import ru.yasno.app.ui.components.LoadingState
import ru.yasno.app.ui.components.YasnoAvatar
import ru.yasno.app.ui.components.YasnoSecondaryButton
import ru.yasno.app.ui.components.YasnoSnoAvatar
import ru.yasno.app.ui.components.YasnoTopAppBar
import ru.yasno.app.ui.components.yasnoCardShape
import ru.yasno.app.ui.components.yasnoFilledTextFieldColors
import ru.yasno.app.ui.components.yasnoSurfaceCardColors
import ru.yasno.app.ui.theme.YasnoRadius
import ru.yasno.app.ui.theme.YasnoSpacing
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessagesScreen(
    onOpenChat: (String) -> Unit,
    onOpenSnoList: () -> Unit,
    viewModel: MessagesViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is MessagesUiEffect.OpenChat -> onOpenChat(effect.chatId)
                is MessagesUiEffect.ShowMessage -> snackbarHostState.showSnackbar(effect.message)
            }
        }
    }

    Scaffold(
        topBar = {
            YasnoTopAppBar(
                title = stringResource(R.string.messages_title),
                subtitle = "Личные и СНО-диалоги",
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { paddingValues ->
        when {
            uiState.isStartingDirectChat -> LoadingState(modifier = Modifier.padding(paddingValues))
            uiState.directChatError != null ->
                ErrorState(
                    message = uiState.directChatError.orEmpty(),
                    onRetry = viewModel::retryStartDirectChat,
                    modifier = Modifier.padding(paddingValues),
                )
            uiState.isLoading -> LoadingState(modifier = Modifier.padding(paddingValues))
            uiState.error != null ->
                ErrorState(
                    message = uiState.error.orEmpty(),
                    onRetry = viewModel::load,
                    modifier = Modifier.padding(paddingValues),
                )
            uiState.chats.isEmpty() ->
                MessagesEmptyState(
                    onOpenSnoList = onOpenSnoList,
                    modifier = Modifier.padding(paddingValues),
                )
            else ->
                Column(
                    modifier =
                        Modifier
                            .padding(paddingValues)
                            .fillMaxSize(),
                ) {
                    MessagesFilterRow(
                        activeFilter = uiState.activeFilter,
                        onFilterSelected = viewModel::setFilter,
                    )
                    if (uiState.filteredChats.isEmpty()) {
                        MessagesEmptyState(
                            onOpenSnoList = onOpenSnoList,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        MessagesList(
                            chats = uiState.filteredChats,
                            onOpenChat = onOpenChat,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MessagesFilterRow(
    activeFilter: MessagesFilter,
    onFilterSelected: (MessagesFilter) -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            FilterChip(
                selected = activeFilter == MessagesFilter.ALL,
                onClick = { onFilterSelected(MessagesFilter.ALL) },
                label = { Text(stringResource(R.string.messages_filter_all)) },
            )
        }
        item {
            FilterChip(
                selected = activeFilter == MessagesFilter.PERSONAL,
                onClick = { onFilterSelected(MessagesFilter.PERSONAL) },
                label = { Text(stringResource(R.string.messages_filter_personal)) },
            )
        }
        item {
            FilterChip(
                selected = activeFilter == MessagesFilter.SNO,
                onClick = { onFilterSelected(MessagesFilter.SNO) },
                label = { Text(stringResource(R.string.messages_filter_sno)) },
            )
        }
    }
}

@Composable
private fun MessagesEmptyState(
    onOpenSnoList: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier =
                Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(YasnoRadius.radius16))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Default.Groups,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.messages_empty_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.messages_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.68f),
        )
        Spacer(modifier = Modifier.height(18.dp))
        YasnoSecondaryButton(
            text = stringResource(R.string.messages_find_sno),
            onClick = onOpenSnoList,
        )
    }
}

@Composable
private fun MessagesList(
    chats: List<ChatSummary>,
    onOpenChat: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = YasnoSpacing.space20, vertical = YasnoSpacing.space8),
        verticalArrangement = Arrangement.spacedBy(YasnoSpacing.space10),
    ) {
        items(chats, key = { it.id }) { chat ->
            ChatSummaryRow(chat = chat, onClick = { onOpenChat(chat.id) })
        }
    }
}

@Composable
private fun ChatSummaryRow(
    chat: ChatSummary,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = yasnoCardShape(),
        colors = yasnoSurfaceCardColors(),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Row(
            modifier = Modifier.padding(YasnoSpacing.space12),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ChatSummaryAvatar(chat = chat, size = 44.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = chat.title.ifBlank { chat.peerName ?: chat.snoName.orEmpty() },
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = chat.lastMessagePreview.ifBlank { stringResource(R.string.messages_empty_preview) },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                if (chat.lastMessageAt.isNotBlank()) {
                    Text(
                        text = chat.lastMessageAt.toChatTime(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.56f),
                    )
                }
                if (chat.unreadCount > 0) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Box(
                        modifier =
                            Modifier
                                .size(24.dp)
                                .background(MaterialTheme.colorScheme.primary, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = chat.unreadCount.coerceAtMost(99).toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    onBackClick: () -> Unit,
    onMessagesChanged: () -> Unit = {},
    viewModel: ChatViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var editingMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var editDraft by remember { mutableStateOf("") }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is ChatUiEffect.ShowMessage -> snackbarHostState.showSnackbar(effect.message)
            }
        }
    }

    LaunchedEffect(uiState.messages.lastOrNull()?.id, uiState.isReadOnly) {
        onMessagesChanged()
    }

    editingMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { editingMessage = null },
            title = { Text(stringResource(R.string.chat_edit_title)) },
            text = {
                TextField(
                    value = editDraft,
                    onValueChange = { editDraft = it },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(YasnoRadius.radius16),
                    colors = yasnoFilledTextFieldColors(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.updateMessage(message.id, editDraft, message.version)
                        editingMessage = null
                    },
                    enabled = editDraft.isNotBlank(),
                ) {
                    Text(stringResource(R.string.chat_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { editingMessage = null }) {
                    Text(stringResource(R.string.chat_cancel))
                }
            },
        )
    }

    Scaffold(
        topBar = {
            YasnoTopAppBar(
                title = uiState.chatSummary?.title ?: stringResource(R.string.chat_title),
                subtitle = if (uiState.isRealtimeConnected) "Подключено" else stringResource(R.string.chat_reconnecting),
                onBackClick = onBackClick,
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { paddingValues ->
        when {
            uiState.isLoading -> LoadingState(modifier = Modifier.padding(paddingValues))
            uiState.error != null ->
                ErrorState(
                    message = uiState.error.orEmpty(),
                    onRetry = viewModel::loadInitial,
                    modifier = Modifier.padding(paddingValues),
                )
            else ->
                ChatContent(
                    uiState = uiState,
                    onLoadMore = viewModel::loadMore,
                    onDraftChange = viewModel::onDraftChange,
                    onAddImages = viewModel::onAddImages,
                    onRemoveImage = viewModel::onRemoveImage,
                    onSend = viewModel::send,
                    onEditMessage = { message ->
                        editingMessage = message
                        editDraft = message.body
                    },
                    onDeleteMessage = viewModel::deleteMessage,
                    onReportMessage = viewModel::reportMessage,
                    modifier = Modifier.padding(paddingValues),
                )
        }
    }
}

@Composable
private fun ChatContent(
    uiState: ChatUiState,
    onLoadMore: () -> Unit,
    onDraftChange: (String) -> Unit,
    onAddImages: (List<String>) -> Unit,
    onRemoveImage: (String) -> Unit,
    onSend: () -> Unit,
    onEditMessage: (ChatMessage) -> Unit,
    onDeleteMessage: (ChatMessage) -> Unit,
    onReportMessage: (ChatMessage) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .imePadding(),
    ) {
        LazyColumn(
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (uiState.hasMore || uiState.isLoadingMore || uiState.paginationError != null) {
                item(key = "load_more") {
                    ChatHistoryLoader(
                        isLoading = uiState.isLoadingMore,
                        error = uiState.paginationError,
                        onLoadMore = onLoadMore,
                    )
                }
            }

            if (uiState.messages.isEmpty()) {
                item(key = "empty") {
                    Text(
                        text = stringResource(R.string.chat_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.62f),
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                    )
                }
            }

            items(uiState.messages, key = { it.id }) { message ->
                ChatMessageBubble(
                    message = message,
                    onEditMessage = onEditMessage,
                    onDeleteMessage = onDeleteMessage,
                    onReportMessage = onReportMessage,
                )
            }
        }

        if (uiState.accessMessage != null || !uiState.isRealtimeConnected) {
            ChatStatusBanner(
                text =
                    uiState.accessMessage
                        ?: stringResource(R.string.chat_reconnecting),
                isError = uiState.isReadOnly,
            )
        }

        ChatComposer(
            draft = uiState.draft,
            pendingImageUris = uiState.pendingImageUris,
            isSending = uiState.isSending,
            isReadOnly = uiState.isReadOnly,
            onDraftChange = onDraftChange,
            onAddImages = onAddImages,
            onRemoveImage = onRemoveImage,
            onSend = onSend,
        )
    }
}

@Composable
private fun ChatStatusBanner(
    text: String,
    isError: Boolean,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(
                    if (isError) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                )
                .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Default.Sync,
            contentDescription = null,
            tint = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ChatHistoryLoader(
    isLoading: Boolean,
    error: String?,
    onLoadMore: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isLoading) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
        } else {
            TextButton(onClick = onLoadMore) {
                Text(
                    stringResource(
                        if (error == null) R.string.chat_show_history else R.string.chat_retry_history,
                    ),
                )
            }
        }
    }
}

@Composable
private fun ChatMessageBubble(
    message: ChatMessage,
    onEditMessage: (ChatMessage) -> Unit,
    onDeleteMessage: (ChatMessage) -> Unit,
    onReportMessage: (ChatMessage) -> Unit,
) {
    val isDeleted = message.visibility == CHAT_VISIBILITY_DELETED || message.deletedAt.isNotBlank()
    val isHidden = message.visibility == CHAT_VISIBILITY_HIDDEN

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.isMine) Arrangement.End else Arrangement.Start,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth(0.82f)
                    .clip(
                        RoundedCornerShape(
                            topStart = 14.dp,
                            topEnd = 14.dp,
                            bottomStart = if (message.isMine) 14.dp else 4.dp,
                            bottomEnd = if (message.isMine) 4.dp else 14.dp,
                        ),
                    )
                    .background(
                        if (message.isMine) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f)) {
                    if (!message.isMine && message.authorName.isNotBlank()) {
                        Text(
                            text = message.authorName,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                    }
                    ChatMessageBody(
                        message = message,
                        isDeleted = isDeleted,
                        isHidden = isHidden,
                    )
                }
                ChatMessageMenu(
                    message = message,
                    enabled = !isDeleted && !isHidden,
                    onEditMessage = onEditMessage,
                    onDeleteMessage = onDeleteMessage,
                    onReportMessage = onReportMessage,
                )
            }
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text =
                    buildString {
                        append(message.createdAt.toChatTime())
                        if (message.updatedAt.isNotBlank() && message.updatedAt != message.createdAt && !isDeleted) {
                            append(" · ")
                            append(stringResource(R.string.chat_edited))
                        }
                        if (message.readByCount > 0 && message.isMine) {
                            append(" · ")
                            append(message.readByCount)
                        }
                    },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.58f),
                modifier = Modifier.align(Alignment.End),
            )
        }
    }
}

@Composable
private fun ChatMessageBody(
    message: ChatMessage,
    isDeleted: Boolean,
    isHidden: Boolean,
) {
    val textColor =
        if (message.isMine) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        }
    when {
        isDeleted ->
            Text(
                text = stringResource(R.string.chat_message_deleted),
                style = MaterialTheme.typography.bodyMedium,
                color = textColor.copy(alpha = 0.68f),
            )
        isHidden ->
            Text(
                text = stringResource(R.string.chat_message_hidden),
                style = MaterialTheme.typography.bodyMedium,
                color = textColor.copy(alpha = 0.68f),
            )
        else -> {
            if (message.attachments.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(message.attachments, key = { it.id }) { attachment ->
                        AsyncImage(
                            model = attachment.url,
                            contentDescription = stringResource(R.string.chat_image_preview),
                            contentScale = ContentScale.Crop,
                            modifier =
                                Modifier
                                    .size(128.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                        )
                    }
                }
                if (message.body.isNotBlank()) Spacer(modifier = Modifier.height(6.dp))
            }
            if (message.body.isNotBlank()) {
                Text(
                    text = message.body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = textColor,
                )
            } else if (message.attachments.isEmpty()) {
                Text(
                    text = stringResource(R.string.messages_empty_preview),
                    style = MaterialTheme.typography.bodyMedium,
                    color = textColor.copy(alpha = 0.68f),
                )
            }
        }
    }
}

@Composable
private fun ChatMessageMenu(
    message: ChatMessage,
    enabled: Boolean,
    onEditMessage: (ChatMessage) -> Unit,
    onDeleteMessage: (ChatMessage) -> Unit,
    onReportMessage: (ChatMessage) -> Unit,
) {
    if (!enabled || (!message.canEdit && !message.canDelete && !message.canReport)) return

    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier.size(32.dp),
        ) {
            Icon(
                imageVector = Icons.Default.MoreVert,
                contentDescription = stringResource(R.string.chat_message_menu),
                modifier = Modifier.size(18.dp),
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            if (message.canEdit) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.chat_edit)) },
                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                    onClick = {
                        expanded = false
                        onEditMessage(message)
                    },
                )
            }
            if (message.canDelete) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.chat_delete)) },
                    leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                    onClick = {
                        expanded = false
                        onDeleteMessage(message)
                    },
                )
            }
            if (message.canReport) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.chat_report)) },
                    leadingIcon = { Icon(Icons.Default.Flag, contentDescription = null) },
                    onClick = {
                        expanded = false
                        onReportMessage(message)
                    },
                )
            }
        }
    }
}

@Composable
private fun ChatSummaryAvatar(
    chat: ChatSummary,
    size: androidx.compose.ui.unit.Dp,
) {
    if (chat.chatType == CHAT_TYPE_DIRECT) {
        YasnoAvatar(
            seed = chat.peerName ?: chat.title.ifBlank { chat.snoName.orEmpty() },
            avatarUrl = chat.peerAvatarUrl,
            size = size,
            contentDescription = null,
            cacheKey = chat.peerUserId ?: chat.id,
        )
    } else {
        YasnoSnoAvatar(
            seed = chat.snoName ?: chat.title,
            avatarUrl = null,
            size = size,
            contentDescription = null,
            cacheKey = chat.snoId ?: chat.id,
        )
    }
}

@Composable
private fun ChatComposer(
    draft: String,
    pendingImageUris: List<String>,
    isSending: Boolean,
    isReadOnly: Boolean,
    onDraftChange: (String) -> Unit,
    onAddImages: (List<String>) -> Unit,
    onRemoveImage: (String) -> Unit,
    onSend: () -> Unit,
) {
    val imagePicker =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.GetMultipleContents(),
        ) { uris ->
            onAddImages(uris.map { it.toString() })
        }

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        if (isReadOnly) {
            Text(
                text = stringResource(R.string.chat_read_only),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f),
                modifier = Modifier.fillMaxWidth(),
            )
            return
        }

        if (pendingImageUris.isNotEmpty()) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
            ) {
                items(pendingImageUris, key = { it }) { uri ->
                    Box {
                        AsyncImage(
                            model = uri,
                            contentDescription = stringResource(R.string.chat_image_preview),
                            contentScale = ContentScale.Crop,
                            modifier =
                                Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                        )
                        IconButton(
                            onClick = { onRemoveImage(uri) },
                            modifier =
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .size(24.dp)
                                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp)),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.chat_remove_image),
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = { imagePicker.launch("image/*") },
                enabled = !isSending && pendingImageUris.size < 5,
                modifier =
                    Modifier
                        .size(48.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape),
            ) {
                Icon(
                    Icons.Default.AddPhotoAlternate,
                    contentDescription = stringResource(R.string.chat_attach_image),
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            TextField(
                value = draft,
                onValueChange = onDraftChange,
                modifier = Modifier.weight(1f),
                placeholder = { Text(stringResource(R.string.chat_message_hint)) },
                enabled = !isSending,
                maxLines = 4,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions =
                    KeyboardActions(
                        onSend = {
                            if (draft.isNotBlank() || pendingImageUris.isNotEmpty()) onSend()
                        },
                    ),
                shape = RoundedCornerShape(YasnoRadius.radius20),
                colors = yasnoFilledTextFieldColors(),
            )
            Spacer(modifier = Modifier.width(8.dp))
            IconButton(
                onClick = onSend,
                enabled = (draft.isNotBlank() || pendingImageUris.isNotEmpty()) && !isSending,
            ) {
                if (isSending) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = stringResource(R.string.chat_send))
                }
            }
        }
    }
}

private fun String.toChatTime(): String =
    runCatching {
        Instant.parse(this)
            .atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("HH:mm", Locale("ru")))
    }.getOrDefault(this)
