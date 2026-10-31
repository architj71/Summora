package com.summora.core.model

data class Creator(
    val id: String,
    val youtubeChannelId: String,
    val name: String,
    val imageUrl: String,
    val description: String,
    val subscriberCount: String = "0",
    val latestEpisodeTitle: String?,
    val episodeCount: Int,
    val updatedAtEpochMillis: Long,
    val isFeatured: Boolean = false,
    val featuredOrder: Int = Int.MAX_VALUE,
)
