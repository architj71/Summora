package com.summora.data.firebase.dto

import com.google.firebase.Timestamp

data class CreatorDto(
    val youtubeChannelId: String = "",
    val channelId: String = "",
    val name: String = "",
    val imageUrl: String = "",
    val description: String = "",
    val subscriberCount: String = "0",
    val latestEpisodeTitle: String? = null,
    val episodeCount: Long = 0,
    val updatedAt: Timestamp? = null,
    val isFeatured: Boolean = false,
    val featuredOrder: Long = Long.MAX_VALUE,
)
