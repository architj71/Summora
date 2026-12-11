package com.summora.domain.repository

import com.summora.core.common.AppResult
import com.summora.core.model.Podcast
import com.summora.core.model.SearchResults

interface SearchRepository {
    suspend fun initializeCache(): AppResult<Unit>
    suspend fun search(query: String): SearchResults
    suspend fun getPodcastsByCategory(category: String): List<Podcast>
    /** The topics that come up most in the newest summaries, most common first. */
    suspend fun trendingTopics(limit: Int): List<String>
}
