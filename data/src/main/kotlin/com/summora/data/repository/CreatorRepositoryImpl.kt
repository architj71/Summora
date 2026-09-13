package com.summora.data.repository

import com.summora.core.common.AppResult
import com.summora.core.model.Creator
import com.summora.data.source.CreatorDataSource
import com.summora.data.source.DataSourceConfig
import com.summora.data.source.DataSourceMode
import com.summora.data.source.MockCreatorDataSource
import com.summora.data.source.RemoteCreatorDataSource
import com.summora.domain.repository.CreatorRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import javax.inject.Inject

class CreatorRepositoryImpl @Inject constructor(
    private val remoteDataSource: RemoteCreatorDataSource,
    private val mockDataSource: MockCreatorDataSource,
) : CreatorRepository {

    private fun <T> executeWithStrategy(
        remoteCall: () -> Flow<AppResult<T>>,
        mockCall: () -> Flow<AppResult<T>>
    ): Flow<AppResult<T>> = flow {
        when (DataSourceConfig.mode) {
            DataSourceMode.MOCK -> {
                emitAll(mockCall())
            }
            DataSourceMode.REMOTE -> {
                emitAll(remoteCall())
            }
            DataSourceMode.AUTO -> {
                var fallback = false
                try {
                    remoteCall().collect { result ->
                        if (result is AppResult.Success) {
                            emit(result)
                        } else {
                            android.util.Log.w("CreatorRepositoryImpl", "REMOTE emitted Failure. Falling back to MOCK.")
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

    override fun observeCreators(): Flow<AppResult<List<Creator>>> =
        executeWithStrategy(
            remoteCall = { remoteDataSource.observeCreators() },
            mockCall = { mockDataSource.observeCreators() }
        )

    override fun observeCreator(creatorId: String): Flow<AppResult<Creator>> =
        executeWithStrategy(
            remoteCall = { remoteDataSource.observeCreator(creatorId) },
            mockCall = { mockDataSource.observeCreator(creatorId) }
        )
    
    override fun observeFeaturedCreators(): Flow<AppResult<List<Creator>>> =
        executeWithStrategy(
            remoteCall = { remoteDataSource.observeFeaturedCreators() },
            mockCall = { mockDataSource.observeFeaturedCreators() }
        )
}
