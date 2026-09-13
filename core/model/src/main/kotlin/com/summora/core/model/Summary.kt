package com.summora.core.model

data class Summary(
    val podcastId: String,
    val shortSummary: String,
    val detailedSummary: String,
    val keyTakeaways: List<String>,
    val importantQuotes: List<ImportantQuote>,
    val generatedAtEpochMillis: Long
)
