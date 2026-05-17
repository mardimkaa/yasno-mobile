package ru.yasno.app.data.settings

import kotlinx.coroutines.flow.Flow
import ru.yasno.app.data.local.PreferencesManager
import ru.yasno.app.domain.settings.SettingsRepository
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SettingsRepositoryImpl
    @Inject
    constructor(
        private val preferencesManager: PreferencesManager,
    ) : SettingsRepository {
        override var isOnboardingCompleted: Boolean
            get() = preferencesManager.isOnboardingCompleted
            set(value) {
                preferencesManager.isOnboardingCompleted = value
            }

        override var pushNotificationsEnabled: Boolean
            get() = preferencesManager.pushNotificationsEnabled
            set(value) {
                preferencesManager.pushNotificationsEnabled = value
            }

        override var emailNotificationsEnabled: Boolean
            get() = preferencesManager.emailNotificationsEnabled
            set(value) {
                preferencesManager.emailNotificationsEnabled = value
            }

        override var themeMode: Int
            get() = preferencesManager.themeMode
            set(value) {
                preferencesManager.themeMode = value
            }

        override fun observeThemeMode(): Flow<Int> = preferencesManager.themeModeFlow

        override fun clear() = preferencesManager.clear()
    }
