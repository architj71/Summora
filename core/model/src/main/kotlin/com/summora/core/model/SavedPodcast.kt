package com.summora.core.model

data class SavedPodcast(
    val podcastId: String,
    val title: String,
    val thumbnailUrl: String,
    val creatorId: String,
    val creatorName: String,
    val durationSeconds: Long,
    val readingTimeMinutes: Int,
    val savedAt: Long
)
