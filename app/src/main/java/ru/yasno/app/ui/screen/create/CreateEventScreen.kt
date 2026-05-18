package ru.yasno.app.ui.screen.create

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import ru.yasno.app.R
import ru.yasno.app.domain.events.EventCategory
import ru.yasno.app.domain.events.EventFormat
import ru.yasno.app.domain.events.EventTagCatalog
import ru.yasno.app.domain.events.EventTagGroup
import ru.yasno.app.domain.events.RegistrationFieldConfig
import ru.yasno.app.domain.events.RegistrationFieldKey
import ru.yasno.app.ui.components.UniversityDropdown
import ru.yasno.app.ui.components.rememberBringIntoViewOnFocusModifier
import ru.yasno.app.ui.theme.YasnoRadius
import ru.yasno.app.ui.theme.YasnoSpacing
import timber.log.Timber
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateEventScreen(
    onBackClick: () -> Unit,
    onPublished: (String) -> Unit = { onBackClick() },
    viewModel: CreateEventViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val publishSuccessMessage = stringResource(R.string.create_event_publish_success)
    val updateSuccessMessage = stringResource(R.string.create_event_update_success)
    val context = LocalContext.current
    val imagePickerLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickVisualMedia(),
            onResult = { uri ->
                uri?.let { viewModel.onImageSelected(it.toString()) }
            },
        )
    val showDatePicker = {
        val initial = calendarFromDate(uiState.date)
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth -> viewModel.onDatePicked(year, month, dayOfMonth) },
            initial.get(Calendar.YEAR),
            initial.get(Calendar.MONTH),
            initial.get(Calendar.DAY_OF_MONTH),
        ).show()
    }
    val showEndDatePicker = {
        val initial = calendarFromDate(uiState.endDate.ifBlank { uiState.date })
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth -> viewModel.onEndDatePicked(year, month, dayOfMonth) },
            initial.get(Calendar.YEAR),
            initial.get(Calendar.MONTH),
            initial.get(Calendar.DAY_OF_MONTH),
        ).show()
    }
    val showTimePicker = {
        val (initialHour, initialMinute) = timeFromValue(uiState.time)
        TimePickerDialog(
            context,
            { _, hour, minute -> viewModel.onTimePicked(hour, minute) },
            initialHour,
            initialMinute,
            true,
        ).show()
    }
    val showEndTimePicker = {
        val (initialHour, initialMinute) = timeFromValue(uiState.endTime)
        TimePickerDialog(
            context,
            { _, hour, minute -> viewModel.onEndTimePicked(hour, minute) },
            initialHour,
            initialMinute,
            true,
        ).show()
    }
    val showRegistrationDeadlinePicker = {
        val initialDate = calendarFromDate(uiState.registrationDeadline.substringBefore(" ").ifBlank { uiState.date })
        val (initialHour, initialMinute) = timeFromValue(uiState.registrationDeadline.substringAfter(" ", ""))
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                TimePickerDialog(
                    context,
                    { _, hour, minute -> viewModel.onRegistrationDeadlinePicked(year, month, dayOfMonth, hour, minute) },
                    initialHour,
                    initialMinute,
                    true,
                ).show()
            },
            initialDate.get(Calendar.YEAR),
            initialDate.get(Calendar.MONTH),
            initialDate.get(Calendar.DAY_OF_MONTH),
        ).show()
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is CreateEventNavEvent.Saved ->
                    onPublished(
                        if (event.isEditMode) updateSuccessMessage else publishSuccessMessage,
                    )
                is CreateEventNavEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(
                            if (uiState.isEditMode) {
                                R.string.create_event_edit_title
                            } else {
                                R.string.create_event_title
                            },
                        ),
                    )
                },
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
                    .padding(horizontal = 20.dp),
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            if (uiState.isLoadingExistingEvent) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(12.dp))
            }

            if (uiState.selectedSnoId.isNotBlank()) {
                Text(
                    text = stringResource(R.string.create_event_selected_sno, uiState.selectedSnoId),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }

            SectionTitle("Основная информация")
            FormField(
                label = stringResource(R.string.create_event_name),
                value = uiState.title,
                onValueChange = viewModel::onTitleChange,
                errorText = uiState.titleError,
                keyboardOptions =
                    KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Next,
                    ),
            )
            FormField(
                label = "Краткое описание",
                value = uiState.shortDescription,
                onValueChange = viewModel::onShortDescriptionChange,
                errorText = uiState.shortDescriptionError,
                singleLine = false,
                maxLines = 3,
                placeholder = "30-180 символов: зачем студенту участвовать",
                keyboardOptions =
                    KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Next,
                    ),
            )
            FormField(
                label = stringResource(R.string.create_event_description),
                value = uiState.description,
                onValueChange = viewModel::onDescriptionChange,
                errorText = uiState.descriptionError,
                singleLine = false,
                maxLines = 4,
                keyboardOptions =
                    KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Next,
                    ),
            )

            SectionTitle("Дата, время и формат")
            FormField(
                label = "Дата начала",
                value = uiState.date,
                onValueChange = viewModel::onDateManualChange,
                placeholder = "дд.мм.гггг",
                errorText = uiState.dateError,
                keyboardOptions =
                    KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Next,
                    ),
                trailingIcon = {
                    IconButton(onClick = showDatePicker) {
                        Icon(
                            Icons.Default.CalendarMonth,
                            contentDescription = stringResource(R.string.create_event_date),
                        )
                    }
                },
            )
            FormField(
                label = "Дата окончания",
                value = uiState.endDate,
                onValueChange = viewModel::onEndDateManualChange,
                placeholder = "дд.мм.гггг",
                errorText = uiState.endDateError,
                keyboardOptions =
                    KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Next,
                    ),
                trailingIcon = {
                    IconButton(onClick = showEndDatePicker) {
                        Icon(
                            Icons.Default.CalendarMonth,
                            contentDescription = "Дата окончания",
                        )
                    }
                },
            )
            FormField(
                label = "Время начала",
                value = uiState.time,
                onValueChange = viewModel::onTimeManualChange,
                placeholder = "чч:мм",
                errorText = uiState.timeError,
                keyboardOptions =
                    KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Next,
                    ),
                trailingIcon = {
                    IconButton(onClick = showTimePicker) {
                        Icon(
                            Icons.Default.Schedule,
                            contentDescription = stringResource(R.string.create_event_time),
                        )
                    }
                },
            )
            FormField(
                label = "Время окончания",
                value = uiState.endTime,
                onValueChange = viewModel::onEndTimeManualChange,
                placeholder = "чч:мм",
                errorText = uiState.endTimeError,
                keyboardOptions =
                    KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Next,
                    ),
                trailingIcon = {
                    IconButton(onClick = showEndTimePicker) {
                        Icon(
                            Icons.Default.Schedule,
                            contentDescription = "Время окончания",
                        )
                    }
                },
            )
            FormField(
                label = "Дедлайн регистрации",
                value = uiState.registrationDeadline,
                onValueChange = viewModel::onRegistrationDeadlineChange,
                placeholder = "дд.мм.гггг чч:мм",
                errorText = uiState.registrationDeadlineError,
                keyboardOptions =
                    KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Next,
                    ),
                trailingIcon = {
                    IconButton(onClick = showRegistrationDeadlinePicker) {
                        Icon(
                            Icons.Default.Schedule,
                            contentDescription = "Выбрать дедлайн регистрации",
                        )
                    }
                },
            )

            EventFormatSelector(
                selectedFormat = uiState.format,
                onFormatChange = viewModel::onFormatChange,
            )

            SectionTitle("Место проведения")
            if (uiState.format != EventFormat.OFFLINE) {
                FormField(
                    label = stringResource(R.string.create_event_link),
                    value = uiState.onlineLink,
                    onValueChange = viewModel::onOnlineLinkChange,
                    placeholder = "https://",
                    errorText = uiState.onlineLinkError,
                    keyboardOptions =
                        KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Next,
                        ),
                )
            }
            if (uiState.format != EventFormat.ONLINE) {
                FormField(
                    label = stringResource(R.string.create_event_location),
                    value = uiState.location,
                    onValueChange = viewModel::onLocationChange,
                    errorText = uiState.locationError,
                    keyboardOptions =
                        KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Next,
                        ),
                )
            }

            SectionTitle("Организатор и контакты")
            UniversityDropdown(
                universities = uiState.universities,
                selectedUniversityId = uiState.selectedUniversityId,
                onUniversitySelected = viewModel::onUniversitySelected,
                isLoading = uiState.isLoadingUniversities,
                errorText = uiState.universityError ?: uiState.universitiesError,
            )
            FormField(
                label = "Ответственное лицо",
                value = uiState.contactName,
                onValueChange = viewModel::onContactNameChange,
                errorText = uiState.contactError.takeIf { uiState.contactName.isBlank() },
                keyboardOptions =
                    KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Next,
                    ),
            )
            FormField(
                label = "Email или Telegram",
                value = uiState.contactTelegramOrEmail,
                onValueChange = viewModel::onContactChange,
                errorText = uiState.contactError.takeIf { uiState.contactName.isNotBlank() },
                placeholder = "organizer@yandex.ru или @yasno_sno",
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            )

            SectionTitle("Описание и программа")
            FormField(
                label = "Требования к участникам",
                value = uiState.participantRequirements,
                onValueChange = viewModel::onParticipantRequirementsChange,
                singleLine = false,
                maxLines = 3,
                placeholder = "Например: базовые знания Python",
                keyboardOptions =
                    KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Next,
                    ),
            )
            FormField(
                label = "Программа",
                value = uiState.program,
                onValueChange = viewModel::onProgramChange,
                singleLine = false,
                maxLines = 5,
                placeholder = "План встречи или основные блоки",
                keyboardOptions =
                    KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Next,
                    ),
            )
            FormField(
                label = "Сертификат",
                value = uiState.certificateInfo,
                onValueChange = viewModel::onCertificateInfoChange,
                singleLine = false,
                maxLines = 2,
                placeholder = "Например: электронный сертификат после участия",
                keyboardOptions =
                    KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Next,
                    ),
            )

            SectionTitle("Теги и категория")
            EventCategoryDropdown(
                selectedCategory = uiState.category,
                onCategoryChange = viewModel::onCategoryChange,
            )
            EventTagsSelector(
                selectedTagIds = uiState.selectedTagIds,
                onTagToggle = viewModel::onTagToggle,
                errorText = uiState.tagsError,
            )
            FormField(
                label = stringResource(R.string.create_event_max_participants),
                value = uiState.maxParticipants,
                onValueChange = viewModel::onMaxParticipantsChange,
                errorText = uiState.maxParticipantsError,
                keyboardOptions =
                    KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done,
                    ),
            )

            SectionTitle("Поля регистрации")
            RegistrationFieldsSelector(
                selectedFields = uiState.registrationFields,
                onToggle = viewModel::toggleRegistrationField,
            )

            SectionTitle("Медиа")
            OutlinedButton(
                onClick = {
                    imagePickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                    )
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(Icons.Default.Image, null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    if (uiState.selectedImageUri.isBlank()) {
                        stringResource(R.string.create_event_add_image)
                    } else {
                        stringResource(R.string.create_event_replace_image)
                    },
                )
            }

            if (uiState.selectedImageUri.isNotBlank()) {
                Spacer(modifier = Modifier.height(12.dp))
                EventImagePreview(
                    imageUri = uiState.selectedImageUri,
                    isUploading = uiState.isUploadingImage,
                    imageReady = uiState.uploadedImageUrl.isNotBlank(),
                    imageError = uiState.imageError,
                    onRemoveClick = viewModel::onRemoveImage,
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // General error
            if (uiState.error != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(uiState.error!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Publish button
            Button(
                onClick = viewModel::onPublish,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                shape = RoundedCornerShape(12.dp),
                enabled = !uiState.isPublishing && !uiState.isUploadingImage && !uiState.isLoadingExistingEvent,
            ) {
                if (uiState.isPublishing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Text(
                        stringResource(
                            if (uiState.isEditMode) {
                                R.string.create_event_save
                            } else {
                                R.string.create_event_publish
                            },
                        ),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (!uiState.isEditMode) {
                Text(
                    text = stringResource(R.string.create_event_moderation_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun EventImagePreview(
    imageUri: String,
    isUploading: Boolean,
    imageReady: Boolean,
    imageError: String?,
    onRemoveClick: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
    ) {
        AsyncImage(
            model = runCatching { Uri.parse(imageUri) }.getOrNull() ?: imageUri,
            contentDescription = stringResource(R.string.create_event_image_preview),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(16.dp)),
            contentScale = ContentScale.Crop,
            onError = { state ->
                Timber.w(
                    state.result.throwable,
                    "CreateEvent: preview load failed",
                )
            },
        )

        Spacer(modifier = Modifier.height(8.dp))

        if (isUploading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.create_event_uploading_image),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
            )
        } else if (imageReady) {
            Text(
                text = stringResource(R.string.create_event_image_ready),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }

        if (imageError != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = imageError,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        TextButton(
            onClick = onRemoveClick,
            modifier = Modifier.align(Alignment.End),
        ) {
            Text(stringResource(R.string.create_event_remove_image))
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun EventCategoryDropdown(
    selectedCategory: EventCategory,
    onCategoryChange: (EventCategory) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }

    Column(modifier = Modifier.padding(vertical = YasnoSpacing.space6)) {
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = !expanded },
        ) {
            OutlinedTextField(
                value = selectedCategory.label(),
                onValueChange = {},
                modifier =
                    Modifier
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        .fillMaxWidth(),
                readOnly = true,
                label = { Text(stringResource(R.string.create_event_category)) },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                shape = RoundedCornerShape(YasnoRadius.radius12),
                colors =
                    OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                    ),
            )
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
            ) {
                EventCategory.entries.forEach { category ->
                    DropdownMenuItem(
                        text = { Text(category.label()) },
                        onClick = {
                            onCategoryChange(category)
                            expanded = false
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun EventCategory.label(): String =
    when (this) {
        EventCategory.CONFERENCE -> stringResource(R.string.event_category_conference)
        EventCategory.WEBINAR -> stringResource(R.string.event_category_webinar)
        EventCategory.ROUND_TABLE -> stringResource(R.string.event_category_round_table)
        EventCategory.WORKSHOP -> stringResource(R.string.event_category_workshop)
        EventCategory.OTHER -> stringResource(R.string.event_category_other)
    }

@Composable
private fun SectionTitle(text: String) {
    Spacer(modifier = Modifier.height(YasnoSpacing.space16))
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onBackground,
    )
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun RegistrationFieldsSelector(
    selectedFields: List<RegistrationFieldConfig>,
    onToggle: (RegistrationFieldKey, Boolean) -> Unit,
) {
    val allFields =
        listOf(
            RegistrationFieldKey.FULL_NAME to "ФИО",
            RegistrationFieldKey.GROUP_NUMBER to "Группа / курс",
            RegistrationFieldKey.UNIVERSITY_ID to "ВУЗ",
            RegistrationFieldKey.EMAIL to "Email",
            RegistrationFieldKey.CONTACT to "Телефон / Telegram",
            RegistrationFieldKey.PASSPORT_DATA to "Паспортные данные",
            RegistrationFieldKey.SNILS to "СНИЛС",
            RegistrationFieldKey.COMMENT to "Комментарий",
        )
    FlowRow(
        modifier = Modifier.padding(vertical = YasnoSpacing.space6),
        horizontalArrangement = Arrangement.spacedBy(YasnoSpacing.space8),
        verticalArrangement = Arrangement.spacedBy(YasnoSpacing.space8),
    ) {
        allFields.forEach { (key, label) ->
            val config = selectedFields.find { it.key == key }
            FilterChip(
                selected = config != null,
                onClick = { onToggle(key, true) },
                label = { Text(if (config?.required == true) "$label *" else label) },
            )
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun EventFormatSelector(
    selectedFormat: EventFormat,
    onFormatChange: (EventFormat) -> Unit,
) {
    FlowRow(
        modifier = Modifier.padding(vertical = YasnoSpacing.space6),
        horizontalArrangement = Arrangement.spacedBy(YasnoSpacing.space8),
        verticalArrangement = Arrangement.spacedBy(YasnoSpacing.space8),
    ) {
        EventFormat.entries.forEach { format ->
            FilterChip(
                selected = selectedFormat == format,
                onClick = { onFormatChange(format) },
                label = { Text(format.label()) },
            )
        }
    }
}

@Composable
private fun EventFormat.label(): String =
    when (this) {
        EventFormat.OFFLINE -> "Очно"
        EventFormat.ONLINE -> "Онлайн"
        EventFormat.HYBRID -> "Гибрид"
    }

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun EventTagsSelector(
    selectedTagIds: Set<String>,
    onTagToggle: (String) -> Unit,
    errorText: String?,
) {
    Column(modifier = Modifier.padding(vertical = YasnoSpacing.space6)) {
        EventTagGroup.entries.forEach { group ->
            Text(
                text = group.label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = YasnoSpacing.space8, bottom = YasnoSpacing.space4),
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(YasnoSpacing.space8),
                verticalArrangement = Arrangement.spacedBy(YasnoSpacing.space8),
            ) {
                EventTagCatalog.tags.filter { it.group == group }.forEach { tag ->
                    FilterChip(
                        selected = tag.id in selectedTagIds,
                        onClick = { onTagToggle(tag.id) },
                        label = { Text(tag.label) },
                    )
                }
            }
        }
        if (errorText != null) {
            Text(
                text = errorText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(start = YasnoSpacing.space16, top = YasnoSpacing.space4),
            )
        }
    }
}

@Composable
private fun FormField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    singleLine: Boolean = true,
    maxLines: Int = 1,
    placeholder: String? = null,
    errorText: String? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    trailingIcon: @Composable (() -> Unit)? = null,
) {
    Column(modifier = Modifier.padding(vertical = YasnoSpacing.space6)) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .then(rememberBringIntoViewOnFocusModifier()),
            label = { Text(label) },
            placeholder =
                if (placeholder != null) {
                    { Text(placeholder, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)) }
                } else {
                    null
                },
            singleLine = singleLine,
            maxLines = maxLines,
            isError = errorText != null,
            keyboardOptions = keyboardOptions,
            trailingIcon = trailingIcon,
            shape = RoundedCornerShape(YasnoRadius.radius12),
            colors =
                OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                ),
        )
        if (errorText != null) {
            Text(
                text = errorText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(start = YasnoSpacing.space16, top = YasnoSpacing.space4),
            )
        }
    }
}

private fun calendarFromDate(value: String): Calendar {
    val calendar = Calendar.getInstance()
    val parts = value.split(".")
    if (parts.size == 3) {
        val day = parts[0].toIntOrNull()
        val month = parts[1].toIntOrNull()
        val year = parts[2].toIntOrNull()
        if (day != null && month != null && year != null) {
            calendar.set(year, month - 1, day)
        }
    }
    return calendar
}

private fun timeFromValue(value: String): Pair<Int, Int> {
    val parts = value.split(":")
    if (parts.size == 2) {
        val hour = parts[0].toIntOrNull()
        val minute = parts[1].toIntOrNull()
        if (hour != null && minute != null && hour in 0..23 && minute in 0..59) {
            return hour to minute
        }
    }
    val calendar = Calendar.getInstance()
    return calendar.get(Calendar.HOUR_OF_DAY) to calendar.get(Calendar.MINUTE)
}
