package ru.yasno.app.ui.preview

import android.content.res.Configuration
import androidx.compose.ui.tooling.preview.Preview

/**
 * Multi-preview annotation covering the key device/configuration variants.
 * Apply to any @Composable preview function to generate all variants at once.
 */
@Preview(
    name = "Small Phone",
    device = "spec:width=320dp,height=568dp,dpi=320",
    showBackground = true,
)
@Preview(
    name = "Medium Phone",
    device = "spec:width=360dp,height=800dp,dpi=420",
    showBackground = true,
)
@Preview(
    name = "Large Phone",
    device = "spec:width=411dp,height=891dp,dpi=560",
    showBackground = true,
)
@Preview(
    name = "Tablet",
    device = "spec:width=800dp,height=1280dp,dpi=240",
    showBackground = true,
)
@Preview(
    name = "Dark Theme",
    device = "spec:width=360dp,height=800dp,dpi=420",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
    showBackground = true,
)
@Preview(
    name = "Large Font",
    device = "spec:width=360dp,height=800dp,dpi=420",
    fontScale = 1.5f,
    showBackground = true,
)
annotation class DevicePreviews
