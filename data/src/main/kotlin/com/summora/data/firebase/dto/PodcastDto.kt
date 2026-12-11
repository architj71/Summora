package com.summora.data.firebase.dto

import com.google.firebase.Timestamp

data class PodcastDto(
    val creatorId: String = "",
    val creatorName: String = "",
    val youtubeVideoId: String = "",
    val youtubeUrl: String = "",
    val title: String = "",
    val description: String = "",
    val thumbnailUrl: String = "",
    val publishedAt: Timestamp? = null,
    val durationSeconds: Long = 0,
    val viewCount: String = "0",
    val likeCount: String = "0",
    val category: String = "General",
    val transcriptAvailable: Boolean = false,
    val readingTimeMinutes: Long = 0,
    val tldr: String = "",
    val summarySections: List<SummarySectionDto> = emptyList(),
    val keyTakeaways: List<String> = emptyList(),
    val actionItems: List<String> = emptyList(),
    val importantQuotes: List<ImportantQuoteDto> = emptyList(),
    val topics: List<String> = emptyList(),
    val summaryStatus: String = "PENDING",
    val searchTerms: List<String> = emptyList(),
    val isTrending: Boolean = false,
    /** Set by the backend when the podcast falls outside its creator's latest-N limit. */
    val archived: Boolean = false,
)

data class ImportantQuoteDto(
    val text: String = "",
    val speaker: String? = null,
)

data class TranscriptChunkDto(
    val index: Int = 0,
    val text: String = "",
)
