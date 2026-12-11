package com.summora.data.source

import com.summora.core.common.AppResult
import com.summora.core.model.Podcast
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import javax.inject.Inject

class MockPodcastDataSource @Inject constructor() : PodcastDataSource {
    private val dummyPodcasts = emptyList<Podcast>()

    override fun observePodcasts(creatorId: String, pageSize: Int): Flow<AppResult<List<Podcast>>> = flow {
        emit(AppResult.Success(dummyPodcasts.filter { it.creatorId == creatorId }))
    }

    override suspend fun getPodcastsForCreatorPaginated(creatorId: String, limit: Int, lastVisibleMillis: Long?): AppResult<List<Podcast>> {
        var results = dummyPodcasts.filter { it.creatorId == creatorId }
        if (lastVisibleMillis != null) {
            results = results.filter { it.publishedAtEpochMillis < lastVisibleMillis }
        }
        return AppResult.Success(results.take(limit))
    }

    override fun observePodcast(podcastId: String): Flow<AppResult<Podcast>> = flow {
        val podcast = dummyPodcasts.find { it.id == podcastId } ?: dummyPodcasts.first()
        emit(AppResult.Success(podcast))
    }

    override fun search(query: String, limit: Int): Flow<AppResult<List<Podcast>>> = flow {
        val q = query.lowercase()
        val results = dummyPodcasts.filter {
            it.title.lowercase().contains(q) || 
            it.category.lowercase().contains(q) ||
            it.topics.any { t -> t.lowercase().contains(q) }
        }.take(limit)
        emit(AppResult.Success(results))
    }
    
    override fun observeTrendingPodcasts(): Flow<AppResult<List<Podcast>>> = flow {
        emit(AppResult.Success(dummyPodcasts.filter { it.isTrending }))
    }
    
    override fun observeContinueReading(): Flow<AppResult<List<Podcast>>> = flow {
        emit(AppResult.Success(dummyPodcasts.take(2)))
    }
    
    override fun observeLatestPodcasts(): Flow<AppResult<List<Podcast>>> = flow {
        emit(AppResult.Success(dummyPodcasts.sortedByDescending { it.publishedAtEpochMillis }))
    }

    override fun observeFeaturedPodcasts(): Flow<AppResult<List<Podcast>>> = flow {
        emit(AppResult.Success(emptyList()))
    }

    override fun getTranscriptChunks(podcastId: String): Flow<AppResult<List<String>>> = flow {
        emit(AppResult.Success(listOf("This is a mock chunk of transcript text.", "Another mock chunk goes here.")))
    }
}
