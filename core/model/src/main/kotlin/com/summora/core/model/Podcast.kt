package com.summora.core.model

data class Podcast(
    val id: String,
    val creatorId: String,
    val creatorName: String,
    val youtubeVideoId: String,
    val youtubeUrl: String = "",
    val title: String,
    val description: String = "",
    val thumbnailUrl: String,
    val publishedAtEpochMillis: Long,
    val durationSeconds: Long,
    val viewCount: String = "0",
    val likeCount: String = "0",
    val category: String = "General",
    val transcriptAvailable: Boolean = false,
    
    // UI fields that might be populated from a Summary
    val readingTimeMinutes: Int,
    val tldr: String,
    val summarySections: List<SummarySection>,
    val keyTakeaways: List<String>,
    val actionItems: List<String>,
    val importantQuotes: List<ImportantQuote>,
    val topics: List<String>,
    val summaryStatus: SummaryStatus,
    val isTrending: Boolean = false,
)

data class ImportantQuote(
    val text: String,
    val speaker: String?,
)

enum class SummaryStatus {
    PENDING,
    PROCESSING,
    READY,
    FAILED,
}
