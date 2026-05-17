package ru.yasno.app.domain.settings

import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    var isOnboardingCompleted: Boolean
    var pushNotificationsEnabled: Boolean
    var emailNotificationsEnabled: Boolean
    var themeMode: Int

    fun observeThemeMode(): Flow<Int>

    fun clear()
}
