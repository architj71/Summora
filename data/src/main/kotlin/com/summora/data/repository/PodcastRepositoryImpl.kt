package com.summora.data.repository

import com.summora.core.common.AppResult
import com.summora.core.model.Podcast
import com.summora.data.local.dao.PodcastDao
import com.summora.data.source.DataSourceConfig
import com.summora.data.source.DataSourceMode
import com.summora.data.source.MockPodcastDataSource
import com.summora.data.source.RemotePodcastDataSource
import com.summora.domain.repository.PodcastRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import javax.inject.Inject

class PodcastRepositoryImpl @Inject constructor(
    private val remoteDataSource: RemotePodcastDataSource,
    private val mockDataSource: MockPodcastDataSource,
    private val podcastDao: PodcastDao // Keeping local for future offline cache
) : PodcastRepository {

    private fun <T> executeWithStrategy(
        remoteCall: () -> Flow<AppResult<T>>,
        mockCall: () -> Flow<AppResult<T>>,
        tag: String = "RepositoryStrategy"
    ): Flow<AppResult<T>> = flow {
        android.util.Log.d(tag, "Executing strategy with mode: ${DataSourceConfig.mode}")
        when (DataSourceConfig.mode) {
            DataSourceMode.MOCK -> {
                android.util.Log.d(tag, "Using MOCK data source")
                emitAll(mockCall())
            }
            DataSourceMode.REMOTE -> {
                android.util.Log.d(tag, "Using REMOTE data source")
                emitAll(remoteCall())
            }
            DataSourceMode.AUTO -> {
                android.util.Log.d(tag, "Using AUTO data source. Attempting REMOTE first.")
                var fallback = false
                try {
                    remoteCall().collect { result ->
                        if (result is AppResult.Success) {
                            emit(result)
                        } else {
                            android.util.Log.w(tag, "REMOTE emitted Failure. Falling back to MOCK.")
                            fallback = true
                            throw IllegalStateException("Remote Failure")
                        }
                    }
                } catch (e: Exception) {
                    if (fallback || e !is kotlinx.coroutines.CancellationException) {
                        emitAll(mockCall())
                    } else {
                        throw e
                    }
                }
            }
        }
    }

    override fun observePodcasts(creatorId: String, pageSize: Int): Flow<AppResult<List<Podcast>>> =
        executeWithStrategy(
            remoteCall = { remoteDataSource.observePodcasts(creatorId, pageSize) },
            mockCall = { mockDataSource.observePodcasts(creatorId, pageSize) }
        )

    override suspend fun getPodcastsForCreatorPaginated(creatorId: String, limit: Int, lastVisibleMillis: Long?): AppResult<List<Podcast>> {
        return when (DataSourceConfig.mode) {
            DataSourceMode.MOCK -> mockDataSource.getPodcastsForCreatorPaginated(creatorId, limit, lastVisibleMillis)
            DataSourceMode.REMOTE -> remoteDataSource.getPodcastsForCreatorPaginated(creatorId, limit, lastVisibleMillis)
            DataSourceMode.AUTO -> {
                val remoteResult = remoteDataSource.getPodcastsForCreatorPaginated(creatorId, limit, lastVisibleMillis)
                if (remoteResult is AppResult.Success) remoteResult else mockDataSource.getPodcastsForCreatorPaginated(creatorId, limit, lastVisibleMillis)
            }
        }
    }

    override fun observePodcast(podcastId: String): Flow<AppResult<Podcast>> =
        executeWithStrategy(
            remoteCall = { remoteDataSource.observePodcast(podcastId) },
            mockCall = { mockDataSource.observePodcast(podcastId) }
        )

    override fun search(query: String, limit: Int): Flow<AppResult<List<Podcast>>> =
        executeWithStrategy(
            remoteCall = { remoteDataSource.search(query, limit) },
            mockCall = { mockDataSource.search(query, limit) }
        )
    
    override fun observeTrendingPodcasts(): Flow<AppResult<List<Podcast>>> =
        executeWithStrategy(
            remoteCall = { remoteDataSource.observeTrendingPodcasts() },
            mockCall = { mockDataSource.observeTrendingPodcasts() }
        )
    
    override fun observeContinueReading(): Flow<AppResult<List<Podcast>>> =
        executeWithStrategy(
            remoteCall = { remoteDataSource.observeContinueReading() },
            mockCall = { mockDataSource.observeContinueReading() }
        )
    
    override fun observeLatestPodcasts(): Flow<AppResult<List<Podcast>>> =
        executeWithStrategy(
            remoteCall = { remoteDataSource.observeLatestPodcasts() },
            mockCall = { mockDataSource.observeLatestPodcasts() }
        )

    override fun observeFeaturedPodcasts(): Flow<AppResult<List<Podcast>>> =
        executeWithStrategy(
            remoteCall = { remoteDataSource.observeFeaturedPodcasts() },
            mockCall = { mockDataSource.observeFeaturedPodcasts() }
        )

    override fun getTranscriptChunks(podcastId: String): Flow<AppResult<List<String>>> =
        executeWithStrategy(
            remoteCall = { remoteDataSource.getTranscriptChunks(podcastId) },
            mockCall = { flow { emit(AppResult.Success(emptyList())) } } // Mock can just return empty for now
        )
}
