package com.summora.domain.repository

import com.summora.core.model.Podcast
import kotlinx.coroutines.flow.Flow

interface BookmarkRepository {
    fun observeBookmarks(): Flow<List<Podcast>>
    fun observeIsBookmarked(podcastId: String): Flow<Boolean>
    suspend fun setBookmarked(podcast: Podcast, bookmarked: Boolean)
}
