package ru.yasno.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ru.yasno.app.R
import ru.yasno.app.domain.social.ActivityEntry
import ru.yasno.app.ui.theme.YasnoRadius
import ru.yasno.app.ui.theme.YasnoSpacing

@Composable
fun ActivityTimelineSection(
    title: String,
    emptyMessage: String,
    entries: List<ActivityEntry>,
    isLoading: Boolean,
    error: String?,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    maxItems: Int = 5,
    onOpenAll: (() -> Unit)? = null,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f),
            )
            if (onOpenAll != null) {
                TextButton(onClick = onOpenAll) {
                    Text(stringResource(R.string.activity_open_all))
                }
            }
        }
        Spacer(modifier = Modifier.size(8.dp))
        Card(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when {
                    isLoading ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                        }

                    error != null -> {
                        Text(
                            text = error,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                        TextButton(onClick = onRetry) {
                            Text(stringResource(R.string.btn_retry))
                        }
                    }

                    entries.isEmpty() ->
                        Text(
                            text = emptyMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f),
                        )

                    else ->
                        entries.take(maxItems).forEachIndexed { index, entry ->
                            ActivityTimelineRow(entry)
                            if (index < entries.take(maxItems).lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                }
            }
        }
    }
}

@Composable
fun ActivityTimelineRow(entry: ActivityEntry) {
    val visual = rememberActivityVisual(entry.type, entry.summary)
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(vertical = YasnoSpacing.space4),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier =
                Modifier
                    .size(36.dp)
                    .background(
                        color = visual.containerColor,
                        shape = RoundedCornerShape(YasnoRadius.radius12),
                    ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = visual.icon,
                contentDescription = null,
                tint = visual.contentColor,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.summary,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            if (entry.actorName.isNotBlank() || entry.createdAt.isNotBlank()) {
                Text(
                    text = listOf(entry.actorName, entry.createdAt).filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private data class ActivityVisual(
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val containerColor: androidx.compose.ui.graphics.Color,
    val contentColor: androidx.compose.ui.graphics.Color,
)

@Composable
private fun rememberActivityVisual(
    type: String,
    summary: String,
): ActivityVisual {
    val source = "$type $summary".uppercase()
    val isWarning =
        listOf("HIDE", "REMOVE", "DELETE", "BAN", "REJECT", "СКРЫ", "УДАЛ", "ОТКЛОН").any { it in source }
    val isSuccess =
        listOf("APPROVE", "JOIN", "REGISTER", "ADD", "CREATE", "PUBLISH", "ОДОБР", "ВСТУП", "ЗАПИС", "ДОБАВ", "ОПУБЛ").any {
            it in source
        }
    val icon =
        when {
            listOf("REGISTER", "APPROVE", "ЗАПИС", "ОДОБР").any { it in source } -> Icons.Default.EventAvailable
            listOf("MEMBER", "JOIN", "PERSON_ADD", "ВСТУП").any { it in source } -> Icons.Default.PersonAdd
            listOf("REMOVE", "DELETE", "УДАЛ").any { it in source } -> Icons.Default.PersonRemove
            listOf("EDIT", "UPDATE", "ИЗМЕН", "ОБНОВ").any { it in source } -> Icons.Default.EditNote
            listOf("HIDE", "СКРЫ").any { it in source } -> Icons.Default.VisibilityOff
            listOf("TRANSFER", "SWAP", "ПЕРЕД").any { it in source } -> Icons.Default.SwapHoriz
            listOf("ADD", "CREATE", "ДОБАВ", "СОЗД").any { it in source } -> Icons.Default.Add
            else -> Icons.Default.EventAvailable
        }
    val containerColor =
        when {
            isWarning -> MaterialTheme.colorScheme.tertiaryContainer
            isSuccess -> MaterialTheme.colorScheme.primaryContainer
            else -> MaterialTheme.colorScheme.surfaceVariant
        }
    val contentColor =
        when {
            isWarning -> MaterialTheme.colorScheme.tertiary
            isSuccess -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }
    return ActivityVisual(icon, containerColor, contentColor)
}
