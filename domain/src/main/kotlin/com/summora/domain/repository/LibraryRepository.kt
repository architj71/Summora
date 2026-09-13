package com.summora.domain.repository

import com.summora.core.common.AppResult
import com.summora.core.model.Creator
import com.summora.core.model.FollowingCreator
import com.summora.core.model.HistoryPodcast
import com.summora.core.model.Podcast
import com.summora.core.model.SavedPodcast
import kotlinx.coroutines.flow.Flow

interface LibraryRepository {
    // Saved Podcasts
    fun observeSavedPodcasts(): Flow<AppResult<List<SavedPodcast>>>
    suspend fun toggleSavedPodcast(podcast: Podcast, isCurrentlySaved: Boolean)
    fun isPodcastSaved(podcastId: String): Flow<Boolean>

    // History
    fun observeHistory(): Flow<AppResult<List<HistoryPodcast>>>
    fun observeContinueReading(limit: Int = 10): Flow<AppResult<List<HistoryPodcast>>>
    suspend fun addToHistory(podcast: Podcast)
    suspend fun clearHistory()
    suspend fun removeFromHistory(podcastId: String)

    // Following Creators
    fun observeFollowing(): Flow<AppResult<List<FollowingCreator>>>
    suspend fun toggleFollowing(creator: Creator, isCurrentlyFollowing: Boolean)
    fun isFollowing(creatorId: String): Flow<Boolean>
}
