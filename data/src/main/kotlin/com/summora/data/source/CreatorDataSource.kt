package com.summora.data.source

import com.summora.core.common.AppResult
import com.summora.core.model.Creator
import kotlinx.coroutines.flow.Flow

interface CreatorDataSource {
    fun observeCreators(): Flow<AppResult<List<Creator>>>
    fun observeCreator(creatorId: String): Flow<AppResult<Creator>>
    fun observeFeaturedCreators(): Flow<AppResult<List<Creator>>>
}
