package com.summora.data.firebase.dto

/**
 * The backend's search index document (search_index/podcasts): light copies of every podcast
 * and creator, so search and category screens need 1 read instead of the whole collection.
 * Each entry's `data` uses the same field names as the full documents.
 */
data class SearchIndexDto(
    val version: Long = 0,
    val podcasts: List<SearchIndexPodcastDto> = emptyList(),
    val creators: List<SearchIndexCreatorDto> = emptyList(),
)

data class SearchIndexPodcastDto(
    val id: String = "",
    val data: PodcastDto = PodcastDto(),
)

data class SearchIndexCreatorDto(
    val id: String = "",
    val data: CreatorDto = CreatorDto(),
)
