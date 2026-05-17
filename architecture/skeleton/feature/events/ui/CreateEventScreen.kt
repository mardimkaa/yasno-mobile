package app.yasno.feature.events.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.yasno.feature.events.viewmodel.CreateEventFormEvent
import app.yasno.feature.events.viewmodel.CreateEventUiEvent
import app.yasno.feature.events.viewmodel.CreateEventUiState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateEventScreen(
    uiState: CreateEventUiState,
    onEvent: (CreateEventFormEvent) -> Unit,
    onNavigateBack: () -> Unit,
    onCreated: () -> Unit,
    events: Flow<CreateEventUiEvent>,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        events.collect { event ->
            when (event) {
                is CreateEventUiEvent.Created -> onCreated()
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Новое мероприятие") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
            )
        },
        modifier = modifier,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Spacer(Modifier.height(8.dp))

            // ── Title ──
            OutlinedTextField(
                value = uiState.title,
                onValueChange = { onEvent(CreateEventFormEvent.TitleChanged(it)) },
                label = { Text("Название") },
                isError = uiState.titleError != null,
                supportingText = uiState.titleError?.let { { Text(it) } },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(
                    onNext = { focusManager.moveFocus(FocusDirection.Down) },
                ),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(8.dp))

            // ── Description ──
            OutlinedTextField(
                value = uiState.description,
                onValueChange = { onEvent(CreateEventFormEvent.DescriptionChanged(it)) },
                label = { Text("Описание") },
                isError = uiState.descriptionError != null,
                supportingText = uiState.descriptionError?.let { { Text(it) } },
                minLines = 3,
                maxLines = 6,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(8.dp))

            // ── Start date ──
            DatePickerField(
                label = "Дата начала",
                selectedInstant = uiState.startDateTime,
                error = uiState.startDateError,
                onDateSelected = { onEvent(CreateEventFormEvent.StartDateChanged(it)) },
            )

            Spacer(Modifier.height(8.dp))

            // ── End date ──
            DatePickerField(
                label = "Дата окончания",
                selectedInstant = uiState.endDateTime,
                error = uiState.endDateError,
                onDateSelected = { onEvent(CreateEventFormEvent.EndDateChanged(it)) },
            )

            Spacer(Modifier.height(8.dp))

            // ── Online toggle ──
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Онлайн", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = uiState.isOnline,
                    onCheckedChange = { onEvent(CreateEventFormEvent.IsOnlineChanged(it)) },
                )
            }

            Spacer(Modifier.height(8.dp))

            // ── Location / Online link ──
            if (uiState.isOnline) {
                OutlinedTextField(
                    value = uiState.onlineLink,
                    onValueChange = { onEvent(CreateEventFormEvent.OnlineLinkChanged(it)) },
                    label = { Text("Ссылка для участия") },
                    isError = uiState.onlineLinkError != null,
                    supportingText = uiState.onlineLinkError?.let { { Text(it) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                OutlinedTextField(
                    value = uiState.location,
                    onValueChange = { onEvent(CreateEventFormEvent.LocationChanged(it)) },
                    label = { Text("Место проведения") },
                    isError = uiState.locationError != null,
                    supportingText = uiState.locationError?.let { { Text(it) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (uiState.errorMessage != null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = uiState.errorMessage.asString(context),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            Spacer(Modifier.height(16.dp))

            // ── Submit ──
            Button(
                onClick = { onEvent(CreateEventFormEvent.Submit) },
                enabled = !uiState.isSubmitting,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (uiState.isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.height(20.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    Text("Создать мероприятие")
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

// ── Date picker component ────────────────────────────────────

private val displayDateFormatter: DateTimeFormatter = DateTimeFormatter
    .ofPattern("d MMMM yyyy")
    .withZone(ZoneId.systemDefault())

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DatePickerField(
    label: String,
    selectedInstant: Instant?,
    error: String?,
    onDateSelected: (Instant) -> Unit,
) {
    var showDialog by remember { mutableStateOf(false) }
    val datePickerState = rememberDatePickerState(
        initialSelectedDateMillis = selectedInstant?.toEpochMilli(),
    )

    OutlinedButton(
        onClick = { showDialog = true },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = if (selectedInstant != null) {
                "$label: ${displayDateFormatter.format(selectedInstant)}"
            } else {
                label
            },
        )
    }

    if (error != null) {
        Text(
            text = error,
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(start = 16.dp, top = 4.dp),
        )
    }

    if (showDialog) {
        DatePickerDialog(
            onDismissRequest = { showDialog = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            onDateSelected(Instant.ofEpochMilli(millis))
                        }
                        showDialog = false
                    },
                ) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDialog = false }) {
                    Text("Отмена")
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

// ── Preview ──────────────────────────────────────────────────

@Preview(showBackground = true)
@Composable
private fun CreateEventScreenPreview() {
    MaterialTheme {
        CreateEventScreen(
            uiState = CreateEventUiState(),
            onEvent = {},
            onNavigateBack = {},
            onCreated = {},
            events = emptyFlow(),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun CreateEventScreenWithErrorsPreview() {
    MaterialTheme {
        CreateEventScreen(
            uiState = CreateEventUiState(
                titleError = "Введите название мероприятия",
                descriptionError = "Введите описание",
                startDateError = "Выберите дату начала",
            ),
            onEvent = {},
            onNavigateBack = {},
            onCreated = {},
            events = emptyFlow(),
        )
    }
}
