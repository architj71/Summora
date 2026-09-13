package com.summora.domain.repository

import com.summora.core.common.AppResult
import com.summora.core.model.SearchResults

interface SearchRepository {
    suspend fun initializeCache(): AppResult<Unit>
    suspend fun search(query: String): SearchResults
}
