package ru.yasno.app.ui.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CardColors
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CardElevation
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import ru.yasno.app.ui.theme.YasnoElevation
import ru.yasno.app.ui.theme.YasnoRadius
import ru.yasno.app.ui.theme.YasnoSpacing

@Composable
fun YasnoSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    horizontalPadding: Dp = YasnoSpacing.space20,
    verticalPadding: Dp = YasnoSpacing.space4,
) {
    Row(
        modifier = modifier.padding(horizontal = horizontalPadding, vertical = verticalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(YasnoSpacing.space20),
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.width(YasnoSpacing.space8))
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}

@Composable
fun yasnoSurfaceCardColors(): CardColors {
    return CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
}

@Composable
fun yasnoSurfaceCardElevation(defaultElevation: Dp = YasnoElevation.level1): CardElevation {
    return CardDefaults.cardElevation(defaultElevation = defaultElevation)
}

@Composable
fun yasnoCardShape(radius: Dp = YasnoRadius.radius12): RoundedCornerShape = RoundedCornerShape(radius)

fun yasnoScreenPadding(
    horizontal: Dp = YasnoSpacing.space20,
    vertical: Dp = YasnoSpacing.space8,
): PaddingValues = PaddingValues(horizontal = horizontal, vertical = vertical)
