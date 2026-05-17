package app.yasno.feature.events.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.yasno.core.domain.model.ApprovalStatus
import app.yasno.core.domain.model.Event
import app.yasno.core.domain.model.EventStatus
import app.yasno.feature.events.viewmodel.EventsListUiState
import org.junit.Rule
import org.junit.Test
import java.time.Instant

/**
 * Smoke tests for EventsListScreen — verifies the events list renders,
 * toolbar actions work, and event cards are clickable.
 *
 * Run: ./gradlew connectedAndroidTest --tests "*EventsListSmokeTest*"
 */
class EventsListSmokeTest {

    @get:Rule
    val composeRule = createComposeRule()

    // ── SMOKE-EVENTS-001: Events list renders with toolbar ─────

    @Test
    fun eventsListScreen_renders_toolbar_and_fab() {
        composeRule.setContent {
            MaterialTheme {
                EventsListScreen(
                    uiState = EventsListUiState(events = testEvents),
                    onEvent = {},
                    onEventClick = {},
                    onSearchClick = {},
                    onCreateClick = {},
                )
            }
        }

        composeRule.onNodeWithText("Мероприятия").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Поиск").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Создать мероприятие").assertIsDisplayed()
    }

    // ── SMOKE-EVENTS-002: Event cards displayed ────────────────

    @Test
    fun eventsListScreen_displays_event_cards() {
        composeRule.setContent {
            MaterialTheme {
                EventsListScreen(
                    uiState = EventsListUiState(events = testEvents),
                    onEvent = {},
                    onEventClick = {},
                    onSearchClick = {},
                    onCreateClick = {},
                )
            }
        }

        composeRule.onNodeWithText("Хакатон «ЯСНО»").assertIsDisplayed()
        composeRule.onNodeWithText("Семинар по ML").assertIsDisplayed()
        composeRule.onNodeWithText("kotlin · android").assertIsDisplayed()
    }

    // ── SMOKE-EVENTS-003: Empty state ──────────────────────────

    @Test
    fun eventsListScreen_empty_shows_placeholder() {
        composeRule.setContent {
            MaterialTheme {
                EventsListScreen(
                    uiState = EventsListUiState(),
                    onEvent = {},
                    onEventClick = {},
                    onSearchClick = {},
                    onCreateClick = {},
                )
            }
        }

        composeRule.onNodeWithText("Нет мероприятий").assertIsDisplayed()
    }

    // ── SMOKE-EVENTS-004: Event card click ─────────────────────

    @Test
    fun eventsListScreen_eventCard_click_triggers_callback() {
        var clickedId = ""

        composeRule.setContent {
            MaterialTheme {
                EventsListScreen(
                    uiState = EventsListUiState(events = testEvents),
                    onEvent = {},
                    onEventClick = { clickedId = it },
                    onSearchClick = {},
                    onCreateClick = {},
                )
            }
        }

        composeRule.onNodeWithText("Хакатон «ЯСНО»").performClick()
        assert(clickedId == "smoke-ev-1") {
            "Expected 'smoke-ev-1', got '$clickedId'"
        }
    }

    // ── SMOKE-EVENTS-005: Search button triggers callback ──────

    @Test
    fun eventsListScreen_searchButton_triggers_callback() {
        var searchClicked = false

        composeRule.setContent {
            MaterialTheme {
                EventsListScreen(
                    uiState = EventsListUiState(events = testEvents),
                    onEvent = {},
                    onEventClick = {},
                    onSearchClick = { searchClicked = true },
                    onCreateClick = {},
                )
            }
        }

        composeRule.onNodeWithContentDescription("Поиск").performClick()
        assert(searchClicked) { "Search callback was not invoked" }
    }

    // ── SMOKE-EVENTS-006: FAB triggers create callback ─────────

    @Test
    fun eventsListScreen_fab_triggers_createCallback() {
        var createClicked = false

        composeRule.setContent {
            MaterialTheme {
                EventsListScreen(
                    uiState = EventsListUiState(events = testEvents),
                    onEvent = {},
                    onEventClick = {},
                    onSearchClick = {},
                    onCreateClick = { createClicked = true },
                )
            }
        }

        composeRule.onNodeWithContentDescription("Создать мероприятие").performClick()
        assert(createClicked) { "Create callback was not invoked" }
    }

    // ── SMOKE-EVENTS-007: Error state with retry ───────────────

    @Test
    fun eventsListScreen_error_shows_retry() {
        composeRule.setContent {
            MaterialTheme {
                EventsListScreen(
                    uiState = EventsListUiState(
                        errorMessage = app.yasno.core.common.UiText.literal("Ошибка загрузки"),
                    ),
                    onEvent = {},
                    onEventClick = {},
                    onSearchClick = {},
                    onCreateClick = {},
                )
            }
        }

        composeRule.onNodeWithText("Ошибка загрузки").assertIsDisplayed()
        composeRule.onNodeWithText("Повторить").assertIsDisplayed()
    }

    // ── Test data ──────────────────────────────────────────────

    companion object {
        private val testEvents = listOf(
            Event(
                id = "smoke-ev-1",
                title = "Хакатон «ЯСНО»",
                description = "Весенний хакатон для студентов",
                startDateTime = Instant.parse("2026-04-15T10:00:00Z"),
                endDateTime = Instant.parse("2026-04-16T18:00:00Z"),
                organizerId = "user-1",
                snoId = "sno-1",
                tags = listOf("kotlin", "android"),
                status = EventStatus.PLANNED,
                approvalStatus = ApprovalStatus.APPROVED,
            ),
            Event(
                id = "smoke-ev-2",
                title = "Семинар по ML",
                description = "Введение в нейронные сети",
                startDateTime = Instant.parse("2026-04-20T14:00:00Z"),
                endDateTime = Instant.parse("2026-04-20T17:00:00Z"),
                organizerId = "user-2",
                snoId = "sno-1",
                tags = listOf("ML"),
                status = EventStatus.PLANNED,
                approvalStatus = ApprovalStatus.APPROVED,
            ),
        )
    }
}
