package com.summora.data.source

import com.summora.core.common.AppResult
import com.summora.core.model.Creator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import javax.inject.Inject

class MockCreatorDataSource @Inject constructor() : CreatorDataSource {
    private val dummyCreators = listOf(
        Creator(
            id = "UCzwCEE_PchiBULMnAJqhGVg",
            youtubeChannelId = "UCzwCEE_PchiBULMnAJqhGVg",
            name = "Raj Shamani",
            imageUrl = "https://example.com/raj.jpg",
            episodeCount = 150,
            latestEpisodeTitle = "Business Secrets 2024",
            description = "Figuring Out with Raj Shamani",
            updatedAtEpochMillis = 0L,
            isFeatured = true,
            featuredOrder = 1,
            subscriberCount = "3000000"
        ),
        Creator(
            id = "UCyGi3eCuxko37WB6uUr7LjA",
            youtubeChannelId = "UCyGi3eCuxko37WB6uUr7LjA",
            name = "Call Her Daddy",
            imageUrl = "https://example.com/callherdaddy.jpg",
            episodeCount = 180,
            latestEpisodeTitle = "Unfiltered Advice",
            description = "Call Her Daddy podcast",
            updatedAtEpochMillis = 0L,
            isFeatured = true,
            featuredOrder = 2,
            subscriberCount = "2500000"
        ),
        Creator(
            id = "UCnC8SAZzQiBGYVSKZ_S3y4Q",
            youtubeChannelId = "UCnC8SAZzQiBGYVSKZ_S3y4Q",
            name = "Nikhil Kamath",
            imageUrl = "https://example.com/nikhil.jpg",
            episodeCount = 45,
            latestEpisodeTitle = "WTF is AI?",
            description = "WTF is with Nikhil Kamath",
            updatedAtEpochMillis = 0L,
            isFeatured = true,
            featuredOrder = 3,
            subscriberCount = "1500000"
        ),
        Creator(
            id = "UCk2U-Oqn7RXf-ydPqfSxG5g",
            youtubeChannelId = "UCk2U-Oqn7RXf-ydPqfSxG5g",
            name = "Mel Robbins",
            imageUrl = "https://example.com/melrobbins.jpg",
            episodeCount = 210,
            latestEpisodeTitle = "The 5 Second Rule",
            description = "The Mel Robbins Podcast",
            updatedAtEpochMillis = 0L,
            isFeatured = true,
            featuredOrder = 4,
            subscriberCount = "2000000"
        ),
        Creator(
            id = "UCzQUP1qoWDoEbmsQxvdjxgQ",
            youtubeChannelId = "UCzQUP1qoWDoEbmsQxvdjxgQ",
            name = "Joe Rogan Experience",
            imageUrl = "https://example.com/joerogan.jpg",
            episodeCount = 2000,
            latestEpisodeTitle = "JRE #2100",
            description = "The Joe Rogan Experience",
            updatedAtEpochMillis = 0L,
            isFeatured = true,
            featuredOrder = 5,
            subscriberCount = "16000000"
        ),
        Creator(
            id = "UCGq-a57w-aPwyi3pW7XLiHw",
            youtubeChannelId = "UCGq-a57w-aPwyi3pW7XLiHw",
            name = "Diary of a CEO",
            imageUrl = "https://example.com/doac.jpg",
            episodeCount = 350,
            latestEpisodeTitle = "The Truth About Success",
            description = "The Diary Of A CEO with Steven Bartlett",
            updatedAtEpochMillis = 0L,
            isFeatured = true,
            featuredOrder = 6,
            subscriberCount = "5000000"
        ),
        Creator(
            id = "UCneyi-aYq4VIBYIAQgWmk_w",
            youtubeChannelId = "UCneyi-aYq4VIBYIAQgWmk_w",
            name = "The Ranveer Show",
            imageUrl = "https://example.com/ranveer.jpg",
            episodeCount = 400,
            latestEpisodeTitle = "Hacking Your Sleep",
            description = "The Ranveer Show by BeerBiceps",
            updatedAtEpochMillis = 0L,
            isFeatured = true,
            featuredOrder = 7,
            subscriberCount = "7000000"
        ),
        Creator(
            id = "UCpRiMGGX2hM9zqv6FgXXbKg",
            youtubeChannelId = "UCpRiMGGX2hM9zqv6FgXXbKg",
            name = "Crime Junkie",
            imageUrl = "https://example.com/crimejunkie.jpg",
            episodeCount = 290,
            latestEpisodeTitle = "Infamous Cold Cases",
            description = "Crime Junkie Podcast",
            updatedAtEpochMillis = 0L,
            isFeatured = true,
            featuredOrder = 8,
            subscriberCount = "1200000"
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
