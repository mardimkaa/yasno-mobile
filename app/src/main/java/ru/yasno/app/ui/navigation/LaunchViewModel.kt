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
 * | onboardingCompleted | isAuthenticated | profileCompleted | startDestination |
 * |---------------------|-----------------|------------------|------------------|
 * | false               | *               | *                | ONBOARDING       |
 * | true                | false           | *                | LOGIN            |
 * | true                | true            | false            | PROFILE_SETUP    |
 * | true                | true            | true             | HOME             |
 *
 * All reads are synchronous (SharedPreferences), so the value is always available
 * before the first NavHost composition — no asynchronous loading required.
 * The profile-completed flag is cached from the last server response so a user
 * who registered via Google/VK and closed the app before finishing onboarding
 * is routed back to ProfileSetup on the next launch.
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
                !authRepository.isProfileCompleted() -> Routes.PROFILE_SETUP
                else -> Routes.HOME
            }
    }
