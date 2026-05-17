package ru.yasno.app.core.navigation

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import ru.yasno.app.auth.AuthRepository
import ru.yasno.app.domain.settings.SettingsRepository
import javax.inject.Inject

/**
 * Computes the deterministic start destination once at app launch.
 *
 * Launch matrix:
 *
 * | onboardingCompleted | isAuthenticated | startDestination |
 * |---------------------|-----------------|------------------|
 * | false               | *               | ONBOARDING       |
 * | true                | false           | LOGIN            |
 * | true                | true            | HOME             |
 *
 * Both reads are synchronous (SharedPreferences + in-memory StateFlow),
 * so the value is always available before the first NavHost composition —
 * no asynchronous loading required.
 *
 * Scoped to the Activity (hiltViewModel() in YasnoNavHost) so it is
 * created once per process and survives recompositions.
 */
@HiltViewModel
class LaunchViewModel
    @Inject
    constructor(
        settingsRepository: SettingsRepository,
        authRepository: AuthRepository,
    ) : ViewModel() {
        val startDestination: String =
            when {
                !settingsRepository.isOnboardingCompleted -> Routes.ONBOARDING
                !authRepository.isLoggedIn() -> Routes.LOGIN
                else -> Routes.HOME
            }
    }
