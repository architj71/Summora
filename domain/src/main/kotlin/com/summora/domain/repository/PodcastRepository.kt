package com.summora.domain.repository

import com.summora.core.common.AppResult
import com.summora.core.model.Podcast
import kotlinx.coroutines.flow.Flow

interface PodcastRepository {
    fun observePodcasts(creatorId: String, pageSize: Int): Flow<AppResult<List<Podcast>>>
    suspend fun getPodcastsForCreatorPaginated(creatorId: String, limit: Int, lastVisibleMillis: Long?): AppResult<List<Podcast>>
    fun observePodcast(podcastId: String): Flow<AppResult<Podcast>>
    fun search(query: String, limit: Int): Flow<AppResult<List<Podcast>>>
    fun observeTrendingPodcasts(): Flow<AppResult<List<Podcast>>>
    fun observeContinueReading(): Flow<AppResult<List<Podcast>>>
    fun observeLatestPodcasts(): Flow<AppResult<List<Podcast>>>
    /** Hand-picked landmark episodes for Home's Must-Listen row. */
    fun observeFeaturedPodcasts(): Flow<AppResult<List<Podcast>>>
    fun getTranscriptChunks(podcastId: String): Flow<AppResult<List<String>>>
}
