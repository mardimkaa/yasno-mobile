package ru.yasno.app.ui.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardColors
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CardElevation
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextAlign
import ru.yasno.app.ui.theme.YasnoElevation
import ru.yasno.app.ui.theme.YasnoGreen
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
fun yasnoSurfaceCardElevation(defaultElevation: Dp = YasnoElevation.level0): CardElevation {
    return CardDefaults.cardElevation(defaultElevation = defaultElevation)
}

@Composable
fun yasnoCardShape(radius: Dp = YasnoRadius.radius16): RoundedCornerShape = RoundedCornerShape(radius)

fun yasnoScreenPadding(
    horizontal: Dp = YasnoSpacing.space16,
    vertical: Dp = YasnoSpacing.space8,
): PaddingValues = PaddingValues(horizontal = horizontal, vertical = vertical)

@Composable
fun YasnoCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier,
        shape = yasnoCardShape(),
        colors = yasnoSurfaceCardColors(),
        elevation = yasnoSurfaceCardElevation(),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        content = content,
    )
}

@Composable
fun YasnoLogoMark(
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
) {
    Box(
        modifier =
            modifier
                .size(size)
                .background(
                    color = YasnoGreen,
                    shape = RoundedCornerShape(size * 0.25f),
                ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "Я",
            style = MaterialTheme.typography.headlineLarge,
            color = Color(0xFF062012),
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
    }
}
