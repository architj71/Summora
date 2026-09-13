package com.summora.core.model

data class HistoryPodcast(
    val podcastId: String,
    val title: String,
    val thumbnailUrl: String,
    val creatorId: String,
    val creatorName: String,
    val durationSeconds: Long,
    val readingTimeMinutes: Int,
    val lastVisitedAt: Long
)
