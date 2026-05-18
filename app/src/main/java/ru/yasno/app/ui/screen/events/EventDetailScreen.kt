package ru.yasno.app.ui.screen.events

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import ru.yasno.app.R
import ru.yasno.app.domain.events.ApplicationStatus
import ru.yasno.app.domain.events.ApprovalStatus
import ru.yasno.app.domain.events.Event
import ru.yasno.app.domain.events.EventApplication
import ru.yasno.app.domain.events.EventFormat
import ru.yasno.app.domain.events.EventResponsible
import ru.yasno.app.domain.events.EventStatus
import ru.yasno.app.domain.events.RegistrationFieldConfig
import ru.yasno.app.domain.events.RegistrationFieldKey
import ru.yasno.app.domain.events.RegistrationStatus
import ru.yasno.app.domain.sno.Sno
import ru.yasno.app.domain.sno.SnoMembershipRosterEntry
import ru.yasno.app.domain.social.ActivityEntry
import ru.yasno.app.domain.university.University
import ru.yasno.app.ui.components.ActivityTimelineSection
import ru.yasno.app.ui.components.EmptyState
import ru.yasno.app.ui.components.ErrorState
import ru.yasno.app.ui.components.EventStatusBadge
import ru.yasno.app.ui.components.LoadingState
import ru.yasno.app.ui.components.UniversityDropdown
import ru.yasno.app.ui.components.YasnoAvatar
import ru.yasno.app.ui.components.eventCategoryLabel
import ru.yasno.app.ui.components.eventStatusLabel
import ru.yasno.app.ui.theme.YasnoConferenceEnd
import ru.yasno.app.ui.theme.YasnoDanger
import ru.yasno.app.ui.theme.YasnoGreen
import ru.yasno.app.ui.theme.YasnoInfo
import ru.yasno.app.ui.theme.YasnoPurple
import ru.yasno.app.ui.theme.YasnoWarning
import timber.log.Timber
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

@Composable
fun EventDetailScreen(
    onBackClick: () -> Unit,
    onEditClick: ((String) -> Unit)? = null,
    onTagClick: ((String) -> Unit)? = null,
    onSnoClick: ((String) -> Unit)? = null,
    onUserClick: ((String) -> Unit)? = null,
    onActivityHistoryClick: ((String, String) -> Unit)? = null,
    onDeleted: (String) -> Unit = {},
    viewModel: EventDetailViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var showDeleteDialog by remember { mutableStateOf(false) }
    val exportDocumentLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument(EXCEL_MIME_TYPE),
        ) { uri ->
            uri?.let(viewModel::onExportApplications)
        }

    LaunchedEffect(Unit) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is EventDetailUiEffect.ShowMessage -> snackbarHostState.showSnackbar(effect.message)
                is EventDetailUiEffect.CloseWithMessage -> onDeleted(effect.message)
                EventDetailUiEffect.ExportApplicationsSuccess -> snackbarHostState.showSnackbar("Файл Excel сохранён")
                is EventDetailUiEffect.ExportApplicationsFailure -> snackbarHostState.showSnackbar(effect.message)
            }
        }
    }

    // Unregister confirmation dialog
    if (uiState.showUnregisterDialog) {
        AlertDialog(
            onDismissRequest = viewModel::onDismissUnregisterDialog,
            title = { Text(stringResource(R.string.event_unregister_title)) },
            text = { Text(stringResource(R.string.event_unregister_message)) },
            confirmButton = {
                TextButton(onClick = viewModel::onConfirmUnregister) {
                    Text(
                        text = stringResource(R.string.event_unregister_confirm),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::onDismissUnregisterDialog) {
                    Text(stringResource(R.string.event_unregister_dismiss))
                }
            },
        )
    }

    if (uiState.showRegistrationDialog) {
        RegistrationApplicationDialog(
            registrationFields = uiState.event?.registrationFields.orEmpty(),
            fullName = uiState.applicationFullName,
            universities = uiState.applicationUniversities,
            selectedUniversityId = uiState.applicationUniversityId,
            isLoadingUniversities = uiState.isLoadingApplicationUniversities,
            universitiesError = uiState.applicationUniversitiesError,
            groupOrCourse = uiState.applicationGroupOrCourse,
            email = uiState.applicationEmail,
            contact = uiState.applicationContact,
            comment = uiState.applicationComment,
            passportData = uiState.applicationPassportData,
            snils = uiState.applicationSnils,
            consent = uiState.applicationPersonalDataConsent,
            error = uiState.applicationFormError,
            onFullNameChange = viewModel::onApplicationFullNameChange,
            onUniversitySelected = viewModel::onApplicationUniversitySelected,
            onGroupOrCourseChange = viewModel::onApplicationGroupChange,
            onEmailChange = viewModel::onApplicationEmailChange,
            onContactChange = viewModel::onApplicationContactChange,
            onCommentChange = viewModel::onApplicationCommentChange,
            onPassportDataChange = viewModel::onApplicationPassportDataChange,
            onSnilsChange = viewModel::onApplicationSnilsChange,
            onConsentChange = viewModel::onApplicationConsentChange,
            onDismiss = viewModel::onDismissRegistrationDialog,
            onSubmit = viewModel::onSubmitRegistrationApplication,
        )
    }

    if (uiState.showInviteResponsibleDialog) {
        InviteResponsibleDialog(
            candidates = uiState.responsibleCandidates,
            isLoading = uiState.isLoadingResponsibleCandidates,
            error = uiState.responsibleCandidatesError,
            actionUserId = uiState.responsibleActionUserId,
            message = uiState.responsibleInviteMessage,
            onMessageChange = viewModel::onResponsibleInviteMessageChange,
            onInvite = viewModel::onInviteResponsible,
            onDismiss = viewModel::onDismissInviteResponsibleDialog,
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(stringResource(R.string.event_delete_title)) },
            text = { Text(stringResource(R.string.event_delete_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        viewModel.onDeleteEvent()
                    },
                ) {
                    Text(
                        text = stringResource(R.string.event_delete_confirm),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text(stringResource(R.string.event_delete_cancel))
                }
            },
        )
    }

    when {
        uiState.isLoading -> LoadingState()
        uiState.error != null && uiState.event == null ->
            ErrorState(
                message = uiState.error!!,
                onRetry = viewModel::load,
            )
        uiState.event != null ->
            EventDetailContent(
                event = uiState.event!!,
                sno = uiState.sno,
                applicationStatus = uiState.applicationStatus,
                isRegistrationLoading = uiState.isRegistrationLoading,
                applications = uiState.applications,
                isApplicationsLoading = uiState.isApplicationsLoading,
                applicationsError = uiState.applicationsError,
                applicationActionId = uiState.applicationActionId,
                isExportingApplications = uiState.isExportingApplications,
                exportedApplicationsCount = uiState.exportedApplicationsCount,
                hasReminder = uiState.hasReminder,
                canEditEvent = uiState.canEditEvent,
                canDeleteEvent = uiState.canDeleteEvent,
                canManageResponsibilities = uiState.canManageResponsibilities,
                canModerateEventVisibility = uiState.canModerateEventVisibility,
                eventVisibilityActionInProgress = uiState.eventVisibilityActionInProgress,
                isDeleteActionInProgress = uiState.isDeleteActionInProgress,
                eventConflictMessage = uiState.eventConflictMessage,
                activityEntries = uiState.activityEntries,
                isActivityLoading = uiState.isActivityLoading,
                activityError = uiState.activityError,
                snackbarHostState = snackbarHostState,
                onBackClick = onBackClick,
                onEditClick = onEditClick,
                onRegisterClick = {
                    if (uiState.applicationStatus == ApplicationStatus.APPROVED) {
                        viewModel.onShowUnregisterDialog()
                    } else if (uiState.applicationStatus == ApplicationStatus.PENDING) {
                        viewModel.onToggleRegistration()
                    } else {
                        viewModel.onShowRegistrationDialog()
                    }
                },
                onRetryApplications = viewModel::loadApplications,
                onExportApplicationsClick = {
                    exportDocumentLauncher.launch(defaultApplicationsExportFileName(uiState.event!!.id))
                },
                onApproveApplication = viewModel::onApproveApplication,
                onRejectApplication = viewModel::onRejectApplication,
                onToggleReminder = viewModel::onToggleReminder,
                onTagClick = onTagClick,
                onSnoClick = onSnoClick,
                onUserClick = onUserClick,
                onActivityHistoryClick = onActivityHistoryClick,
                onShowInviteResponsibleDialog = viewModel::onShowInviteResponsibleDialog,
                onMoveResponsible = viewModel::onMoveResponsible,
                onRefreshAfterConflict = viewModel::load,
                onRetryActivity = viewModel::loadActivity,
                onReportEvent = viewModel::onReportEvent,
                onDeleteEvent = { showDeleteDialog = true },
                onHideEventFromWall = viewModel::onHideEventFromWall,
                onRestoreEventToWall = viewModel::onRestoreEventToWall,
            )
        else ->
            EmptyState(
                message = stringResource(R.string.event_not_found),
                onRetry = viewModel::load,
            )
    }
}

@Composable
private fun RegistrationApplicationDialog(
    registrationFields: List<RegistrationFieldConfig>,
    fullName: String,
    universities: List<University>,
    selectedUniversityId: String,
    isLoadingUniversities: Boolean,
    universitiesError: String?,
    groupOrCourse: String,
    email: String,
    contact: String,
    comment: String,
    passportData: String,
    snils: String,
    consent: Boolean,
    error: String?,
    onFullNameChange: (String) -> Unit,
    onUniversitySelected: (University) -> Unit,
    onGroupOrCourseChange: (String) -> Unit,
    onEmailChange: (String) -> Unit,
    onContactChange: (String) -> Unit,
    onCommentChange: (String) -> Unit,
    onPassportDataChange: (String) -> Unit,
    onSnilsChange: (String) -> Unit,
    onConsentChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onSubmit: () -> Unit,
) {
    fun isVisible(key: RegistrationFieldKey) = registrationFields.isEmpty() || registrationFields.any { it.key == key }
    fun isRequired(key: RegistrationFieldKey) = registrationFields.any { it.key == key && it.required }

    // Consent is always shown when PD fields are present, or when explicitly configured
    val showConsent = isVisible(RegistrationFieldKey.PERSONAL_DATA_CONSENT) ||
        isVisible(RegistrationFieldKey.PASSPORT_DATA) ||
        isVisible(RegistrationFieldKey.SNILS)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Заявка на участие") },
        text = {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 520.dp)
                        .verticalScroll(rememberScrollState()),
            ) {
                if (isVisible(RegistrationFieldKey.FULL_NAME)) {
                    DialogField("ФИО", fullName, onFullNameChange, required = isRequired(RegistrationFieldKey.FULL_NAME))
                }
                if (isVisible(RegistrationFieldKey.UNIVERSITY_ID)) {
                    UniversityDropdown(
                        universities = universities,
                        selectedUniversityId = selectedUniversityId,
                        onUniversitySelected = onUniversitySelected,
                        isLoading = isLoadingUniversities,
                        errorText = universitiesError,
                        label = if (isRequired(RegistrationFieldKey.UNIVERSITY_ID)) "ВУЗ *" else "ВУЗ",
                    )
                }
                if (isVisible(RegistrationFieldKey.GROUP_NUMBER)) {
                    DialogField("Группа или курс", groupOrCourse, onGroupOrCourseChange, required = isRequired(RegistrationFieldKey.GROUP_NUMBER))
                }
                if (isVisible(RegistrationFieldKey.EMAIL)) {
                    DialogField("Email", email, onEmailChange, required = isRequired(RegistrationFieldKey.EMAIL))
                }
                if (isVisible(RegistrationFieldKey.CONTACT)) {
                    DialogField("Телефон или Telegram", contact, onContactChange, required = isRequired(RegistrationFieldKey.CONTACT))
                }
                if (isVisible(RegistrationFieldKey.PASSPORT_DATA)) {
                    DialogField("Паспортные данные", passportData, onPassportDataChange, required = isRequired(RegistrationFieldKey.PASSPORT_DATA))
                }
                if (isVisible(RegistrationFieldKey.SNILS)) {
                    DialogField("СНИЛС", snils, onSnilsChange, required = isRequired(RegistrationFieldKey.SNILS))
                }
                if (isVisible(RegistrationFieldKey.COMMENT)) {
                    DialogField("Комментарий", comment, onCommentChange, required = false, maxLines = 3)
                }
                if (showConsent) {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clickable { onConsentChange(!consent) }
                                .padding(top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = consent, onCheckedChange = onConsentChange)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Согласен на обработку персональных данных",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                if (error != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onSubmit) {
                Text("Отправить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        },
    )
}

@Composable
private fun DialogField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    required: Boolean = true,
    maxLines: Int = 1,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
        label = { Text(if (required) "$label *" else label) },
        singleLine = maxLines == 1,
        maxLines = maxLines,
        shape = RoundedCornerShape(12.dp),
        colors =
            OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
            ),
    )
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun EventDetailContent(
    event: Event,
    sno: Sno? = null,
    applicationStatus: ApplicationStatus? = null,
    isRegistrationLoading: Boolean = false,
    applications: List<EventApplication> = emptyList(),
    isApplicationsLoading: Boolean = false,
    applicationsError: String? = null,
    applicationActionId: String? = null,
    isExportingApplications: Boolean = false,
    exportedApplicationsCount: Int = 0,
    hasReminder: Boolean = false,
    canEditEvent: Boolean = false,
    canDeleteEvent: Boolean = false,
    canManageResponsibilities: Boolean = false,
    canModerateEventVisibility: Boolean = false,
    eventVisibilityActionInProgress: Boolean = false,
    isDeleteActionInProgress: Boolean = false,
    eventConflictMessage: String? = null,
    activityEntries: List<ActivityEntry> = emptyList(),
    isActivityLoading: Boolean = false,
    activityError: String? = null,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onBackClick: () -> Unit = {},
    onEditClick: ((String) -> Unit)? = null,
    onRegisterClick: () -> Unit = {},
    onRetryApplications: () -> Unit = {},
    onExportApplicationsClick: () -> Unit = {},
    onApproveApplication: (EventApplication) -> Unit = {},
    onRejectApplication: (EventApplication) -> Unit = {},
    onToggleReminder: () -> Unit = {},
    onTagClick: ((String) -> Unit)? = null,
    onSnoClick: ((String) -> Unit)? = null,
    onUserClick: ((String) -> Unit)? = null,
    onActivityHistoryClick: ((String, String) -> Unit)? = null,
    onShowInviteResponsibleDialog: () -> Unit = {},
    onMoveResponsible: (String, Int) -> Unit = { _, _ -> },
    onRefreshAfterConflict: () -> Unit = {},
    onRetryActivity: () -> Unit = {},
    onReportEvent: () -> Unit = {},
    onDeleteEvent: () -> Unit = {},
    onHideEventFromWall: () -> Unit = {},
    onRestoreEventToWall: () -> Unit = {},
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val clipboardManager = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val cannotOpenMessage = stringResource(R.string.event_cannot_open)
    val reviewFallbackMessage = stringResource(R.string.event_review_email_copied)
    val supportEmail = stringResource(R.string.support_email_address)
    var showReviewDialog by remember { mutableStateOf(false) }
    var reviewRating by remember { mutableIntStateOf(5) }
    var reviewComment by remember { mutableStateOf("") }

    fun showSnackbar(message: String) {
        scope.launch { snackbarHostState.showSnackbar(message) }
    }

    fun safeStartActivity(
        intent: Intent,
        fallbackMessage: String = cannotOpenMessage,
        copyValue: String? = null,
    ) {
        try {
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Timber.w(e, "No activity found for intent: ${intent.action}")
            copyValue?.let { clipboardManager.setText(AnnotatedString(it)) }
            showSnackbar(fallbackMessage)
        } catch (e: Exception) {
            Timber.w(e, "Failed to start activity: ${intent.action}")
            copyValue?.let { clipboardManager.setText(AnnotatedString(it)) }
            showSnackbar(fallbackMessage)
        }
    }

    fun safeOpenUri(uri: String) {
        try {
            uriHandler.openUri(uri)
        } catch (e: Exception) {
            Timber.w(e, "Failed to open URI: $uri")
            showSnackbar(cannotOpenMessage)
        }
    }

    fun sendReview() {
        val subject = "Отзыв о мероприятии: ${event.title}"
        val body =
            buildString {
                appendLine("Событие: ${event.title}")
                appendLine("ID: ${event.id}")
                appendLine("Оценка: $reviewRating/5")
                appendLine()
                appendLine("Комментарий:")
                append(reviewComment.ifBlank { "Без комментария" })
            }
        val reviewIntent =
            Intent(Intent.ACTION_SENDTO).apply {
                data =
                    Uri.parse(
                        "mailto:$supportEmail?subject=${Uri.encode(subject)}&body=${Uri.encode(body)}",
                    )
            }
        safeStartActivity(
            intent = reviewIntent,
            fallbackMessage = reviewFallbackMessage,
            copyValue = supportEmail,
        )
        showReviewDialog = false
        reviewRating = 5
        reviewComment = ""
    }

    if (showReviewDialog) {
        AlertDialog(
            onDismissRequest = { showReviewDialog = false },
            title = { Text(stringResource(R.string.event_leave_review)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = stringResource(R.string.event_review_description),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        (1..5).forEach { rating ->
                            OutlinedButton(
                                onClick = { reviewRating = rating },
                                colors =
                                    if (reviewRating == rating) {
                                        ButtonDefaults.outlinedButtonColors(
                                            containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                                        )
                                    } else {
                                        ButtonDefaults.outlinedButtonColors()
                                    },
                            ) {
                                Text(rating.toString())
                            }
                        }
                    }
                    OutlinedTextField(
                        value = reviewComment,
                        onValueChange = { reviewComment = it },
                        label = { Text(stringResource(R.string.event_review_comment_label)) },
                        minLines = 3,
                        maxLines = 5,
                        colors =
                            OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                            ),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = ::sendReview) {
                    Text(stringResource(R.string.event_review_send))
                }
            },
            dismissButton = {
                TextButton(onClick = { showReviewDialog = false }) {
                    Text(stringResource(R.string.notifications_delete_all_cancel))
                }
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = event.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.nav_back),
                        )
                    }
                },
                actions = {
                    if (canEditEvent) {
                        IconButton(onClick = { onEditClick?.invoke(event.id) }) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = stringResource(R.string.event_edit),
                            )
                        }
                    }
                    if (!event.isPast) {
                        IconButton(onClick = onToggleReminder) {
                            Icon(
                                imageVector = if (hasReminder) Icons.Default.NotificationsActive else Icons.Default.Notifications,
                                contentDescription = stringResource(R.string.event_remind),
                                tint = if (hasReminder) YasnoGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    IconButton(onClick = {
                        val shareText = "${event.title}\n${event.date} в ${event.time}\n${event.snoName}"
                        val sendIntent =
                            Intent().apply {
                                action = Intent.ACTION_SEND
                                putExtra(Intent.EXTRA_TEXT, shareText)
                                type = "text/plain"
                            }
                        safeStartActivity(Intent.createChooser(sendIntent, null))
                    }) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = stringResource(R.string.event_share),
                        )
                    }
                },
                colors =
                    TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                windowInsets = WindowInsets(0, 0, 0, 0),
            )
        },
        bottomBar = {
            BottomRegistrationBar(
                event = event,
                applicationStatus = applicationStatus,
                isLoading = isRegistrationLoading,
                onRegisterClick = onRegisterClick,
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { innerPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState()),
        ) {
            // ── Banner ───────────────────────────────────────
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .background(Color.Transparent),
            ) {
                if (event.bannerUrl.isNotBlank()) {
                    AsyncImage(
                        model = event.bannerUrl,
                        contentDescription = event.title,
                        modifier = Modifier.matchParentSize(),
                        contentScale = ContentScale.Crop,
                    )
                    Box(
                        modifier =
                            Modifier
                                .matchParentSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors =
                                            listOf(
                                                Color.Black.copy(alpha = 0.08f),
                                                Color.Black.copy(alpha = 0.22f),
                                            ),
                                    ),
                                ),
                    )
                } else {
                    Box(
                        modifier =
                            Modifier
                                .matchParentSize()
                                .background(
                                    Brush.linearGradient(
                                        colors =
                                            listOf(
                                                YasnoPurple.copy(alpha = 0.85f),
                                                YasnoConferenceEnd.copy(alpha = 0.85f),
                                            ),
                                    ),
                                ),
                    )
                }

                // Category badge bottom-start
                Box(
                    modifier =
                        Modifier
                            .align(Alignment.BottomStart)
                            .padding(16.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.White.copy(alpha = 0.2f))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = eventCategoryLabel(event.category),
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                EventStatusBadge(
                    status = event.status,
                    isPast = event.isPast,
                    overlay = true,
                    modifier =
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(16.dp),
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // ── Title ──────────────────────────────────────
            Text(
                text = event.title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Bold,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            if (event.shortDescription.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = event.shortDescription,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.76f),
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // ── Info card ───────────────────────────────────
            Card(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                shape = RoundedCornerShape(16.dp),
                colors =
                    CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    InfoRow(
                        icon = Icons.Default.CalendarMonth,
                        label = stringResource(R.string.event_date_label),
                        value = event.date,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    InfoRow(
                        icon = Icons.Default.Schedule,
                        label = "Начало",
                        value = event.time,
                    )
                    if (event.endTime.isNotBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        InfoRow(
                            icon = Icons.Default.Schedule,
                            label = "Окончание",
                            value = event.endTime,
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    InfoRow(
                        icon = Icons.Default.Info,
                        label = stringResource(R.string.event_format_label),
                        value = event.format.label(),
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    // Location / Online
                    if (event.format != EventFormat.OFFLINE) {
                        if (event.onlineLink.isNotBlank()) {
                            Row(
                                modifier =
                                    Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(role = Role.Button) {
                                            safeOpenUri(event.onlineLink)
                                        }
                                        .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Default.Link,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = YasnoGreen,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.event_join_online),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = YasnoGreen,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                    if (event.format != EventFormat.ONLINE) {
                        if (event.format != EventFormat.OFFLINE) {
                            Spacer(modifier = Modifier.height(12.dp))
                        }
                        InfoRow(
                            icon = Icons.Default.LocationOn,
                            label = stringResource(R.string.event_location_label),
                            value = event.location,
                        )
                        if (event.latitude != 0.0 && event.longitude != 0.0) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier =
                                    Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(role = Role.Button) {
                                            val geoUri =
                                                "geo:${event.latitude},${event.longitude}" +
                                                    "?q=${event.latitude},${event.longitude}(${event.location})"
                                            val mapIntent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(geoUri))
                                            safeStartActivity(mapIntent)
                                        }
                                        .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Default.Directions,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = YasnoGreen,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.event_get_directions),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = YasnoGreen,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    InfoRow(
                        icon = Icons.Default.Person,
                        label = stringResource(R.string.event_organizer_label),
                        value = event.contactName.ifBlank { event.organizerName },
                    )
                    if (event.universityName.isNotBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        InfoRow(
                            icon = Icons.Default.Info,
                            label = "ВУЗ",
                            value = event.universityName,
                        )
                    }

                    // Participants count + capacity
                    Spacer(modifier = Modifier.height(12.dp))
                    InfoRow(
                        icon = Icons.Default.Groups,
                        label = stringResource(R.string.event_participants_label),
                        value =
                            if (event.maxParticipants > 0) {
                                "${event.participantsCount} / ${event.maxParticipants}"
                            } else {
                                "${event.participantsCount}"
                            },
                    )
                    // Capacity progress bar
                    if (event.maxParticipants > 0) {
                        Spacer(modifier = Modifier.height(8.dp))
                        val ratio = (event.participantsCount.toFloat() / event.maxParticipants).coerceIn(0f, 1f)
                        val barColor =
                            when {
                                ratio >= 1.0f -> MaterialTheme.colorScheme.error
                                ratio >= 0.9f -> YasnoDanger
                                ratio >= 0.7f -> YasnoWarning
                                else -> YasnoGreen
                            }
                        LinearProgressIndicator(
                            progress = { ratio },
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                            color = barColor,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        )
                        if (ratio >= 1.0f && applicationStatus != ApplicationStatus.APPROVED) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.event_capacity_full),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }

                    if (event.registrationDeadline.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        InfoRow(
                            icon = Icons.Default.CalendarMonth,
                            label = stringResource(R.string.event_registration_deadline_label),
                            value = event.registrationDeadline,
                        )
                    }

                    if (event.pendingApplicationsCount > 0) {
                        Spacer(modifier = Modifier.height(8.dp))
                        InfoRow(
                            icon = Icons.Default.Info,
                            label = stringResource(R.string.event_pending_applications_label),
                            value = event.pendingApplicationsCount.toString(),
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    InfoRow(
                        icon = Icons.Default.Info,
                        label = stringResource(R.string.event_status_label),
                        value = eventStatusLabel(status = event.status, isPast = event.isPast),
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    InfoRow(
                        icon = Icons.Default.Info,
                        label = "Регистрация",
                        value = event.registrationStatus.label(),
                    )
                    if (canEditEvent || canModerateEventVisibility) {
                        Spacer(modifier = Modifier.height(12.dp))
                        InfoRow(
                            icon = Icons.Default.Info,
                            label = "Модерация",
                            value = event.approvalStatus.label(),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // ── Description ─────────────────────────────────
            Text(
                text = stringResource(R.string.event_description),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = event.description,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f),
                modifier = Modifier.padding(horizontal = 20.dp),
            )

            DetailTextSection(
                title = "Требования к участникам",
                text = event.participantRequirements,
            )
            DetailTextSection(
                title = "Программа",
                text = event.program,
            )
            DetailTextSection(
                title = "Сертификат",
                text = event.certificateInfo,
            )

            // ── Tags (clickable) ────────────────────────────
            if (event.tags.isNotEmpty()) {
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = stringResource(R.string.event_tags),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    event.tags.forEach { tag ->
                        AssistChip(
                            onClick = { onTagClick?.invoke(tag) },
                            label = { Text("#$tag") },
                            colors =
                                AssistChipDefaults.assistChipColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                ),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 20.dp),
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
            )

            // ── Organizer / SNO section ─────────────────────
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.event_organizer_section),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            Spacer(modifier = Modifier.height(12.dp))

            Card(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    // SNO avatar + name
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(
                                    enabled = event.snoId.isNotBlank(),
                                    role = Role.Button,
                                ) { onSnoClick?.invoke(event.snoId) }
                                .padding(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier =
                                Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(YasnoPurple.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = event.snoName.take(1),
                                style = MaterialTheme.typography.titleMedium,
                                color = YasnoPurple,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = event.snoName,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = event.organizerName,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                            )
                        }
                    }

                    // Contact info
                    if (
                        event.organizerEmail.isNotBlank() ||
                        event.organizerPhone.isNotBlank() ||
                        event.contactEmail.isNotBlank() ||
                        event.contactTelegram.isNotBlank() ||
                        sno != null
                    ) {
                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
                        Spacer(modifier = Modifier.height(12.dp))

                        if (event.contactEmail.isNotBlank()) {
                            ContactRow(
                                icon = Icons.Default.Email,
                                text = event.contactEmail,
                                onClick = {
                                    val emailIntent =
                                        Intent(Intent.ACTION_SENDTO).apply {
                                            data = android.net.Uri.parse("mailto:${event.contactEmail}")
                                        }
                                    safeStartActivity(emailIntent)
                                },
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                        }

                        if (event.contactTelegram.isNotBlank()) {
                            ContactRow(
                                icon = Icons.Default.Link,
                                text = event.contactTelegram,
                                onClick = {
                                    val telegram = event.contactTelegram.removePrefix("@")
                                    safeOpenUri("https://t.me/$telegram")
                                },
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                        }

                        if (event.organizerEmail.isNotBlank()) {
                            ContactRow(
                                icon = Icons.Default.Email,
                                text = event.organizerEmail,
                                onClick = {
                                    val emailIntent =
                                        Intent(Intent.ACTION_SENDTO).apply {
                                            data = android.net.Uri.parse("mailto:${event.organizerEmail}")
                                        }
                                    safeStartActivity(emailIntent)
                                },
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                        }

                        if (event.organizerPhone.isNotBlank()) {
                            ContactRow(
                                icon = Icons.Default.Phone,
                                text = event.organizerPhone,
                                onClick = {
                                    val phoneIntent =
                                        Intent(Intent.ACTION_DIAL).apply {
                                            data = android.net.Uri.parse("tel:${event.organizerPhone}")
                                        }
                                    safeStartActivity(phoneIntent)
                                },
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                        }

                        // SNO social links
                        sno?.socialLinks?.forEach { link ->
                            val linkLabel =
                                when (link.type) {
                                    "telegram" -> "Telegram"
                                    "vk" -> "ВКонтакте"
                                    else -> link.type
                                }
                            ContactRow(
                                icon = Icons.Default.Link,
                                text = linkLabel,
                                onClick = {
                                    safeOpenUri(link.url)
                                },
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                    }
                }
            }

            if (event.responsibles.isNotEmpty()) {
                Spacer(modifier = Modifier.height(20.dp))
                ResponsibleSection(
                    responsibles = event.responsibles.sortedBy { it.contributionOrder },
                    canManage = canManageResponsibilities,
                    onResponsibleClick = { userId -> onUserClick?.invoke(userId) },
                    onInviteClick = onShowInviteResponsibleDialog,
                    onMoveResponsible = onMoveResponsible,
                )
            }

            if (canEditEvent) {
                Spacer(modifier = Modifier.height(20.dp))
                EventApplicationsSection(
                    applications = applications,
                    isLoading = isApplicationsLoading,
                    error = applicationsError,
                    actionApplicationId = applicationActionId,
                    isExporting = isExportingApplications,
                    exportedCount = exportedApplicationsCount,
                    onRetry = onRetryApplications,
                    onExport = onExportApplicationsClick,
                    onApprove = onApproveApplication,
                    onReject = onRejectApplication,
                )
            }

            eventConflictMessage?.let {
                Spacer(modifier = Modifier.height(20.dp))
                ConflictNotice(
                    message = it,
                    onRefresh = onRefreshAfterConflict,
                )
            }

            Spacer(modifier = Modifier.height(20.dp))
            EventModerationSection(
                visibility = event.visibility,
                canModerate = canModerateEventVisibility,
                canDelete = canDeleteEvent,
                isActionInProgress = eventVisibilityActionInProgress,
                isDeleteInProgress = isDeleteActionInProgress,
                onReportEvent = onReportEvent,
                onDeleteEvent = onDeleteEvent,
                onHideEventFromWall = onHideEventFromWall,
                onRestoreEventToWall = onRestoreEventToWall,
            )

            if (event.canViewHistory) {
                Spacer(modifier = Modifier.height(20.dp))
                ActivityTimelineSection(
                    title = stringResource(R.string.event_activity_section),
                    emptyMessage = stringResource(R.string.event_activity_empty),
                    entries = activityEntries,
                    isLoading = isActivityLoading,
                    error = activityError,
                    onRetry = onRetryActivity,
                    onOpenAll =
                        onActivityHistoryClick?.let {
                            { it(event.id, event.title) }
                        },
                )
            }

            // ── Participants preview ────────────────────────
            if (event.participantNames.isNotEmpty()) {
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = stringResource(R.string.event_participants_section),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy((-8).dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val showCount = event.participantNames.take(5)
                    showCount.forEachIndexed { index, name ->
                        Box(
                            modifier =
                                Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(
                                        listOf(
                                            YasnoPurple,
                                            YasnoGreen,
                                            YasnoWarning,
                                            YasnoInfo,
                                            YasnoDanger,
                                        )[index % 5].copy(alpha = 0.8f),
                                    ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = name.firstOrNull()?.toString() ?: "",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }

                    if (event.participantsCount > showCount.size) {
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = stringResource(R.string.event_participants_more, event.participantsCount - showCount.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                        )
                    }
                }
            }

            // ── Past event: review block ────────────────────
            if (event.isPast) {
                Spacer(modifier = Modifier.height(20.dp))
                Card(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors =
                        CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.3f),
                        ),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            Icons.Default.Star,
                            contentDescription = null,
                            modifier = Modifier.size(32.dp),
                            tint = MaterialTheme.colorScheme.tertiary,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.event_review_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.event_review_description),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = { showReviewDialog = true },
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text(stringResource(R.string.event_leave_review))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun InviteResponsibleDialog(
    candidates: List<SnoMembershipRosterEntry>,
    isLoading: Boolean,
    error: String?,
    actionUserId: String?,
    message: String,
    onMessageChange: (String) -> Unit,
    onInvite: (SnoMembershipRosterEntry) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.event_invite_responsible_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = message,
                    onValueChange = onMessageChange,
                    label = { Text(stringResource(R.string.event_invite_responsible_message)) },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                when {
                    isLoading ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        }
                    error != null ->
                        Text(
                            text = error,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    candidates.isEmpty() ->
                        Text(
                            text = stringResource(R.string.event_invite_responsible_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        )
                    else ->
                        Column(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 280.dp)
                                    .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            candidates.forEach { candidate ->
                                Row(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                            .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    YasnoAvatar(
                                        seed = candidate.displayName,
                                        avatarUrl = candidate.avatarUrl,
                                        size = 36.dp,
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = candidate.displayName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = candidate.role.toResponsibleCandidateRoleLabel(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                                        )
                                    }
                                    TextButton(
                                        onClick = { onInvite(candidate) },
                                        enabled = actionUserId == null,
                                    ) {
                                        if (actionUserId == candidate.userId) {
                                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                        } else {
                                            Text(stringResource(R.string.event_invite_responsible_send))
                                        }
                                    }
                                }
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

private fun ru.yasno.app.domain.sno.SnoRole.toResponsibleCandidateRoleLabel(): String =
    when (this) {
        ru.yasno.app.domain.sno.SnoRole.LEADER -> "Владелец"
        ru.yasno.app.domain.sno.SnoRole.ADMIN -> "Администратор"
        ru.yasno.app.domain.sno.SnoRole.MEMBER -> "Участник"
    }

@Composable
private fun ResponsibleSection(
    responsibles: List<EventResponsible>,
    canManage: Boolean,
    onResponsibleClick: (String) -> Unit,
    onInviteClick: () -> Unit,
    onMoveResponsible: (String, Int) -> Unit,
) {
    Row(
        modifier = Modifier.padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.event_responsibles_section),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f),
        )
        if (canManage) {
            TextButton(onClick = onInviteClick) {
                Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(stringResource(R.string.event_responsibles_invite))
            }
        }
    }
    Spacer(modifier = Modifier.height(8.dp))
    Card(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            responsibles.forEachIndexed { index, responsible ->
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(role = Role.Button) { onResponsibleClick(responsible.userId) }
                            .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    YasnoAvatar(
                        seed = responsible.displayName,
                        avatarUrl = responsible.profileImageUrl,
                        size = 38.dp,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = responsible.displayName,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text =
                                if (responsible.isPrimary) {
                                    stringResource(R.string.event_responsible_primary)
                                } else {
                                    stringResource(R.string.event_responsible_order, responsible.contributionOrder + 1)
                                },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                        )
                    }
                    if (canManage && responsibles.size > 1) {
                        IconButton(
                            onClick = { onMoveResponsible(responsible.userId, -1) },
                            enabled = index > 0,
                        ) {
                            Icon(Icons.Default.KeyboardArrowUp, contentDescription = null)
                        }
                        IconButton(
                            onClick = { onMoveResponsible(responsible.userId, 1) },
                            enabled = index < responsibles.lastIndex,
                        ) {
                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = null)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConflictNotice(
    message: String,
    onRefresh: () -> Unit,
) {
    Card(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            OutlinedButton(
                onClick = onRefresh,
                shape = RoundedCornerShape(10.dp),
            ) {
                Text(stringResource(R.string.conflict_refresh))
            }
        }
    }
}

@Composable
private fun EventApplicationsSection(
    applications: List<EventApplication>,
    isLoading: Boolean,
    error: String?,
    actionApplicationId: String?,
    isExporting: Boolean,
    exportedCount: Int,
    onRetry: () -> Unit,
    onExport: () -> Unit,
    onApprove: (EventApplication) -> Unit,
    onReject: (EventApplication) -> Unit,
) {
    val pendingCount = applications.count { it.status == ApplicationStatus.PENDING }
    val approvedCount = applications.count { it.status == ApplicationStatus.APPROVED }
    val rejectedCount = applications.count { it.status == ApplicationStatus.REJECTED }
    Column(modifier = Modifier.padding(horizontal = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.event_applications_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(R.string.event_applications_counts, pendingCount, approvedCount, rejectedCount),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
            onClick = onExport,
            enabled = !isExporting,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (isExporting) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Загружено заявок: $exportedCount")
            } else {
                Icon(
                    imageVector = Icons.Default.FileDownload,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Выгрузить заявки в Excel")
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            when {
                isLoading ->
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                    }

                error != null ->
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = error,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                        OutlinedButton(onClick = onRetry, shape = RoundedCornerShape(10.dp)) {
                            Text(stringResource(R.string.btn_retry))
                        }
                    }

                applications.isEmpty() ->
                    Text(
                        text = stringResource(R.string.event_applications_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )

                else ->
                    Column(modifier = Modifier.padding(12.dp)) {
                        applications
                            .sortedWith(compareBy<EventApplication> { it.status.sortOrder() }.thenByDescending { it.createdAt })
                            .forEach { application ->
                                EventApplicationRow(
                                    application = application,
                                    isActionInProgress = actionApplicationId == application.id,
                                    actionsEnabled = actionApplicationId == null,
                                    onApprove = { onApprove(application) },
                                    onReject = { onReject(application) },
                                )
                            }
                    }
            }
        }
    }
}

@Composable
private fun EventApplicationRow(
    application: EventApplication,
    isActionInProgress: Boolean,
    actionsEnabled: Boolean,
    onApprove: () -> Unit,
    onReject: () -> Unit,
) {
    val missingValue = stringResource(R.string.event_application_not_specified)
    val approveEnabled = actionsEnabled && !isActionInProgress && application.status != ApplicationStatus.APPROVED
    val rejectEnabled = actionsEnabled && !isActionInProgress && application.status != ApplicationStatus.REJECTED

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            YasnoAvatar(
                seed = application.userName,
                avatarUrl = application.profileImageUrl,
                size = 34.dp,
            )
            Text(
                text = application.userName,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )

            Box(
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(application.status.applicationStatusColor().copy(alpha = 0.12f))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = application.status.applicationStatusLabel(),
                    style = MaterialTheme.typography.labelSmall,
                    color = application.status.applicationStatusColor(),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Text(
            text = stringResource(R.string.event_application_details_title),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold,
        )
        EventApplicationInfoRow(
            label = stringResource(R.string.event_application_full_name),
            value = application.fullName.ifBlank { application.userName }.ifBlank { missingValue },
        )
        EventApplicationInfoRow(
            label = stringResource(R.string.event_application_university),
            value = application.universityName.ifBlank { missingValue },
        )
        EventApplicationInfoRow(
            label = stringResource(R.string.event_application_group_or_course),
            value = application.groupOrCourse.ifBlank { missingValue },
        )
        EventApplicationInfoRow(
            label = stringResource(R.string.event_application_email),
            value = application.email.ifBlank { missingValue },
        )
        EventApplicationInfoRow(
            label = stringResource(R.string.event_application_contact),
            value = application.contact.ifBlank { missingValue },
        )
        EventApplicationInfoRow(
            label = stringResource(R.string.event_application_comment),
            value = application.comment.ifBlank { missingValue },
        )

        if (isActionInProgress) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Button(
                onClick = onApprove,
                enabled = approveEnabled,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp),
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = YasnoGreen,
                        disabledContainerColor = YasnoGreen.copy(alpha = 0.32f),
                    ),
            ) {
                Text(
                    text = stringResource(R.string.event_application_accept_action),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            OutlinedButton(
                onClick = onReject,
                enabled = rejectEnabled,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                colors =
                    ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                        disabledContentColor = MaterialTheme.colorScheme.error.copy(alpha = 0.38f),
                    ),
            ) {
                Text(
                    text = stringResource(R.string.event_application_reject_action),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
    Spacer(modifier = Modifier.height(8.dp))
}

@Composable
private fun EventApplicationInfoRow(
    label: String,
    value: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun ApplicationStatus.applicationStatusLabel(): String =
    when (this) {
        ApplicationStatus.NOT_APPLIED -> stringResource(R.string.event_register)
        ApplicationStatus.PENDING -> stringResource(R.string.event_application_status_pending)
        ApplicationStatus.APPROVED -> stringResource(R.string.event_application_status_approved)
        ApplicationStatus.REJECTED -> stringResource(R.string.event_application_status_rejected)
        ApplicationStatus.WITHDRAWN -> stringResource(R.string.event_application_withdrawn)
        ApplicationStatus.UNKNOWN -> stringResource(R.string.event_application_status_unknown)
    }

@Composable
private fun ApplicationStatus.applicationStatusColor(): Color =
    when (this) {
        ApplicationStatus.NOT_APPLIED -> MaterialTheme.colorScheme.onSurfaceVariant
        ApplicationStatus.PENDING -> YasnoWarning
        ApplicationStatus.APPROVED -> YasnoGreen
        ApplicationStatus.REJECTED -> MaterialTheme.colorScheme.error
        ApplicationStatus.WITHDRAWN -> MaterialTheme.colorScheme.onSurfaceVariant
        ApplicationStatus.UNKNOWN -> MaterialTheme.colorScheme.onSurfaceVariant
    }

private fun ApplicationStatus.sortOrder(): Int =
    when (this) {
        ApplicationStatus.NOT_APPLIED -> 4
        ApplicationStatus.PENDING -> 0
        ApplicationStatus.APPROVED -> 1
        ApplicationStatus.REJECTED -> 2
        ApplicationStatus.WITHDRAWN -> 3
        ApplicationStatus.UNKNOWN -> 4
    }

@Composable
private fun EventModerationSection(
    visibility: String,
    canModerate: Boolean,
    canDelete: Boolean,
    isActionInProgress: Boolean,
    isDeleteInProgress: Boolean,
    onReportEvent: () -> Unit,
    onDeleteEvent: () -> Unit,
    onHideEventFromWall: () -> Unit,
    onRestoreEventToWall: () -> Unit,
) {
    Card(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.event_moderation_section),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            if (visibility.uppercase() != "VISIBLE") {
                Text(
                    text = stringResource(R.string.event_hidden_from_wall),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            // Horizontal action row.
            // Buttons keep their natural width (`wrapContentWidth`, no weight), so the
            // text never wraps. If the labels don't fit on a 360-dp screen the row scrolls
            // horizontally — preferable to cramming three Russian labels into 1/3 of the
            // screen width.
            val moderationScrollState = rememberScrollState()
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(moderationScrollState),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ModerationActionButton(
                    text = stringResource(R.string.event_report),
                    onClick = onReportEvent,
                )
                if (canDelete) {
                    ModerationActionButton(
                        text = stringResource(R.string.event_delete_action),
                        onClick = onDeleteEvent,
                        isLoading = isDeleteInProgress,
                    )
                }
                if (canModerate) {
                    val isHidden = visibility.uppercase() != "VISIBLE"
                    ModerationActionButton(
                        text =
                            stringResource(
                                if (isHidden) R.string.event_restore_to_wall else R.string.event_hide_from_wall,
                            ),
                        onClick = if (isHidden) onRestoreEventToWall else onHideEventFromWall,
                        isLoading = isActionInProgress,
                    )
                }
            }
        }
    }
}

@Composable
private fun ModerationActionButton(
    text: String,
    onClick: () -> Unit,
    isLoading: Boolean = false,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = !isLoading,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.heightIn(min = 40.dp),
    ) {
        if (isLoading) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
        } else {
            Text(
                text = text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// ── Bottom Registration Bar ────────────────────────────────

@Composable
private fun BottomRegistrationBar(
    event: Event,
    applicationStatus: ApplicationStatus?,
    isLoading: Boolean,
    onRegisterClick: () -> Unit,
) {
    val reservedCount = event.participantsCount + event.pendingApplicationsCount
    val isFull = event.maxParticipants > 0 && reservedCount >= event.maxParticipants
    val isApproved = applicationStatus == ApplicationStatus.APPROVED
    val isPending = applicationStatus == ApplicationStatus.PENDING
    val isRejected = applicationStatus == ApplicationStatus.REJECTED
    val isCancelled = event.status == EventStatus.CANCELLED
    val isCompleted = event.status == EventStatus.COMPLETED || event.isPast
    val registrationClosed = event.registrationStatus != RegistrationStatus.OPEN

    // Status chip is rendered above the CTA when the user already has a relation to the event.
    // This breaks up the old "Вы записаны · Отменить" / "Заявка на рассмотрении · Отозвать"
    // antipattern (status + action crammed into one button label).
    val statusChip: Pair<String, Color>? =
        when {
            isApproved -> stringResource(R.string.event_registered) to YasnoGreen
            isPending -> stringResource(R.string.event_application_pending) to YasnoWarning
            isRejected -> stringResource(R.string.event_application_rejected) to MaterialTheme.colorScheme.error
            else -> null
        }

    val buttonText =
        when {
            isCancelled -> stringResource(R.string.event_status_cancelled)
            isCompleted -> stringResource(R.string.event_past)
            registrationClosed && !isApproved && !isPending -> "Регистрация закрыта"
            isApproved -> stringResource(R.string.event_registered_action)
            isPending -> stringResource(R.string.event_application_withdraw)
            isRejected -> stringResource(R.string.event_application_rejected)
            isFull -> stringResource(R.string.event_capacity_full)
            else -> stringResource(R.string.event_register)
        }

    val buttonColor =
        when {
            isCancelled -> MaterialTheme.colorScheme.error
            isCompleted -> MaterialTheme.colorScheme.outline
            registrationClosed && !isApproved && !isPending -> MaterialTheme.colorScheme.outline
            isApproved -> YasnoDanger
            isPending -> YasnoWarning
            isRejected -> MaterialTheme.colorScheme.error
            isFull -> MaterialTheme.colorScheme.outline
            else -> MaterialTheme.colorScheme.primary
        }

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (statusChip != null) {
            val (statusText, statusColor) = statusChip
            Box(
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(statusColor.copy(alpha = 0.12f))
                        .padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelMedium,
                    color = statusColor,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
        Button(
            onClick = onRegisterClick,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),
            shape = RoundedCornerShape(12.dp),
            colors =
                ButtonDefaults.buttonColors(
                    containerColor = buttonColor,
                    disabledContainerColor = buttonColor.copy(alpha = 0.5f),
                ),
            enabled =
                !isLoading &&
                    !isCancelled &&
                    !isCompleted &&
                    !isRejected &&
                    (!registrationClosed || isApproved || isPending) &&
                    (!isFull || isApproved || isPending),
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    color = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = 2.dp,
                )
            } else {
                Text(
                    text = buttonText,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

// ── Reusable components ────────────────────────────────────

@Composable
private fun DetailTextSection(
    title: String,
    text: String,
) {
    if (text.isBlank()) return
    Spacer(modifier = Modifier.height(20.dp))
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(horizontal = 20.dp),
    )
    Spacer(modifier = Modifier.height(8.dp))
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f),
        modifier = Modifier.padding(horizontal = 20.dp),
    )
}

@Composable
private fun InfoRow(
    icon: ImageVector,
    label: String,
    value: String,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

private fun EventFormat.label(): String =
    when (this) {
        EventFormat.OFFLINE -> "Очно"
        EventFormat.ONLINE -> "Онлайн"
        EventFormat.HYBRID -> "Гибрид"
    }

private fun RegistrationStatus.label(): String =
    when (this) {
        RegistrationStatus.OPEN -> "Открыта"
        RegistrationStatus.CLOSED -> "Закрыта"
        RegistrationStatus.FINISHED -> "Завершена"
        RegistrationStatus.UNKNOWN -> "Неизвестно"
    }

private fun defaultApplicationsExportFileName(eventId: String): String {
    val timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmm"))
    return "yasno_event_${eventId}_applications_$timestamp.xlsx"
}

private fun ApprovalStatus.label(): String =
    when (this) {
        ApprovalStatus.PENDING -> "На модерации"
        ApprovalStatus.APPROVED -> "Одобрено"
        ApprovalStatus.REJECTED -> "Отклонено"
        ApprovalStatus.UNKNOWN -> "Неизвестно"
    }

@Composable
private fun ContactRow(
    icon: ImageVector,
    text: String,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable(role = Role.Button, onClick = onClick)
                .padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = YasnoGreen,
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = YasnoGreen,
            fontWeight = FontWeight.Medium,
        )
    }
}

private const val EXCEL_MIME_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
