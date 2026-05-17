package ru.yasno.app.ui.screen.sno

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import ru.yasno.app.R
import ru.yasno.app.domain.sno.SnoMembershipRosterEntry
import ru.yasno.app.domain.sno.SnoRole
import ru.yasno.app.ui.components.EmptyState
import ru.yasno.app.ui.components.ErrorState
import ru.yasno.app.ui.components.LoadingState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SnoMembersManagementScreen(
    onBackClick: () -> Unit,
    onOwnershipTransferred: (String) -> Unit = {},
    viewModel: SnoMembersManagementViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var removeCandidate by remember { mutableStateOf<SnoMembershipRosterEntry?>(null) }
    var transferCandidate by remember { mutableStateOf<SnoMembershipRosterEntry?>(null) }

    LaunchedEffect(Unit) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is SnoMembersManagementEffect.ShowMessage -> snackbarHostState.showSnackbar(effect.message)
                is SnoMembersManagementEffect.OwnershipTransferred -> onOwnershipTransferred(effect.message)
            }
        }
    }

    removeCandidate?.let { candidate ->
        AlertDialog(
            onDismissRequest = { removeCandidate = null },
            title = { Text(stringResource(R.string.sno_members_remove_title)) },
            text = { Text(stringResource(R.string.sno_members_remove_message, candidate.displayName)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        removeCandidate = null
                        viewModel.removeMember(candidate)
                    },
                ) {
                    Text(
                        text = stringResource(R.string.sno_members_remove_confirm),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { removeCandidate = null }) {
                    Text(stringResource(R.string.profile_cancel))
                }
            },
        )
    }

    transferCandidate?.let { candidate ->
        AlertDialog(
            onDismissRequest = { transferCandidate = null },
            title = { Text(stringResource(R.string.sno_members_transfer_title)) },
            text = { Text(stringResource(R.string.sno_members_transfer_message, candidate.displayName)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        transferCandidate = null
                        viewModel.transferOwnership(candidate)
                    },
                ) {
                    Text(stringResource(R.string.sno_members_transfer_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { transferCandidate = null }) {
                    Text(stringResource(R.string.profile_cancel))
                }
            },
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.sno_members_manage_title)) },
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
        when {
            uiState.isLoading -> LoadingState(modifier = Modifier.padding(innerPadding))
            uiState.error != null ->
                ErrorState(
                    message = uiState.error!!,
                    onRetry = viewModel::load,
                    modifier = Modifier.padding(innerPadding),
                )
            uiState.entries.isEmpty() ->
                EmptyState(
                    message = stringResource(R.string.sno_members_manage_empty),
                    modifier = Modifier.padding(innerPadding),
                )
            else ->
                SnoMembersManagementContent(
                    uiState = uiState,
                    onApprove = viewModel::approve,
                    onReject = viewModel::reject,
                    onPromote = viewModel::promoteToAdmin,
                    onDemote = viewModel::demoteToMember,
                    onRemove = { removeCandidate = it },
                    onTransfer = { transferCandidate = it },
                    modifier = Modifier.padding(innerPadding),
                )
        }
    }
}

@Composable
private fun SnoMembersManagementContent(
    uiState: SnoMembersManagementUiState,
    onApprove: (SnoMembershipRosterEntry) -> Unit,
    onReject: (SnoMembershipRosterEntry) -> Unit,
    onPromote: (SnoMembershipRosterEntry) -> Unit,
    onDemote: (SnoMembershipRosterEntry) -> Unit,
    onRemove: (SnoMembershipRosterEntry) -> Unit,
    onTransfer: (SnoMembershipRosterEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "applications_header") {
            SectionTitle(
                title = stringResource(R.string.sno_members_applications_title, uiState.pendingApplications.size),
            )
        }

        if (uiState.pendingApplications.isEmpty()) {
            item(key = "applications_empty") {
                EmptyInlineCard(text = stringResource(R.string.sno_members_applications_empty))
            }
        } else {
            items(
                items = uiState.pendingApplications,
                key = { it.membershipId ?: it.userId },
            ) { entry ->
                ApplicationCard(
                    entry = entry,
                    isUpdating = entry.membershipId in uiState.updatingMembershipIds,
                    onApprove = { onApprove(entry) },
                    onReject = { onReject(entry) },
                )
            }
        }

        item(key = "members_header") {
            Spacer(modifier = Modifier.height(8.dp))
            SectionTitle(
                title = stringResource(R.string.sno_members_composition_title, uiState.approvedMembers.size),
            )
        }

        items(
            items = uiState.approvedMembers,
            key = { it.membershipId ?: it.userId },
        ) { entry ->
            MemberCard(
                entry = entry,
                isUpdating = entry.membershipId in uiState.updatingMembershipIds,
                onPromote = { onPromote(entry) },
                onDemote = { onDemote(entry) },
                onRemove = { onRemove(entry) },
                onTransfer = { onTransfer(entry) },
            )
        }

        item { Spacer(modifier = Modifier.height(20.dp)) }
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold,
    )
}

@Composable
private fun EmptyInlineCard(text: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(14.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ApplicationCard(
    entry: SnoMembershipRosterEntry,
    isUpdating: Boolean,
    onApprove: () -> Unit,
    onReject: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            MemberHeader(entry = entry)
            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onReject,
                    enabled = !isUpdating,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    if (isUpdating) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(stringResource(R.string.sno_members_reject))
                    }
                }
                OutlinedButton(
                    onClick = onApprove,
                    enabled = !isUpdating,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    if (isUpdating) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(stringResource(R.string.sno_members_approve))
                    }
                }
            }
        }
    }
}

@Composable
private fun MemberCard(
    entry: SnoMembershipRosterEntry,
    isUpdating: Boolean,
    onPromote: () -> Unit,
    onDemote: () -> Unit,
    onRemove: () -> Unit,
    onTransfer: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors =
            CardDefaults.cardColors(
                containerColor =
                    if (entry.isOwner) {
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
            ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            MemberHeader(entry = entry)
            if (!entry.isOwner && entry.membershipId != null) {
                Spacer(modifier = Modifier.height(12.dp))
                MemberActions(
                    entry = entry,
                    isUpdating = isUpdating,
                    onPromote = onPromote,
                    onDemote = onDemote,
                    onRemove = onRemove,
                    onTransfer = onTransfer,
                )
            }
        }
    }
}

@Composable
private fun MemberActions(
    entry: SnoMembershipRosterEntry,
    isUpdating: Boolean,
    onPromote: () -> Unit,
    onDemote: () -> Unit,
    onRemove: () -> Unit,
    onTransfer: () -> Unit,
) {
    // Layout:
    //   Row 1: [В админы / В участники] [Передать владение]   ← 2 buttons sharing the row
    //   Row 2: [Исключить из СНО]                              ← full-width destructive
    // Short Russian labels were chosen so they fit on a 360-dp screen even at fontScale 1.3.
    // maxLines/Ellipsis is a safety net for accessibility settings, not the primary fix.
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = if (entry.role == SnoRole.ADMIN) onDemote else onPromote,
                enabled = !isUpdating,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
            ) {
                if (isUpdating) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Text(
                        text =
                            if (entry.role == SnoRole.ADMIN) {
                                stringResource(R.string.sno_members_demote_admin)
                            } else {
                                stringResource(R.string.sno_members_promote_admin)
                            },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            OutlinedButton(
                onClick = onTransfer,
                enabled = !isUpdating,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.sno_members_transfer_owner),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        OutlinedButton(
            onClick = onRemove,
            enabled = !isUpdating,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
        ) {
            Text(
                text = stringResource(R.string.sno_members_remove),
                color = MaterialTheme.colorScheme.error,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun MemberHeader(
    entry: SnoMembershipRosterEntry,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Default.Groups,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(modifier = Modifier.size(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.displayName,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = entry.email,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = roleLabel(entry.role, entry.isOwner),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun roleLabel(
    role: SnoRole,
    isOwner: Boolean,
): String =
    when {
        isOwner -> stringResource(R.string.sno_members_role_owner)
        role == SnoRole.ADMIN -> stringResource(R.string.sno_members_role_admin)
        else -> stringResource(R.string.sno_members_role_member)
    }
