package com.summora.data.firebase.mapper

import com.google.firebase.firestore.DocumentSnapshot
import com.summora.core.model.FollowingCreator
import com.summora.core.model.HistoryPodcast
import com.summora.core.model.SavedPodcast
import com.summora.data.dto.FollowingCreatorDto
import com.summora.data.dto.HistoryPodcastDto
import com.summora.data.dto.SavedPodcastDto

fun SavedPodcastDto.toDomainModel(): SavedPodcast {
    return SavedPodcast(
        podcastId = podcastId,
        title = title,
        thumbnailUrl = thumbnailUrl,
        creatorId = creatorId,
        creatorName = creatorName,
        durationSeconds = durationSeconds,
        readingTimeMinutes = readingTimeMinutes,
        savedAt = savedAt
    )
}

fun DocumentSnapshot.toSavedPodcast(): SavedPodcast? {
    return toObject(SavedPodcastDto::class.java)?.toDomainModel()
}

fun HistoryPodcastDto.toDomainModel(): HistoryPodcast {
    return HistoryPodcast(
        podcastId = podcastId,
        title = title,
        thumbnailUrl = thumbnailUrl,
        creatorId = creatorId,
        creatorName = creatorName,
        durationSeconds = durationSeconds,
        readingTimeMinutes = readingTimeMinutes,
        lastVisitedAt = lastVisitedAt
    )
}

fun DocumentSnapshot.toHistoryPodcast(): HistoryPodcast? {
    return toObject(HistoryPodcastDto::class.java)?.toDomainModel()
}

fun FollowingCreatorDto.toDomainModel(): FollowingCreator {
    return FollowingCreator(
        creatorId = creatorId,
        creatorName = creatorName,
        profileImageUrl = profileImageUrl,
        subscriberCount = subscriberCount,
        followedAt = followedAt
    )
}

fun DocumentSnapshot.toFollowingCreator(): FollowingCreator? {
    return toObject(FollowingCreatorDto::class.java)?.toDomainModel()
}
