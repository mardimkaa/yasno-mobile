package ru.yasno.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import ru.yasno.app.ui.TestTags

/**
 * Smoke test: verifies the app launches without crashing
 * and the login screen is rendered with its key elements.
 *
 * Run: ./gradlew connectedAndroidTest --tests "*AppLaunchSmokeTest*"
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class AppLaunchSmokeTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun app_launches_and_displays_login_screen() {
        // The start destination is the login screen — verify its heading is present
        // using a stable testTag rather than a locale-dependent text match.
        composeRule.onNodeWithTag(TestTags.LOGIN_HEADING).assertIsDisplayed()
    }

    @Test
    fun login_screen_has_email_and_password_fields() {
        composeRule.onNodeWithTag(TestTags.LOGIN_EMAIL_FIELD).assertIsDisplayed()
        composeRule.onNodeWithTag(TestTags.LOGIN_PASSWORD_FIELD).assertIsDisplayed()
    }

    @Test
    fun login_screen_has_login_button() {
        composeRule.onNodeWithTag(TestTags.LOGIN_BUTTON).assertIsDisplayed()
    }

    @Test
    fun app_activity_is_not_null() {
        assertFalse(composeRule.activity.isFinishing)
    }
}
