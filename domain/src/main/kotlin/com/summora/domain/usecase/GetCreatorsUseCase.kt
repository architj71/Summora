package com.summora.domain.usecase

import com.summora.core.common.AppResult
import com.summora.core.model.Creator
import com.summora.domain.repository.CreatorRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class GetCreatorsUseCase @Inject constructor(
    private val creatorRepository: CreatorRepository
) {
    operator fun invoke(): Flow<AppResult<List<Creator>>> {
        return creatorRepository.observeCreators()
    }
}
