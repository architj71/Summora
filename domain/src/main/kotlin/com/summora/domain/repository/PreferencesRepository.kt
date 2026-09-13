package com.summora.domain.repository

import com.summora.core.model.AppPreferences
import com.summora.core.model.AppTheme
import com.summora.core.model.DownloadsPreference
import kotlinx.coroutines.flow.Flow

interface PreferencesRepository {
    val preferencesFlow: Flow<AppPreferences>
    suspend fun updateLanguage(language: String)
    suspend fun updateTheme(theme: AppTheme)
    suspend fun updateDownloadsPreference(preference: DownloadsPreference)
    suspend fun updateNotificationsEnabled(enabled: Boolean)
    suspend fun updateOnboardingCompleted(completed: Boolean)
}
