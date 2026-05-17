package ru.yasno.app.ui.screen.profile

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import ru.yasno.app.domain.settings.SettingsRepository
import ru.yasno.app.testutil.FakeAuthRepository
import ru.yasno.app.testutil.MainDispatcherRule

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun togglesAndTheme_updateRepositoryAndUiState() =
        runTest {
            val settingsRepository = FakeProfileSettingsRepository()
            val viewModel =
                SettingsViewModel(
                    authRepository = FakeAuthRepository(),
                    settingsRepository = settingsRepository,
                )

            viewModel.onPushNotificationsToggle(false)
            viewModel.onEmailNotificationsToggle(true)
            viewModel.onThemeModeChange(ThemeMode.DARK)
            advanceUntilIdle()

            assertThat(settingsRepository.pushNotificationsEnabled).isFalse()
            assertThat(settingsRepository.emailNotificationsEnabled).isTrue()
            assertThat(settingsRepository.themeMode).isEqualTo(ThemeMode.DARK.ordinal)
            assertThat(viewModel.uiState.value.themeMode).isEqualTo(ThemeMode.DARK)
        }

    @Test
    fun onConfirmLogout_logsOutAndEmitsEffect() =
        runTest {
            val authRepository = FakeAuthRepository()
            val viewModel =
                SettingsViewModel(
                    authRepository = authRepository,
                    settingsRepository = FakeProfileSettingsRepository(),
                )

            viewModel.effects.test {
                viewModel.onConfirmLogout()
                advanceUntilIdle()

                assertThat(awaitItem()).isEqualTo(SettingsUiEffect.LoggedOut)
                assertThat(authRepository.isLoggedIn()).isFalse()
                cancelAndIgnoreRemainingEvents()
            }
        }
}

private class FakeProfileSettingsRepository : SettingsRepository {
    private val themeModeState = MutableStateFlow(ThemeMode.SYSTEM.ordinal)

    override var isOnboardingCompleted: Boolean = true
    override var pushNotificationsEnabled: Boolean = true
    override var emailNotificationsEnabled: Boolean = false
    override var themeMode: Int
        get() = themeModeState.value
        set(value) {
            themeModeState.value = value
        }

    override fun observeThemeMode(): Flow<Int> = themeModeState

    override fun clear() = Unit
}
