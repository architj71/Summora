package com.summora.domain.repository

import com.summora.core.model.AppPreferences
import com.summora.core.model.AppTheme
import com.summora.core.model.DownloadsPreference
import com.summora.domain.review.ReadingProgress
import kotlinx.coroutines.flow.Flow

interface PreferencesRepository {
    val preferencesFlow: Flow<AppPreferences>
    suspend fun updateLanguage(language: String)
    suspend fun updateTheme(theme: AppTheme)
    suspend fun updateDownloadsPreference(preference: DownloadsPreference)
    suspend fun updateNotificationsEnabled(enabled: Boolean)
    suspend fun updateOnboardingCompleted(completed: Boolean)

    /**
     * Records that [podcastId] was read to the end on [epochDay] (days since 1970 in the
     * device's time zone) and returns the reading progress on this device so far.
     */
    suspend fun recordFinishedSummary(podcastId: String, epochDay: Long): ReadingProgress
    /** When the rating prompt was last requested (epoch millis), or 0 if never. */
    suspend fun getLastReviewPromptAt(): Long
    suspend fun setLastReviewPromptAt(epochMillis: Long)

    /** Summaries read to the end on this device (the most recent ones), for Continue Reading. */
    val recentlyFinishedIdsFlow: Flow<Set<String>>

    /** This device's recent searches, newest first. */
    val recentSearchesFlow: Flow<List<String>>
    /** Moves [query] to the top of the recent searches (case-insensitive, no duplicates). */
    suspend fun addRecentSearch(query: String)
    suspend fun removeRecentSearch(query: String)
    suspend fun clearRecentSearches()
}
