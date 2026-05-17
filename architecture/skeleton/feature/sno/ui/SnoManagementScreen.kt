package app.yasno.feature.sno.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.yasno.feature.sno.viewmodel.PendingMember
import app.yasno.feature.sno.viewmodel.SnoManagementEvent
import app.yasno.feature.sno.viewmodel.SnoManagementUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SnoManagementScreen(
    uiState: SnoManagementUiState,
    onEvent: (SnoManagementEvent) -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Управление") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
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
            else -> {
                ManagementContent(
                    uiState = uiState,
                    onEvent = onEvent,
                    modifier = Modifier.padding(padding),
                )
            }
        }
    }
}

@Composable
private fun ManagementContent(
    uiState: SnoManagementUiState,
    onEvent: (SnoManagementEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // ── Summary ──
        item(key = "summary") {
            Column {
                Text(
                    text = uiState.snoName,
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Участников: ${uiState.memberCount}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // ── Error ──
        if (uiState.errorMessage != null) {
            item(key = "error") {
                Text(
                    text = uiState.errorMessage.asString(LocalContext.current),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        // ── Pending requests ──
        item(key = "pending_header") {
            Column {
                Spacer(Modifier.height(8.dp))
                HorizontalDivider()
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Заявки на вступление (${uiState.pendingMembers.size})",
                    style = MaterialTheme.typography.titleSmall,
                )
            }
        }

        if (uiState.pendingMembers.isEmpty()) {
            item(key = "no_pending") {
                Text(
                    text = "Нет заявок",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        items(
            items = uiState.pendingMembers,
            key = { it.membershipId },
        ) { member ->
            PendingMemberCard(
                member = member,
                isProcessing = uiState.processingMembershipId == member.membershipId,
                onApprove = {
                    onEvent(SnoManagementEvent.ApproveMember(member.membershipId))
                },
                onReject = {
                    onEvent(SnoManagementEvent.RejectMember(member.membershipId))
                },
            )
        }
    }
}

@Composable
private fun PendingMemberCard(
    member: PendingMember,
    isProcessing: Boolean,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = member.userName,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = member.userEmail,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (isProcessing) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .height(24.dp)
                        .width(24.dp),
                    strokeWidth = 2.dp,
                )
            } else {
                IconButton(onClick = onApprove) {
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = "Одобрить",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                IconButton(onClick = onReject) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = "Отклонить",
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

// ── Previews ─────────────────────────────────────────────────

@Preview(showBackground = true)
@Composable
private fun SnoManagementScreenPreview() {
    MaterialTheme {
        SnoManagementScreen(
            uiState = SnoManagementUiState(
                isLoading = false,
                snoName = "НОЦ Информатика",
                memberCount = 42,
                pendingMembers = listOf(
                    PendingMember(
                        membershipId = "m-1",
                        userId = "u-1",
                        userName = "Иванов Пётр",
                        userEmail = "ivanov@yasno.ru",
                    ),
                    PendingMember(
                        membershipId = "m-2",
                        userId = "u-2",
                        userName = "Сидорова Анна",
                        userEmail = "sidorova@yasno.ru",
                    ),
                ),
            ),
            onEvent = {},
            onNavigateBack = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun SnoManagementScreenEmptyPreview() {
    MaterialTheme {
        SnoManagementScreen(
            uiState = SnoManagementUiState(
                isLoading = false,
                snoName = "НОЦ Информатика",
                memberCount = 42,
            ),
            onEvent = {},
            onNavigateBack = {},
        )
    }
}
