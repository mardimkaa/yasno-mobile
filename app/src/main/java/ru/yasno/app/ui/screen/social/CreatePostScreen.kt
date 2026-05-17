package ru.yasno.app.ui.screen.social

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import ru.yasno.app.R
import ru.yasno.app.domain.events.Event
import ru.yasno.app.domain.social.MAX_POST_MEDIA_ITEMS
import ru.yasno.app.ui.components.AttachedEventBlock
import ru.yasno.app.ui.components.rememberBringIntoViewOnFocusModifier
import ru.yasno.app.ui.components.yasnoCardShape
import ru.yasno.app.ui.components.yasnoSurfaceCardColors
import ru.yasno.app.ui.theme.YasnoRadius
import ru.yasno.app.ui.theme.YasnoSpacing
import timber.log.Timber

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreatePostScreen(
    onBackClick: () -> Unit,
    onCreated: (postId: String, message: String) -> Unit,
    viewModel: CreatePostViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val successMessage = stringResource(R.string.create_post_success)
    var showEventPicker by remember { mutableStateOf(false) }
    val imagePickerLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickMultipleVisualMedia(MAX_POST_MEDIA_ITEMS),
            onResult = { uris ->
                viewModel.onMediaSelected(uris.map { it.toString() })
            },
        )
    val hasFailedMedia = uiState.media.any { it.error != null }
    val screenError = uiState.error?.resolve()

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is CreatePostNavEvent.Created -> onCreated(event.postId, successMessage)
            }
        }
    }

    if (showEventPicker) {
        EventPickerDialog(
            events = uiState.availableEvents,
            isLoading = uiState.isEventsLoading,
            error = uiState.eventsError?.resolve(),
            onRetry = viewModel::onRetryEvents,
            onSelect = { event ->
                viewModel.onSelectAttachedEvent(event)
                showEventPicker = false
            },
            onDismiss = { showEventPicker = false },
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.create_post_title)) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.nav_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                windowInsets = WindowInsets(0, 0, 0, 0),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { innerPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = YasnoSpacing.space20),
        ) {
            Spacer(modifier = Modifier.height(YasnoSpacing.space12))
            OutlinedTextField(
                value = uiState.body,
                onValueChange = viewModel::onBodyChange,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .then(rememberBringIntoViewOnFocusModifier()),
                placeholder = { Text(stringResource(R.string.create_post_body_hint)) },
                minLines = 4,
                maxLines = 8,
                keyboardOptions =
                    KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Default,
                    ),
                shape = RoundedCornerShape(YasnoRadius.radius12),
            )

            Spacer(modifier = Modifier.height(YasnoSpacing.space12))

            OutlinedButton(
                onClick = {
                    imagePickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                    )
                },
                enabled =
                    uiState.media.size < MAX_POST_MEDIA_ITEMS &&
                        !uiState.isPublishing &&
                        !uiState.hasUploadingMedia,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(YasnoRadius.radius12),
            ) {
                Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.size(YasnoSpacing.space8))
                Text(stringResource(R.string.create_post_add_media))
            }

            if (uiState.media.isNotEmpty()) {
                Spacer(modifier = Modifier.height(YasnoSpacing.space12))
                Column(verticalArrangement = Arrangement.spacedBy(YasnoSpacing.space10)) {
                    uiState.media.forEach { media ->
                        CreatePostMediaPreview(
                            media = media,
                            onRetry = { viewModel.onRetryMedia(media.id) },
                            onRemove = { viewModel.onRemoveMedia(media.id) },
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(YasnoSpacing.space12))
            AttachedEventPickerSection(
                selectedEvent = uiState.selectedAttachedEvent,
                availableEvents = uiState.availableEvents,
                isLoading = uiState.isEventsLoading,
                error = uiState.eventsError?.resolve(),
                onOpenPicker = { showEventPicker = true },
                onClear = viewModel::onClearAttachedEvent,
                onRetry = viewModel::onRetryEvents,
            )

            screenError?.let { error ->
                Spacer(modifier = Modifier.height(YasnoSpacing.space10))
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Spacer(modifier = Modifier.height(YasnoSpacing.space20))

            Button(
                onClick = viewModel::onPublish,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                shape = RoundedCornerShape(YasnoRadius.radius12),
                enabled =
                    !uiState.isPublishing &&
                        !uiState.hasUploadingMedia &&
                        !hasFailedMedia &&
                        uiState.hasPublishableDraft,
            ) {
                if (uiState.isPublishing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Text(
                        text = stringResource(R.string.create_post_publish),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            Spacer(modifier = Modifier.height(YasnoSpacing.space24))
        }
    }
}

@Composable
private fun AttachedEventPickerSection(
    selectedEvent: Event?,
    availableEvents: List<Event>,
    isLoading: Boolean,
    error: String?,
    onOpenPicker: () -> Unit,
    onClear: () -> Unit,
    onRetry: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(YasnoSpacing.space8),
    ) {
        selectedEvent?.let { event ->
            AttachedEventBlock(event = event)
            TextButton(
                onClick = onClear,
                modifier = Modifier.align(Alignment.End),
            ) {
                Text(stringResource(R.string.create_post_clear_attached_event))
            }
        }

        OutlinedButton(
            onClick = onOpenPicker,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(YasnoRadius.radius12),
            enabled = !isLoading && availableEvents.isNotEmpty(),
        ) {
            Icon(Icons.Default.Event, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.size(YasnoSpacing.space8))
            Text(
                if (selectedEvent == null) {
                    stringResource(R.string.create_post_attach_event)
                } else {
                    stringResource(R.string.create_post_change_attached_event)
                },
            )
        }

        if (isLoading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Text(
                text = stringResource(R.string.create_post_events_loading),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
            )
        } else if (error != null) {
            Text(
                text = error,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
            TextButton(onClick = onRetry) {
                Text(stringResource(R.string.btn_retry))
            }
        } else if (availableEvents.isEmpty()) {
            Text(
                text = stringResource(R.string.create_post_no_events),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            )
        }
    }
}

@Composable
private fun EventPickerDialog(
    events: List<Event>,
    isLoading: Boolean,
    error: String?,
    onRetry: () -> Unit,
    onSelect: (Event) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.create_post_select_event)) },
        text = {
            when {
                isLoading -> {
                    Column(verticalArrangement = Arrangement.spacedBy(YasnoSpacing.space8)) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text(stringResource(R.string.create_post_events_loading))
                    }
                }
                error != null -> {
                    Column(verticalArrangement = Arrangement.spacedBy(YasnoSpacing.space8)) {
                        Text(error, color = MaterialTheme.colorScheme.error)
                        TextButton(onClick = onRetry) {
                            Text(stringResource(R.string.btn_retry))
                        }
                    }
                }
                events.isEmpty() -> Text(stringResource(R.string.create_post_no_events))
                else -> {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(YasnoSpacing.space6),
                    ) {
                        items(events, key = { it.id }) { event ->
                            EventPickerRow(
                                event = event,
                                onClick = { onSelect(event) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.notifications_delete_all_cancel))
            }
        },
    )
}

@Composable
private fun EventPickerRow(
    event: Event,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(YasnoRadius.radius10))
                .clickable(role = Role.Button, onClick = onClick)
                .padding(YasnoSpacing.space10),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Default.Event,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.size(YasnoSpacing.space10))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = event.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(R.string.home_event_datetime_separator, event.date, event.time),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (event.snoName.isNotBlank()) {
                Text(
                    text = event.snoName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun CreatePostMediaPreview(
    media: CreatePostMediaDraft,
    onRetry: () -> Unit,
    onRemove: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = yasnoCardShape(),
        colors = yasnoSurfaceCardColors(),
    ) {
        Column(modifier = Modifier.padding(YasnoSpacing.space12)) {
            Box {
                AsyncImage(
                    model = runCatching { Uri.parse(media.localUri) }.getOrNull() ?: media.localUri,
                    contentDescription = stringResource(R.string.post_media_preview),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .clip(RoundedCornerShape(YasnoRadius.radius10)),
                    contentScale = ContentScale.Crop,
                    onError = { state ->
                        Timber.w(
                            state.result.throwable,
                            "CreatePost: preview load failed localUri=%s",
                            media.localUri,
                        )
                    },
                )
                IconButton(
                    onClick = onRemove,
                    modifier = Modifier.align(Alignment.TopEnd),
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = stringResource(R.string.create_post_remove_media),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            Spacer(modifier = Modifier.height(YasnoSpacing.space8))
            when {
                media.isUploading -> {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Spacer(modifier = Modifier.height(YasnoSpacing.space6))
                    Text(
                        text = stringResource(R.string.create_post_uploading_media),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                    )
                }
                media.error != null -> {
                    val error = media.error.resolve()
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(onClick = onRetry) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(stringResource(R.string.create_post_retry_media))
                        }
                    }
                }
                else ->
                    Text(
                        text = stringResource(R.string.create_post_media_ready),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
            }
        }
    }
}

@Composable
private fun CreatePostMessage.resolve(): String =
    raw ?: if (args.isEmpty()) {
        stringResource(resId)
    } else {
        stringResource(resId, *args.toTypedArray())
    }
