package ru.yasno.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// ── Brand Colors (from diploma: dark navy bg, green accent, gray secondary) ──
val YasnoDarkNavy = Color(0xFF0D1B2A)
val YasnoDarkSurface = Color(0xFF1B2838)
val YasnoGreen = Color(0xFF00C853)
val YasnoGreenDark = Color(0xFF009624)
val YasnoGray = Color(0xFF8E99A4)
val YasnoGrayLight = Color(0xFFB0BEC5)
val YasnoWhite = Color(0xFFFFFFFF)
val YasnoLightBg = Color(0xFFF5F7FA)
val YasnoLightSurface = Color(0xFFFFFFFF)
val YasnoLightNavy = Color(0xFF1B3A5C)
val YasnoPurple = Color(0xFF7C4DFF)
val YasnoPurpleDark = Color(0xFF651FFF)
val YasnoInputBg = Color(0xFF263242)
val YasnoInputBgLight = Color(0xFFE8ECF0)

// Social brand colors
val YasnoTelegram = Color(0xFF0088CC)
val YasnoVk = Color(0xFF4C75A3)

// Avatar gradient
val YasnoAvatarStart = Color(0xFFE91E63)
val YasnoAvatarEnd = Color(0xFFFF5722)

// Category gradient pairs
val YasnoConferenceStart = Color(0xFF6A1B9A)
val YasnoConferenceEnd = Color(0xFF283593)
val YasnoHackathonStart = Color(0xFF00695C)
val YasnoHackathonEnd = Color(0xFF1B5E20)
val YasnoWebinarStart = Color(0xFF1565C0)
val YasnoWebinarEnd = Color(0xFF0D47A1)
val YasnoRoundTableStart = Color(0xFFC62828)
val YasnoRoundTableEnd = Color(0xFF6A1B9A)
val YasnoMasterclassStart = Color(0xFFE65100)
val YasnoMasterclassEnd = Color(0xFFBF360C)
val YasnoCategoryDefaultStart = Color(0xFF37474F)
val YasnoCategoryDefaultEnd = Color(0xFF263238)

// Error color for non-composable contexts (e.g. remember blocks)
val YasnoError = Color(0xFFB3261E)
val YasnoDanger = Color(0xFFEF5350)
val YasnoWarning = Color(0xFFFFA726)
val YasnoWarningDark = Color(0xFFFFA000)
val YasnoSuccess = Color(0xFF2E7D32)
val YasnoInfo = Color(0xFF42A5F5)

private val DarkColorScheme =
    darkColorScheme(
        primary = YasnoGreen,
        onPrimary = Color.Black,
        primaryContainer = YasnoGreenDark,
        onPrimaryContainer = YasnoWhite,
        secondary = YasnoGray,
        onSecondary = Color.Black,
        secondaryContainer = YasnoDarkSurface,
        onSecondaryContainer = YasnoWhite,
        background = YasnoDarkNavy,
        onBackground = YasnoWhite,
        surface = YasnoDarkSurface,
        onSurface = YasnoWhite,
        surfaceVariant = Color(0xFF253545),
        onSurfaceVariant = YasnoGrayLight,
        tertiary = YasnoPurple,
        onTertiary = YasnoWhite,
        tertiaryContainer = YasnoPurpleDark,
        onTertiaryContainer = YasnoWhite,
        outline = YasnoGray,
    )

private val LightColorScheme =
    lightColorScheme(
        primary = YasnoGreen,
        onPrimary = Color.White,
        primaryContainer = Color(0xFFC8F7C5),
        onPrimaryContainer = Color(0xFF002200),
        secondary = YasnoLightNavy,
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFD6E4F0),
        onSecondaryContainer = Color(0xFF0D1B2A),
        background = YasnoLightBg,
        onBackground = Color(0xFF1C1B1F),
        surface = YasnoLightSurface,
        onSurface = Color(0xFF1C1B1F),
        surfaceVariant = Color(0xFFE7EBF0),
        onSurfaceVariant = Color(0xFF44474E),
        tertiary = YasnoPurple,
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFE8DEF8),
        onTertiaryContainer = Color(0xFF1D192B),
        outline = Color(0xFF74777F),
    )

private val YasnoTypography =
    Typography(
        headlineLarge =
            TextStyle(
                fontWeight = FontWeight.Bold,
                fontSize = 28.sp,
                lineHeight = 36.sp,
            ),
        headlineMedium =
            TextStyle(
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp,
                lineHeight = 32.sp,
            ),
        headlineSmall =
            TextStyle(
                fontWeight = FontWeight.SemiBold,
                fontSize = 20.sp,
                lineHeight = 28.sp,
            ),
        titleLarge =
            TextStyle(
                fontWeight = FontWeight.SemiBold,
                fontSize = 18.sp,
                lineHeight = 24.sp,
            ),
        titleMedium =
            TextStyle(
                fontWeight = FontWeight.Medium,
                fontSize = 16.sp,
                lineHeight = 22.sp,
            ),
        bodyLarge =
            TextStyle(
                fontWeight = FontWeight.Normal,
                fontSize = 16.sp,
                lineHeight = 24.sp,
            ),
        bodyMedium =
            TextStyle(
                fontWeight = FontWeight.Normal,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            ),
        labelLarge =
            TextStyle(
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            ),
        labelMedium =
            TextStyle(
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                lineHeight = 16.sp,
            ),
    )

@Composable
fun YasnoTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme =
        when {
            dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                val context = LocalContext.current
                if (darkTheme) {
                    dynamicDarkColorScheme(context)
                } else {
                    dynamicLightColorScheme(context)
                }
            }
            darkTheme -> DarkColorScheme
            else -> LightColorScheme
        }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = YasnoTypography,
        content = content,
    )
}
