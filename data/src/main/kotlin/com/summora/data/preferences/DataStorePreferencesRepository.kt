package com.summora.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.summora.core.model.AppPreferences
import com.summora.core.model.AppTheme
import com.summora.core.model.DownloadsPreference
import com.summora.domain.repository.PreferencesRepository
import com.summora.domain.review.ReadingProgress
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

@Singleton
class DataStorePreferencesRepository @Inject constructor(
    @ApplicationContext private val context: Context
) : PreferencesRepository {

    private object PreferencesKeys {
        val LANGUAGE = stringPreferencesKey("language")
        val THEME = stringPreferencesKey("theme")
        val DOWNLOADS_PREF = stringPreferencesKey("downloads_pref")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val FINISHED_SUMMARY_IDS = stringSetPreferencesKey("finished_summary_ids")
        val FINISHED_SUMMARY_DAYS = stringSetPreferencesKey("finished_summary_days")
        val LAST_REVIEW_PROMPT_AT = longPreferencesKey("last_review_prompt_at")
        /** Newline-separated, newest first (a string set would lose the order). */
        val RECENT_SEARCHES = stringPreferencesKey("recent_searches")
        /** Newline-separated, newest first; unlike FINISHED_SUMMARY_IDS it keeps the latest ones. */
        val RECENTLY_FINISHED_IDS = stringPreferencesKey("recently_finished_ids")
    }

    override val preferencesFlow: Flow<AppPreferences> = context.dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { preferences ->
            AppPreferences(
                language = preferences[PreferencesKeys.LANGUAGE] ?: "English",
                theme = AppTheme.valueOf(preferences[PreferencesKeys.THEME] ?: AppTheme.SYSTEM.name),
                downloadsPreference = DownloadsPreference.valueOf(
                    preferences[PreferencesKeys.DOWNLOADS_PREF] ?: DownloadsPreference.WIFI_ONLY.name
                ),
                notificationsEnabled = preferences[PreferencesKeys.NOTIFICATIONS_ENABLED] ?: true,
                onboardingCompleted = preferences[PreferencesKeys.ONBOARDING_COMPLETED] ?: false
            )
        }

    override suspend fun updateLanguage(language: String) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.LANGUAGE] = language
        }
    }

    override suspend fun updateTheme(theme: AppTheme) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.THEME] = theme.name
        }
    }

    override suspend fun updateDownloadsPreference(preference: DownloadsPreference) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.DOWNLOADS_PREF] = preference.name
        }
    }

    override suspend fun updateNotificationsEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.NOTIFICATIONS_ENABLED] = enabled
        }
    }

    override suspend fun updateOnboardingCompleted(completed: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.ONBOARDING_COMPLETED] = completed
        }
    }

    override suspend fun recordFinishedSummary(podcastId: String, epochDay: Long): ReadingProgress {
        var progress = ReadingProgress(0, 0)
        context.dataStore.edit { preferences ->
            val ids = preferences[PreferencesKeys.FINISHED_SUMMARY_IDS].orEmpty().addCapped(podcastId)
            val days = preferences[PreferencesKeys.FINISHED_SUMMARY_DAYS].orEmpty().addCapped(epochDay.toString())
            preferences[PreferencesKeys.FINISHED_SUMMARY_IDS] = ids
            preferences[PreferencesKeys.FINISHED_SUMMARY_DAYS] = days
            val recent = preferences[PreferencesKeys.RECENTLY_FINISHED_IDS].toSearchList()
            preferences[PreferencesKeys.RECENTLY_FINISHED_IDS] =
                (listOf(podcastId) + recent.filterNot { it == podcastId })
                    .take(MAX_RECENTLY_FINISHED)
                    .joinToString("\n")
            progress = ReadingProgress(finishedSummaries = ids.size, activeDays = days.size)
        }
        return progress
    }

    /** Only small counts matter for the rating prompt, so the sets stop growing at a cap. */
    private fun Set<String>.addCapped(value: String): Set<String> =
        if (size >= MAX_TRACKED_READING_ENTRIES || value in this) this else this + value

    override suspend fun getLastReviewPromptAt(): Long {
        val preferences = context.dataStore.data
            .catch { exception -> if (exception is IOException) emit(emptyPreferences()) else throw exception }
            .first()
        return preferences[PreferencesKeys.LAST_REVIEW_PROMPT_AT] ?: 0L
    }

    override suspend fun setLastReviewPromptAt(epochMillis: Long) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.LAST_REVIEW_PROMPT_AT] = epochMillis
        }
    }

    override val recentlyFinishedIdsFlow: Flow<Set<String>> = context.dataStore.data
        .catch { exception -> if (exception is IOException) emit(emptyPreferences()) else throw exception }
        .map { preferences -> preferences[PreferencesKeys.RECENTLY_FINISHED_IDS].toSearchList().toSet() }

    override val recentSearchesFlow: Flow<List<String>> = context.dataStore.data
        .catch { exception -> if (exception is IOException) emit(emptyPreferences()) else throw exception }
        .map { preferences -> preferences[PreferencesKeys.RECENT_SEARCHES].toSearchList() }

    override suspend fun addRecentSearch(query: String) {
        val clean = query.trim().replace('\n', ' ')
        if (clean.isEmpty()) return
        editRecentSearches { searches ->
            (listOf(clean) + searches.filterNot { it.equals(clean, ignoreCase = true) }).take(MAX_RECENT_SEARCHES)
        }
    }

    override suspend fun removeRecentSearch(query: String) {
        editRecentSearches { searches -> searches.filterNot { it == query } }
    }

    override suspend fun clearRecentSearches() {
        context.dataStore.edit { preferences -> preferences.remove(PreferencesKeys.RECENT_SEARCHES) }
    }

    private suspend fun editRecentSearches(change: (List<String>) -> List<String>) {
        context.dataStore.edit { preferences ->
            val updated = change(preferences[PreferencesKeys.RECENT_SEARCHES].toSearchList())
            if (updated.isEmpty()) {
                preferences.remove(PreferencesKeys.RECENT_SEARCHES)
            } else {
                preferences[PreferencesKeys.RECENT_SEARCHES] = updated.joinToString("\n")
            }
        }
    }

    private fun String?.toSearchList(): List<String> =
        this?.split('\n')?.filter { it.isNotBlank() }.orEmpty()

    private companion object {
        const val MAX_TRACKED_READING_ENTRIES = 20
        const val MAX_RECENT_SEARCHES = 6
        const val MAX_RECENTLY_FINISHED = 50
    }
}
