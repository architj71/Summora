package com.summora.core.model

data class SearchResults(
    val podcasts: List<Podcast> = emptyList(),
    val creators: List<Creator> = emptyList(),
    val topics: List<String> = emptyList()
)
