package com.summora.data.firebase.mapper

import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.DocumentSnapshot
import com.summora.core.model.Creator
import com.summora.core.model.ImportantQuote
import com.summora.core.model.Podcast
import com.summora.core.model.SummarySection
import com.summora.core.model.SummaryStatus
import com.summora.core.model.User
import com.summora.data.firebase.dto.CreatorDto
import com.summora.data.firebase.dto.PodcastDto

internal fun DocumentSnapshot.toCreator(): Creator? {
    val dto = toObject(CreatorDto::class.java) ?: return null
    if (dto.name.isBlank()) return null
    val youtubeChannelId = dto.youtubeChannelId.ifBlank { dto.channelId.ifBlank { id } }
    return Creator(
        id = id,
        youtubeChannelId = youtubeChannelId,
        name = dto.name,
        imageUrl = dto.imageUrl,
        description = dto.description,
        latestEpisodeTitle = dto.latestEpisodeTitle,
        episodeCount = dto.episodeCount.coerceAtLeast(0).toInt(),
        updatedAtEpochMillis = dto.updatedAt?.toDate()?.time ?: 0L,
        isFeatured = dto.isFeatured,
        featuredOrder = if (dto.featuredOrder in 1..Int.MAX_VALUE) dto.featuredOrder.toInt() else Int.MAX_VALUE,
    )
}

internal fun DocumentSnapshot.toPodcast(): Podcast? {
    val dto = toObject(PodcastDto::class.java) ?: return null
    if (dto.title.isBlank() || dto.creatorId.isBlank()) return null
    return Podcast(
        id = id,
        creatorId = dto.creatorId,
        creatorName = dto.creatorName,
        youtubeVideoId = dto.youtubeVideoId.ifBlank { id },
        title = dto.title,
        description = dto.description,
        thumbnailUrl = dto.thumbnailUrl,
        publishedAtEpochMillis = dto.publishedAt?.toDate()?.time ?: 0L,
        durationSeconds = dto.durationSeconds.coerceAtLeast(0),
        readingTimeMinutes = dto.readingTimeMinutes.coerceAtLeast(0).toInt(),
        tldr = dto.tldr,
        summarySections = dto.summarySections.map { SummarySection(heading = it.heading, content = it.content) },
        keyTakeaways = dto.keyTakeaways.filter(String::isNotBlank),
        actionItems = dto.actionItems.filter(String::isNotBlank),
        importantQuotes = dto.importantQuotes
            .filter { it.text.isNotBlank() }
            .map { ImportantQuote(text = it.text, speaker = it.speaker) },
        topics = dto.topics.filter(String::isNotBlank),
        category = dto.category.ifBlank { "General" },
        summaryStatus = runCatching { SummaryStatus.valueOf(dto.summaryStatus) }
            .getOrDefault(SummaryStatus.PENDING),
        isTrending = dto.isTrending,
    )
}

internal fun FirebaseUser.toDomain(): User = User(
    id = uid,
    displayName = displayName,
    email = email,
    photoUrl = photoUrl?.toString(),
    isAnonymous = isAnonymous,
    createdAt = metadata?.creationTimestamp,
    lastLoginAt = metadata?.lastSignInTimestamp,
)
