package ru.yasno.app.ui.screen.create

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import ru.yasno.app.R
import ru.yasno.app.domain.university.University
import ru.yasno.app.ui.components.rememberBringIntoViewOnFocusModifier
import timber.log.Timber

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateSnoScreen(
    onBackClick: () -> Unit,
    onCreated: (String, String) -> Unit = { _, _ -> onBackClick() },
    viewModel: CreateSnoViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val createSuccessMessage = stringResource(R.string.create_sno_submit_success)
    val imagePickerLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickVisualMedia(),
        ) { uri ->
            uri?.let { viewModel.onAvatarSelected(it.toString()) }
        }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is CreateSnoNavEvent.Created -> onCreated(event.snoId, createSuccessMessage)
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.create_sno_title)) },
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

            SnoFormField(
                label = stringResource(R.string.create_sno_name),
                value = uiState.name,
                onValueChange = viewModel::onNameChange,
                errorText = uiState.nameError,
                keyboardOptions =
                    KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Next,
                    ),
            )

            // Duplicate warning
            if (uiState.duplicateExists) {
                Card(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors =
                        CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.3f),
                        ),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            Icons.Default.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.create_sno_duplicate_warning),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }

            UniversitySelector(
                uiState = uiState,
                onSearchQueryChange = viewModel::onUniversitySearchQueryChange,
                onUniversitySelected = viewModel::onUniversitySelected,
                onOtherUniversitySelected = viewModel::onOtherUniversitySelected,
                onNewUniversityNameChange = viewModel::onNewUniversityNameChange,
                onRetry = viewModel::loadUniversities,
            )

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedButton(
                onClick = {
                    imagePickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                    )
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                enabled = !uiState.isUploadingAvatar,
            ) {
                Icon(Icons.Default.Image, null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    if (uiState.avatarLocalUri.isBlank() && uiState.avatarUrl.isBlank()) {
                        stringResource(R.string.create_sno_add_avatar)
                    } else {
                        stringResource(R.string.create_sno_replace_avatar)
                    },
                )
            }

            if (uiState.avatarLocalUri.isNotBlank() || uiState.avatarUrl.isNotBlank()) {
                Spacer(modifier = Modifier.height(12.dp))
                SnoAvatarPreview(
                    imageUri = uiState.avatarLocalUri.ifBlank { uiState.avatarUrl },
                    isUploading = uiState.isUploadingAvatar,
                    uploaded = uiState.avatarUrl.isNotBlank() || uiState.avatarLocalUri.isNotBlank(),
                    onRemoveClick = viewModel::onAvatarCleared,
                )
            }
            SnoFormField(
                label = stringResource(R.string.create_sno_description),
                value = uiState.description,
                onValueChange = viewModel::onDescriptionChange,
                singleLine = false,
                maxLines = 4,
                keyboardOptions =
                    KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Next,
                    ),
            )

            SnoFormField(
                label = stringResource(R.string.create_sno_category),
                value = uiState.category,
                onValueChange = viewModel::onCategoryChange,
                keyboardOptions =
                    KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Next,
                    ),
            )
            SnoFormField(
                label = stringResource(R.string.create_sno_tags),
                value = uiState.tagsInput,
                onValueChange = viewModel::onTagsChange,
                placeholder = "тег1, тег2",
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            )

            // General error
            if (uiState.error != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(uiState.error!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = viewModel::onCreate,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                shape = RoundedCornerShape(12.dp),
                enabled = !uiState.isCreating && !uiState.duplicateExists && !uiState.isUploadingAvatar,
            ) {
                if (uiState.isCreating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Text(stringResource(R.string.create_sno_submit), fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun UniversitySelector(
    uiState: CreateSnoUiState,
    onSearchQueryChange: (String) -> Unit,
    onUniversitySelected: (University) -> Unit,
    onOtherUniversitySelected: () -> Unit,
    onNewUniversityNameChange: (String) -> Unit,
    onRetry: () -> Unit,
) {
    val filteredUniversities =
        uiState.universities.filter { university ->
            val query = uiState.universitySearchQuery.trim()
            query.isBlank() || university.name.contains(query, ignoreCase = true)
        }
    val showGeneralError = uiState.universityError != null && !uiState.isOtherUniversity

    Column(modifier = Modifier.padding(vertical = 6.dp)) {
        Text(
            text = stringResource(R.string.create_sno_university),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(8.dp))

        OutlinedTextField(
            value = uiState.universitySearchQuery,
            onValueChange = onSearchQueryChange,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .then(rememberBringIntoViewOnFocusModifier()),
            label = { Text(stringResource(R.string.create_sno_university_search)) },
            singleLine = true,
            keyboardOptions =
                KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Next,
                ),
            shape = RoundedCornerShape(12.dp),
            colors =
                OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                ),
        )

        if (uiState.isLoadingUniversities) {
            Row(
                modifier = Modifier.padding(top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.create_sno_university_loading),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (uiState.universitiesError != null) {
            Card(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                shape = RoundedCornerShape(10.dp),
                colors =
                    CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.3f),
                    ),
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = uiState.universitiesError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = onRetry,
                        enabled = !uiState.isLoadingUniversities,
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Text(stringResource(R.string.create_sno_university_retry))
                    }
                }
            }
        }

        filteredUniversities.forEach { university ->
            UniversityOptionButton(
                university = university,
                selected = uiState.selectedUniversityId == university.id,
                onClick = { onUniversitySelected(university) },
            )
        }

        OutlinedButton(
            onClick = onOtherUniversitySelected,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
            shape = RoundedCornerShape(12.dp),
            border =
                BorderStroke(
                    1.dp,
                    if (uiState.isOtherUniversity) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outline.copy(
                            alpha = 0.35f,
                        )
                    },
                ),
            colors =
                ButtonDefaults.outlinedButtonColors(
                    containerColor =
                        if (uiState.isOtherUniversity) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                ),
        ) {
            Text(
                text = stringResource(R.string.create_sno_university_other),
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium,
            )
        }

        if (uiState.isOtherUniversity) {
            SnoFormField(
                label = stringResource(R.string.create_sno_new_university),
                value = uiState.newUniversityName,
                onValueChange = onNewUniversityNameChange,
                errorText = uiState.universityError,
                keyboardOptions =
                    KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Next,
                    ),
            )
        } else if (showGeneralError) {
            Text(
                text = uiState.universityError.orEmpty(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(start = 16.dp, top = 4.dp),
            )
        }
    }
}

@Composable
private fun UniversityOptionButton(
    university: University,
    selected: Boolean,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
        shape = RoundedCornerShape(12.dp),
        border =
            BorderStroke(
                1.dp,
                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
            ),
        colors =
            ButtonDefaults.outlinedButtonColors(
                containerColor =
                    if (selected) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
            ),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = university.name,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium,
            )
            if (university.city.isNotBlank()) {
                Text(
                    text = university.city,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SnoAvatarPreview(
    imageUri: String,
    isUploading: Boolean,
    uploaded: Boolean,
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
            contentDescription = stringResource(R.string.create_sno_avatar_preview),
            modifier =
                Modifier
                    .size(160.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .aspectRatio(1f),
            contentScale = ContentScale.Crop,
            onError = { state ->
                Timber.w(
                    state.result.throwable,
                    "CreateSno: avatar preview load failed",
                )
            },
        )

        Spacer(modifier = Modifier.height(8.dp))

        if (isUploading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.create_sno_uploading_avatar),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
            )
        } else if (uploaded) {
            Text(
                text = stringResource(R.string.create_event_image_ready),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }

        TextButton(
            onClick = onRemoveClick,
            modifier = Modifier.align(Alignment.Start),
            enabled = !isUploading,
        ) {
            Text(stringResource(R.string.create_sno_remove_avatar))
        }
    }
}

@Composable
private fun SnoFormField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    singleLine: Boolean = true,
    maxLines: Int = 1,
    placeholder: String? = null,
    errorText: String? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    Column(modifier = Modifier.padding(vertical = 6.dp)) {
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
            shape = RoundedCornerShape(12.dp),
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
                modifier = Modifier.padding(start = 16.dp, top = 4.dp),
            )
        }
    }
}
