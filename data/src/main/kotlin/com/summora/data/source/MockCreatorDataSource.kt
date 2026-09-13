package com.summora.data.source

import com.summora.core.common.AppResult
import com.summora.core.model.Creator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import javax.inject.Inject

class MockCreatorDataSource @Inject constructor() : CreatorDataSource {
    private val dummyCreators = listOf(
        Creator(
            id = "1",
            youtubeChannelId = "UC123",
            name = "Raj Shamani",
            imageUrl = "https://example.com/raj.jpg",
            episodeCount = 150,
            latestEpisodeTitle = "Business Secrets 2024",
            description = "Figuring Out with Raj Shamani",
            updatedAtEpochMillis = 0L,
            isFeatured = true,
            subscriberCount = "3000000"
        ),
        Creator(
            id = "2",
            youtubeChannelId = "UC456",
            name = "Nikhil Kamath",
            imageUrl = "https://example.com/nikhil.jpg",
            episodeCount = 45,
            latestEpisodeTitle = "WTF is AI?",
            description = "WTF is with Nikhil Kamath",
            updatedAtEpochMillis = 0L,
            isFeatured = true,
            subscriberCount = "1500000"
        ),
        Creator(
            id = "3",
            youtubeChannelId = "UC789",
            name = "BeerBiceps",
            imageUrl = "https://example.com/beerbiceps.jpg",
            episodeCount = 320,
            latestEpisodeTitle = "Hacking Your Sleep",
            description = "The Ranveer Show",
            updatedAtEpochMillis = 0L,
            isFeatured = false,
            subscriberCount = "7000000"
        ),
        Creator(
            id = "4",
            youtubeChannelId = "UC000",
            name = "Think School",
            imageUrl = "https://example.com/thinkschool.jpg",
            episodeCount = 95,
            latestEpisodeTitle = "Apple's Master Plan",
            description = "Business Case Studies",
            updatedAtEpochMillis = 0L,
            isFeatured = true,
            subscriberCount = "4000000"
        )
    )

    override fun observeCreators(): Flow<AppResult<List<Creator>>> = flow {
        emit(AppResult.Success(dummyCreators))
    }

    override fun observeCreator(creatorId: String): Flow<AppResult<Creator>> = flow {
        val creator = dummyCreators.find { it.id == creatorId } ?: dummyCreators.first()
        emit(AppResult.Success(creator))
    }
    
    override fun observeFeaturedCreators(): Flow<AppResult<List<Creator>>> = flow {
        emit(AppResult.Success(dummyCreators.filter { it.isFeatured }))
    }
}
