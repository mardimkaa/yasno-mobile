package ru.yasno.app.ui.screen.events

import androidx.compose.runtime.Composable
import ru.yasno.app.data.SampleData
import ru.yasno.app.domain.events.ApplicationStatus
import ru.yasno.app.ui.preview.DevicePreviews
import ru.yasno.app.ui.theme.YasnoTheme

@DevicePreviews
@Composable
internal fun EventDetailContentPreview() {
    val event = SampleData.events.first()
    val sno = SampleData.snoList.find { it.name == event.snoName }
    YasnoTheme {
        EventDetailContent(
            event = event,
            sno = sno,
            applicationStatus = null,
            isRegistrationLoading = false,
            hasReminder = false,
        )
    }
}

@DevicePreviews
@Composable
internal fun EventDetailRegisteredPreview() {
    val event = SampleData.events.first()
    val sno = SampleData.snoList.find { it.name == event.snoName }
    YasnoTheme {
        EventDetailContent(
            event = event,
            sno = sno,
            applicationStatus = ApplicationStatus.APPROVED,
            hasReminder = true,
        )
    }
}
