package ru.yasno.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import ru.yasno.app.R
import ru.yasno.app.domain.events.EventCategory
import ru.yasno.app.domain.events.toEventCategory

@Composable
fun eventCategoryLabel(categoryCode: String): String =
    when (categoryCode.toEventCategory()) {
        EventCategory.CONFERENCE -> stringResource(R.string.event_category_conference)
        EventCategory.WEBINAR -> stringResource(R.string.event_category_webinar)
        EventCategory.ROUND_TABLE -> stringResource(R.string.event_category_round_table)
        EventCategory.WORKSHOP -> stringResource(R.string.event_category_workshop)
        EventCategory.OTHER -> stringResource(R.string.event_category_other)
    }
