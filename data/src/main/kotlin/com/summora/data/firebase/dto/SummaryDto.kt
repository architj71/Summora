package com.summora.data.firebase.dto

import com.google.firebase.Timestamp

data class SummaryDto(
    val podcastId: String = "",
    val shortSummary: String = "",
    val detailedSummary: String = "",
    val keyTakeaways: List<String> = emptyList(),
    val importantQuotes: List<ImportantQuoteDto> = emptyList(),
    val generatedAtEpochMillis: Long = 0
)
