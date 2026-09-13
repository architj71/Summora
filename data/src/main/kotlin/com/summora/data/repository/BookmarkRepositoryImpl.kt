package com.summora.data.repository

import com.summora.core.model.Podcast
import com.summora.data.local.dao.PodcastDao
import com.summora.data.local.entity.PodcastEntity
import com.summora.data.local.entity.toEntity
import com.summora.domain.repository.BookmarkRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class BookmarkRepositoryImpl @Inject constructor(
    private val podcastDao: PodcastDao
) : BookmarkRepository {

    override fun observeBookmarks(): Flow<List<Podcast>> {
        return podcastDao.getBookmarkedPodcasts().map { list ->
            list.map { it.toDomainModel() }
        }
    }

    override fun observeIsBookmarked(podcastId: String): Flow<Boolean> {
        return podcastDao.getBookmarkedPodcasts().map { list ->
            list.any { it.id == podcastId }
        }
    }

    override suspend fun setBookmarked(podcast: Podcast, bookmarked: Boolean) {
        if (bookmarked) {
            podcastDao.insertPodcast(podcast.toEntity())
        } else {
            podcastDao.deletePodcast(podcast.toEntity())
        }
    }
}
