package ru.yasno.app.ui.screen.sno

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import ru.yasno.app.data.SampleData
import ru.yasno.app.domain.sno.SnoRelationSnapshot
import ru.yasno.app.domain.sno.SnoRelationState
import ru.yasno.app.domain.sno.SnoRole
import ru.yasno.app.ui.preview.DevicePreviews
import ru.yasno.app.ui.theme.YasnoTheme

@DevicePreviews
@Composable
internal fun SnoListContentPreview() {
    YasnoTheme {
        SnoListContent(
            uiState =
                SnoListUiState(
                    filteredSnoList = SampleData.snoList,
                    availableUniversities = SampleData.snoList.map { it.university }.distinct(),
                    availableCategories = SampleData.snoList.mapNotNull { it.category.ifBlank { null } }.distinct(),
                ),
            onSnoClick = {},
        )
    }
}

@DevicePreviews
@Composable
internal fun SnoDetailContentPreview() {
    YasnoTheme {
        SnoDetailContent(
            uiState =
                SnoDetailUiState(
                    sno = SampleData.snoList.first(),
                    relationSnapshot = SnoRelationSnapshot(snoId = "sno-1"),
                    upcomingEvents = SampleData.events.take(2),
                ),
            snackbarHostState = remember { SnackbarHostState() },
            onBackClick = {},
        )
    }
}

@DevicePreviews
@Composable
internal fun SnoDetailContentMemberPreview() {
    YasnoTheme {
        SnoDetailContent(
            uiState =
                SnoDetailUiState(
                    sno = SampleData.snoList.first(),
                    relationSnapshot =
                        SnoRelationSnapshot(
                            snoId = "sno-1",
                            role = SnoRole.MEMBER,
                        ),
                    relationState = SnoRelationState.MEMBER,
                    userRole = SnoRole.MEMBER,
                    upcomingEvents = SampleData.events.take(2),
                ),
            snackbarHostState = remember { SnackbarHostState() },
            onBackClick = {},
        )
    }
}
