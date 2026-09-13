package com.summora.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.summora.core.model.Podcast
import com.summora.core.model.SummaryStatus

@Entity(tableName = "bookmarked_podcasts")
data class PodcastEntity(
    @PrimaryKey val id: String,
    val creatorId: String,
    val creatorName: String,
    val youtubeVideoId: String,
    val title: String,
    val thumbnailUrl: String,
    val publishedAtEpochMillis: Long,
    val durationSeconds: Long,
    val readingTimeMinutes: Int,
    val tldr: String,
) {
    fun toDomainModel(): Podcast {
        return Podcast(
            id = id,
            creatorId = creatorId,
            creatorName = creatorName,
            youtubeVideoId = youtubeVideoId,
            title = title,
            thumbnailUrl = thumbnailUrl,
            publishedAtEpochMillis = publishedAtEpochMillis,
            durationSeconds = durationSeconds,
            readingTimeMinutes = readingTimeMinutes,
            tldr = tldr,
            summarySections = emptyList(), // Store in separate table or use TypeConverters in real app
            keyTakeaways = emptyList(), // Store in separate table or use TypeConverters in real app
            actionItems = emptyList(),
            importantQuotes = emptyList(),
            topics = emptyList(),
            summaryStatus = SummaryStatus.READY
        )
    }
}

fun Podcast.toEntity(): PodcastEntity {
    return PodcastEntity(
        id = id,
        creatorId = creatorId,
        creatorName = creatorName,
        youtubeVideoId = youtubeVideoId,
        title = title,
        thumbnailUrl = thumbnailUrl,
        publishedAtEpochMillis = publishedAtEpochMillis,
        durationSeconds = durationSeconds,
        readingTimeMinutes = readingTimeMinutes,
        tldr = tldr,
    )
}

