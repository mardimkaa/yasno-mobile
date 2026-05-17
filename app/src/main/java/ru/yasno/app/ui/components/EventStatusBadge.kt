package ru.yasno.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import ru.yasno.app.R
import ru.yasno.app.domain.events.EventStatus
import ru.yasno.app.ui.theme.YasnoRadius
import ru.yasno.app.ui.theme.YasnoSpacing
import ru.yasno.app.ui.theme.YasnoSuccess

@Composable
fun EventStatusBadge(
    status: EventStatus,
    isPast: Boolean,
    modifier: Modifier = Modifier,
    showPlanned: Boolean = false,
    overlay: Boolean = false,
) {
    if (!showPlanned && status == EventStatus.PLANNED && !isPast) return

    val background =
        when {
            status == EventStatus.CANCELLED ->
                if (overlay) {
                    MaterialTheme.colorScheme.error.copy(alpha = 0.9f)
                } else {
                    MaterialTheme.colorScheme.errorContainer
                }
            status == EventStatus.IN_PROGRESS ->
                if (overlay) {
                    YasnoSuccess.copy(alpha = 0.9f)
                } else {
                    MaterialTheme.colorScheme.primaryContainer
                }
            status == EventStatus.COMPLETED || isPast ->
                if (overlay) {
                    Color.Black.copy(alpha = 0.5f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                }
            status == EventStatus.UNKNOWN ->
                if (overlay) {
                    Color.Black.copy(alpha = 0.45f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                }
            else ->
                if (overlay) {
                    Color.Black.copy(alpha = 0.35f)
                } else {
                    MaterialTheme.colorScheme.secondaryContainer
                }
        }
    val textColor =
        when {
            overlay -> Color.White
            status == EventStatus.CANCELLED -> MaterialTheme.colorScheme.onErrorContainer
            status == EventStatus.IN_PROGRESS -> MaterialTheme.colorScheme.onPrimaryContainer
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }

    Box(
        modifier =
            modifier
                .clip(RoundedCornerShape(YasnoRadius.radius8))
                .background(background)
                .padding(horizontal = YasnoSpacing.space8, vertical = YasnoSpacing.space4),
    ) {
        Text(
            text = eventStatusLabel(status = status, isPast = isPast),
            style = MaterialTheme.typography.labelSmall,
            color = textColor,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
fun eventStatusLabel(
    status: EventStatus,
    isPast: Boolean,
): String =
    when {
        status == EventStatus.CANCELLED -> stringResource(R.string.event_status_cancelled)
        status == EventStatus.IN_PROGRESS -> stringResource(R.string.event_status_in_progress)
        status == EventStatus.COMPLETED || isPast -> stringResource(R.string.event_status_completed)
        status == EventStatus.UNKNOWN -> stringResource(R.string.event_status_unknown)
        else -> stringResource(R.string.event_status_planned)
    }
