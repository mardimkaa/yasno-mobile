package ru.yasno.app.ui.components

import androidx.compose.runtime.Composable
import ru.yasno.app.ui.preview.DevicePreviews
import ru.yasno.app.ui.theme.YasnoTheme

@DevicePreviews
@Composable
internal fun LoadingStatePreview() {
    YasnoTheme {
        LoadingState()
    }
}

@DevicePreviews
@Composable
internal fun ErrorStatePreview() {
    YasnoTheme {
        ErrorState(
            message = "Не удалось загрузить данные. Проверьте подключение к интернету.",
            onRetry = {},
        )
    }
}

@DevicePreviews
@Composable
internal fun EmptyStatePreview() {
    YasnoTheme {
        EmptyState(
            message = "Здесь пока ничего нет",
            onRetry = {},
        )
    }
}

@DevicePreviews
@Composable
internal fun EmptyStateNoRetryPreview() {
    YasnoTheme {
        EmptyState(message = "Нет доступных мероприятий")
    }
}
