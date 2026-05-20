package ru.yasno.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.yasno.app.R

// ── Brand + design-system colors from end_design/colors_and_type.css ──
val YasnoDarkNavy = Color(0xFF0D1B2A)
val YasnoDarkSurface = Color(0xFF142233)
val YasnoDarkSurface1 = Color(0xFF1B2D43)
val YasnoDarkSurface2 = Color(0xFF233954)
val YasnoDarkSurface3 = Color(0xFF2B4566)
val YasnoGreen = Color(0xFF00C853)
val YasnoGreenDark = Color(0xFF00A845)
val YasnoGreenDarkTheme = Color(0xFF00D45B)
val YasnoGray = Color(0xFF98A6B8)
val YasnoGrayLight = Color(0xFFECF1F7)
val YasnoWhite = Color(0xFFFFFFFF)
val YasnoLightBg = Color(0xFFF4F7FB)
val YasnoLightSurface = Color(0xFFFFFFFF)
val YasnoLightNavy = Color(0xFF1B3A5C)
val YasnoPurple = Color(0xFF1B3A5C)
val YasnoPurpleDark = Color(0xFF20406A)
val YasnoInputBg = YasnoDarkSurface2
val YasnoInputBgLight = Color(0xFFEEF2F8)

// Social brand colors
val YasnoTelegram = Color(0xFF0088CC)
val YasnoVk = Color(0xFF4C75A3)

// Avatar gradient
val YasnoAvatarStart = Color(0xFFE91E63)
val YasnoAvatarEnd = Color(0xFFFF5722)

// Category gradient pairs
val YasnoConferenceStart = Color(0xFF6E5BFF)
val YasnoConferenceEnd = Color(0xFF3B7BFF)
val YasnoHackathonStart = Color(0xFF00B894)
val YasnoHackathonEnd = Color(0xFF00D4A5)
val YasnoWebinarStart = Color(0xFF2A6FDB)
val YasnoWebinarEnd = Color(0xFF4FB3FF)
val YasnoRoundTableStart = Color(0xFFE45A6F)
val YasnoRoundTableEnd = Color(0xFFB23E7C)
val YasnoMasterclassStart = Color(0xFFFFA726)
val YasnoMasterclassEnd = Color(0xFFFF7043)
val YasnoCategoryDefaultStart = Color(0xFF2B4566)
val YasnoCategoryDefaultEnd = Color(0xFF142233)

// Error color for non-composable contexts (e.g. remember blocks)
val YasnoError = Color(0xFFB3261E)
val YasnoDanger = Color(0xFFFF7B73)
val YasnoWarning = Color(0xFFFFB95C)
val YasnoWarningDark = Color(0xFFB8580E)
val YasnoSuccess = YasnoGreenDark
val YasnoInfo = Color(0xFF4FB3FF)

private val GolosTextFamily =
    FontFamily(
        Font(R.font.golos_text_regular, FontWeight.Normal),
        Font(R.font.golos_text_medium, FontWeight.Medium),
        Font(R.font.golos_text_semibold, FontWeight.SemiBold),
        Font(R.font.golos_text_bold, FontWeight.Bold),
    )

private val DarkColorScheme =
    darkColorScheme(
        primary = YasnoGreenDarkTheme,
        onPrimary = Color(0xFF062012),
        primaryContainer = Color(0xFF103E26),
        onPrimaryContainer = Color(0xFFB6F3CC),
        secondary = Color(0xFF88B0E5),
        onSecondary = Color(0xFF062012),
        secondaryContainer = Color(0xFF20406A),
        onSecondaryContainer = Color(0xFFD4E5FA),
        background = YasnoDarkNavy,
        onBackground = Color(0xFFECF1F7),
        surface = YasnoDarkSurface1,
        onSurface = Color(0xFFECF1F7),
        surfaceVariant = YasnoDarkSurface2,
        onSurfaceVariant = Color(0xFF98A6B8),
        tertiary = Color(0xFF88B0E5),
        onTertiary = Color(0xFF062012),
        tertiaryContainer = YasnoDarkSurface3,
        onTertiaryContainer = Color(0xFFD4E5FA),
        error = Color(0xFFFF7B73),
        onError = Color(0xFF2B0B08),
        errorContainer = Color(0xFF4A1815),
        onErrorContainer = Color(0xFFFFD7D2),
        outline = Color(0xFF324963),
        outlineVariant = Color(0xFF243A55),
        scrim = Color(0xFF040A12),
    )

private val LightColorScheme =
    lightColorScheme(
        primary = YasnoGreenDark,
        onPrimary = Color.White,
        primaryContainer = Color(0xFFC7F4D8),
        onPrimaryContainer = Color(0xFF003317),
        secondary = YasnoLightNavy,
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFDCE7F6),
        onSecondaryContainer = Color(0xFF0B1E33),
        background = YasnoLightBg,
        onBackground = Color(0xFF0E1B2C),
        surface = YasnoLightSurface,
        onSurface = Color(0xFF0E1B2C),
        surfaceVariant = Color(0xFFEEF2F8),
        onSurfaceVariant = Color(0xFF5A6B82),
        tertiary = YasnoLightNavy,
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFDCE7F6),
        onTertiaryContainer = Color(0xFF0B1E33),
        error = Color(0xFFB3261E),
        onError = Color.White,
        errorContainer = Color(0xFFFBE0DE),
        onErrorContainer = Color(0xFF4F1311),
        outline = Color(0xFFC7D1DE),
        outlineVariant = Color(0xFFE4EAF2),
        scrim = Color(0xFF14233C),
    )

private val YasnoTypography =
    Typography(
        headlineLarge =
            TextStyle(
                fontFamily = GolosTextFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 32.sp,
                lineHeight = 40.sp,
            ),
        headlineMedium =
            TextStyle(
                fontFamily = GolosTextFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 26.sp,
                lineHeight = 34.sp,
            ),
        headlineSmall =
            TextStyle(
                fontFamily = GolosTextFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 22.sp,
                lineHeight = 28.sp,
            ),
        titleLarge =
            TextStyle(
                fontFamily = GolosTextFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 18.sp,
                lineHeight = 24.sp,
            ),
        titleMedium =
            TextStyle(
                fontFamily = GolosTextFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp,
                lineHeight = 22.sp,
            ),
        titleSmall =
            TextStyle(
                fontFamily = GolosTextFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            ),
        bodyLarge =
            TextStyle(
                fontFamily = GolosTextFamily,
                fontWeight = FontWeight.Normal,
                fontSize = 16.sp,
                lineHeight = 24.sp,
            ),
        bodyMedium =
            TextStyle(
                fontFamily = GolosTextFamily,
                fontWeight = FontWeight.Normal,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            ),
        labelLarge =
            TextStyle(
                fontFamily = GolosTextFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            ),
        labelMedium =
            TextStyle(
                fontFamily = GolosTextFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                lineHeight = 16.sp,
            ),
        labelSmall =
            TextStyle(
                fontFamily = GolosTextFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp,
                lineHeight = 14.sp,
            ),
    )

private val YasnoShapes =
    Shapes(
        extraSmall = RoundedCornerShape(4.dp),
        small = RoundedCornerShape(8.dp),
        medium = RoundedCornerShape(12.dp),
        large = RoundedCornerShape(16.dp),
        extraLarge = RoundedCornerShape(24.dp),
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
        shapes = YasnoShapes,
        content = content,
    )
}
