package app.yasno.feature.sno.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.yasno.core.domain.model.ApplicationStatus
import app.yasno.core.domain.model.ApprovalStatus
import app.yasno.core.domain.model.Event
import app.yasno.core.domain.model.EventStatus
import app.yasno.core.domain.model.Sno
import app.yasno.core.domain.model.SocialLink
import app.yasno.feature.sno.viewmodel.SnoProfileEvent
import app.yasno.feature.sno.viewmodel.SnoProfileUiState
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SnoProfileScreen(
    uiState: SnoProfileUiState,
    onEvent: (SnoProfileEvent) -> Unit,
    onNavigateBack: () -> Unit,
    onManageClick: (String) -> Unit,
    onEventClick: (String) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(uiState.sno?.fullName ?: "НОЦ") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
                actions = {
                    if (uiState.canManage && uiState.sno != null) {
                        IconButton(onClick = { onManageClick(uiState.sno.id) }) {
                            Icon(Icons.Filled.Settings, contentDescription = "Управление")
                        }
                    }
                },
            )
        },
        modifier = modifier,
    ) { padding ->
        when {
            uiState.isLoading -> {
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }
            uiState.errorMessage != null && uiState.sno == null -> {
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = uiState.errorMessage.asString(LocalContext.current),
                            color = MaterialTheme.colorScheme.error,
                        )
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = onRetry) { Text("Повторить") }
                    }
                }
            }
            uiState.sno != null -> {
                SnoProfileContent(
                    uiState = uiState,
                    onEvent = onEvent,
                    onManageClick = onManageClick,
                    onEventClick = onEventClick,
                    modifier = Modifier.padding(padding),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SnoProfileContent(
    uiState: SnoProfileUiState,
    onEvent: (SnoProfileEvent) -> Unit,
    onManageClick: (String) -> Unit,
    onEventClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sno = uiState.sno!!

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // ── Header ──
        item(key = "header") {
            Column {
                Text(
                    text = sno.fullName,
                    style = MaterialTheme.typography.headlineSmall,
                )

                Spacer(Modifier.height(4.dp))

                Row {
                    Text(
                        text = "${sno.memberCount} участников",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(16.dp))
                    Text(
                        text = "${sno.eventCount} мероприятий",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // ── Description ──
        sno.description?.let { desc ->
            item(key = "description") {
                Column {
                    Spacer(Modifier.height(8.dp))
                    Text(text = desc, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        // ── Social links ──
        if (sno.socialLinks.isNotEmpty()) {
            item(key = "social") {
                Column {
                    Spacer(Modifier.height(4.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        sno.socialLinks.forEach { link ->
                            AssistChip(
                                onClick = { /* open URL */ },
                                label = { Text(link.platform) },
                            )
                        }
                    }
                }
            }
        }

        // ── Membership action (user view) ──
        if (!uiState.canManage) {
            item(key = "membership") {
                Column {
                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider()
                    Spacer(Modifier.height(8.dp))
                    MembershipSection(
                        status = uiState.membershipStatus,
                        isLoading = uiState.isMembershipLoading,
                        onRequest = { onEvent(SnoProfileEvent.RequestMembership) },
                    )
                }
            }
        }

        // ── Management button (admin/head view) ──
        if (uiState.canManage) {
            item(key = "manage_button") {
                Column {
                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider()
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { onManageClick(sno.id) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Filled.Settings, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Управление участниками")
                    }
                }
            }
        }

        // ── Events section ──
        if (uiState.events.isNotEmpty()) {
            item(key = "events_header") {
                Column {
                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider()
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Мероприятия НОЦ",
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
            }

            items(items = uiState.events, key = { "event-${it.id}" }) { event ->
                SnoEventCard(
                    event = event,
                    onClick = { onEventClick(event.id) },
                )
            }
        }
    }
}

// ── Membership section ───────────────────────────────────────

@Composable
private fun MembershipSection(
    status: ApplicationStatus?,
    isLoading: Boolean,
    onRequest: () -> Unit,
) {
    when (status) {
        null -> {
            Button(
                onClick = onRequest,
                enabled = !isLoading,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.height(20.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    Text("Подать заявку на вступление")
                }
            }
        }
        ApplicationStatus.PENDING -> {
            OutlinedButton(
                onClick = {},
                enabled = false,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Заявка на рассмотрении")
            }
        }
        ApplicationStatus.APPROVED -> {
            OutlinedButton(
                onClick = {},
                enabled = false,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Вы участник НОЦ")
            }
        }
        ApplicationStatus.REJECTED -> {
            Column {
                Text(
                    text = "Заявка отклонена",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = onRequest,
                    enabled = !isLoading,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Подать заявку повторно")
                }
            }
        }
    }
}

// ── Event card ───────────────────────────────────────────────

@Composable
private fun SnoEventCard(
    event: Event,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = event.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = snoDateFormatter.format(event.startDateTime),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private val snoDateFormatter: DateTimeFormatter = DateTimeFormatter
    .ofPattern("d MMMM yyyy, HH:mm")
    .withZone(ZoneId.systemDefault())

// ── Previews ─────────────────────────────────────────────────

private val previewSno = Sno(
    id = "sno-1",
    fullName = "НОЦ Информатика",
    description = "Научно-образовательный центр по информатике и вычислительной технике",
    universityId = "uni-1",
    headId = "user-2",
    socialLinks = listOf(
        SocialLink("telegram", "https://t.me/noc_info"),
        SocialLink("vk", "https://vk.com/noc_info"),
    ),
    memberCount = 42,
    eventCount = 8,
)

private val previewEvents = listOf(
    Event(
        id = "e-1",
        title = "Хакатон 2026",
        startDateTime = Instant.parse("2026-04-15T10:00:00Z"),
        endDateTime = Instant.parse("2026-04-16T18:00:00Z"),
        organizerId = "user-2",
        snoId = "sno-1",
        status = EventStatus.PLANNED,
        approvalStatus = ApprovalStatus.APPROVED,
    ),
    Event(
        id = "e-2",
        title = "Семинар по ML",
        startDateTime = Instant.parse("2026-04-20T14:00:00Z"),
        endDateTime = Instant.parse("2026-04-20T17:00:00Z"),
        organizerId = "user-2",
        snoId = "sno-1",
        status = EventStatus.PLANNED,
        approvalStatus = ApprovalStatus.APPROVED,
    ),
)

@Preview(showBackground = true)
@Composable
private fun SnoProfileScreenUserPreview() {
    MaterialTheme {
        SnoProfileScreen(
            uiState = SnoProfileUiState(
                sno = previewSno,
                events = previewEvents,
                canManage = false,
                membershipStatus = null,
            ),
            onEvent = {},
            onNavigateBack = {},
            onManageClick = {},
            onEventClick = {},
            onRetry = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun SnoProfileScreenAdminPreview() {
    MaterialTheme {
        SnoProfileScreen(
            uiState = SnoProfileUiState(
                sno = previewSno,
                events = previewEvents,
                canManage = true,
                isAdmin = true,
            ),
            onEvent = {},
            onNavigateBack = {},
            onManageClick = {},
            onEventClick = {},
            onRetry = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun SnoProfileScreenMemberPreview() {
    MaterialTheme {
        SnoProfileScreen(
            uiState = SnoProfileUiState(
                sno = previewSno,
                events = previewEvents,
                canManage = false,
                membershipStatus = ApplicationStatus.APPROVED,
            ),
            onEvent = {},
            onNavigateBack = {},
            onManageClick = {},
            onEventClick = {},
            onRetry = {},
        )
    }
}
