package app.yasno.feature.home.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.yasno.core.domain.model.ApprovalStatus
import app.yasno.core.domain.model.Event
import app.yasno.core.domain.model.EventStatus
import app.yasno.feature.home.viewmodel.HomeUiState
import org.junit.Rule
import org.junit.Test
import java.time.Instant

/**
 * Smoke tests for HomeScreen — verifies feed rendering, empty/error
 * states, and event click wiring. No Hilt, no real data.
 *
 * Run: ./gradlew connectedAndroidTest --tests "*HomeSmokeTest*"
 */
class HomeSmokeTest {

    @get:Rule
    val composeRule = createComposeRule()

    // ── SMOKE-HOME-001: Home shows loading spinner ─────────────

    @Test
    fun homeScreen_loading_shows_spinner() {
        composeRule.setContent {
            MaterialTheme {
                HomeScreen(
                    uiState = HomeUiState(isLoading = true),
                    onEvent = {},
                    onEventClick = {},
                )
            }
        }

        // Loading state shows CircularProgressIndicator, no "Мероприятия" header
        composeRule.onNodeWithText("Мероприятия").assertDoesNotExist()
    }

    // ── SMOKE-HOME-002: Empty state message ────────────────────

    @Test
    fun homeScreen_empty_shows_placeholder() {
        composeRule.setContent {
            MaterialTheme {
                HomeScreen(
                    uiState = HomeUiState(),
                    onEvent = {},
                    onEventClick = {},
                )
            }
        }

        composeRule.onNodeWithText("Нет мероприятий").assertIsDisplayed()
        composeRule.onNodeWithText("Потяните вниз для обновления").assertIsDisplayed()
    }

    // ── SMOKE-HOME-003: Events feed renders ────────────────────

    @Test
    fun homeScreen_displays_event_feed() {
        composeRule.setContent {
            MaterialTheme {
                HomeScreen(
                    uiState = HomeUiState(events = testEvents),
                    onEvent = {},
                    onEventClick = {},
                )
            }
        }

        composeRule.onNodeWithText("Мероприятия").assertIsDisplayed()
        composeRule.onNodeWithText("Хакатон «ЯСНО»").assertIsDisplayed()
        composeRule.onNodeWithText("Семинар по ML").assertIsDisplayed()
    }

    // ── SMOKE-HOME-004: Featured carousel renders ──────────────

    @Test
    fun homeScreen_displays_featured_carousel() {
        val featured = testEvents.filter { it.bannerImageUrl != null }

        composeRule.setContent {
            MaterialTheme {
                HomeScreen(
                    uiState = HomeUiState(
                        events = testEvents,
                        featuredEvents = featured,
                    ),
                    onEvent = {},
                    onEventClick = {},
                )
            }
        }

        composeRule.onNodeWithText("Избранное").assertIsDisplayed()
    }

    // ── SMOKE-HOME-005: Event click triggers callback ──────────

    @Test
    fun homeScreen_eventCard_click_triggers_callback() {
        var clickedEventId = ""

        composeRule.setContent {
            MaterialTheme {
                HomeScreen(
                    uiState = HomeUiState(events = testEvents),
                    onEvent = {},
                    onEventClick = { clickedEventId = it },
                )
            }
        }

        composeRule.onNodeWithText("Хакатон «ЯСНО»").performClick()
        assert(clickedEventId == "smoke-1") {
            "Expected event id 'smoke-1', got '$clickedEventId'"
        }
    }

    // ── SMOKE-HOME-006: Error state with retry ─────────────────

    @Test
    fun homeScreen_error_shows_retry_button() {
        composeRule.setContent {
            MaterialTheme {
                HomeScreen(
                    uiState = HomeUiState(
                        errorMessage = app.yasno.core.common.UiText.literal(
                            "Ошибка сети",
                        ),
                    ),
                    onEvent = {},
                    onEventClick = {},
                )
            }
        }

        composeRule.onNodeWithText("Ошибка сети").assertIsDisplayed()
        composeRule.onNodeWithText("Повторить").assertIsDisplayed()
    }

    // ── Test data ──────────────────────────────────────────────

    companion object {
        private val testEvents = listOf(
            Event(
                id = "smoke-1",
                title = "Хакатон «ЯСНО»",
                description = "Весенний хакатон для студентов",
                startDateTime = Instant.parse("2026-04-15T10:00:00Z"),
                endDateTime = Instant.parse("2026-04-16T18:00:00Z"),
                organizerId = "user-1",
                snoId = "sno-1",
                tags = listOf("kotlin", "android"),
                bannerImageUrl = "https://example.com/banner.jpg",
                status = EventStatus.PLANNED,
                approvalStatus = ApprovalStatus.APPROVED,
            ),
            Event(
                id = "smoke-2",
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
