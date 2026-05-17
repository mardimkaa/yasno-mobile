package app.yasno.feature.auth.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import app.yasno.core.domain.model.ApprovalStatus
import app.yasno.core.domain.model.Event
import app.yasno.core.domain.model.EventStatus
import app.yasno.feature.auth.viewmodel.AuthUiState
import app.yasno.feature.events.ui.EventsListScreen
import app.yasno.feature.events.viewmodel.EventsListUiState
import app.yasno.feature.home.ui.HomeScreen
import app.yasno.feature.home.viewmodel.HomeUiState
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Rule
import org.junit.Test
import java.time.Instant

/**
 * End-to-end navigation smoke test: Login → Home → Events.
 * Uses a simplified NavHost without Hilt — all data is mocked inline.
 *
 * Run: ./gradlew connectedAndroidTest --tests "*NavigationSmokeTest*"
 */
class NavigationSmokeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun fullFlow_login_to_home_to_events() {
        composeRule.setContent {
            MaterialTheme {
                val navController = rememberNavController()

                NavHost(navController, startDestination = "login") {
                    composable("login") {
                        LoginScreen(
                            uiState = AuthUiState(),
                            events = emptyFlow(),
                            onEmailChange = {},
                            onPasswordChange = {},
                            onLoginClick = {
                                navController.navigate("home") {
                                    popUpTo("login") { inclusive = true }
                                }
                            },
                            onGoogleSignInResult = {},
                            onNavigateToSignUp = {},
                            onNavigateToAdminLogin = {},
                            onNavigateToHome = {
                                navController.navigate("home") {
                                    popUpTo("login") { inclusive = true }
                                }
                            },
                            onClearError = {},
                        )
                    }

                    composable("home") {
                        HomeScreen(
                            uiState = HomeUiState(events = testEvents),
                            onEvent = {},
                            onEventClick = {
                                navController.navigate("events")
                            },
                        )
                    }

                    composable("events") {
                        EventsListScreen(
                            uiState = EventsListUiState(events = testEvents),
                            onEvent = {},
                            onEventClick = {},
                            onSearchClick = {},
                            onCreateClick = {},
                        )
                    }
                }
            }
        }

        // Step 1: Login screen is visible
        composeRule.onNodeWithText("ЯСНО").assertIsDisplayed()
        composeRule.onNodeWithText("Войти").assertIsDisplayed()

        // Step 2: Tap "Войти" → navigate to Home
        composeRule.onNodeWithText("Войти").performClick()
        composeRule.waitForIdle()

        // Step 3: Home screen shows events feed
        composeRule.onNodeWithText("Мероприятия").assertIsDisplayed()
        composeRule.onNodeWithText("Хакатон «ЯСНО»").assertIsDisplayed()

        // Step 4: Tap event card → navigate to Events list
        composeRule.onNodeWithText("Хакатон «ЯСНО»").performClick()
        composeRule.waitForIdle()

        // Step 5: Events list screen shows toolbar + event cards
        composeRule.onNodeWithText("Мероприятия").assertIsDisplayed()
        composeRule.onNodeWithText("Семинар по ML").assertIsDisplayed()
    }

    companion object {
        private val testEvents = listOf(
            Event(
                id = "nav-1",
                title = "Хакатон «ЯСНО»",
                description = "Весенний хакатон",
                startDateTime = Instant.parse("2026-04-15T10:00:00Z"),
                endDateTime = Instant.parse("2026-04-16T18:00:00Z"),
                organizerId = "user-1",
                snoId = "sno-1",
                tags = listOf("kotlin"),
                status = EventStatus.PLANNED,
                approvalStatus = ApprovalStatus.APPROVED,
            ),
            Event(
                id = "nav-2",
                title = "Семинар по ML",
                startDateTime = Instant.parse("2026-04-20T14:00:00Z"),
                endDateTime = Instant.parse("2026-04-20T17:00:00Z"),
                organizerId = "user-2",
                snoId = "sno-1",
                status = EventStatus.PLANNED,
                approvalStatus = ApprovalStatus.APPROVED,
            ),
        )
    }
}
