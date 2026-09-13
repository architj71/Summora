package com.summora.data.dto

data class SavedPodcastDto(
    var podcastId: String = "",
    var title: String = "",
    var thumbnailUrl: String = "",
    var creatorId: String = "",
    var creatorName: String = "",
    var durationSeconds: Long = 0L,
    var readingTimeMinutes: Int = 0,
    var savedAt: Long = 0L
)
