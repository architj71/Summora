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

/**
 * A small precomputed list of podcast cards written by the backend: search_index/home
 * (`latest`, `trending`) or search_index/creator_<creatorId> (`podcasts`, newest first).
 * Entries carry only card fields, so lists don't download each podcast's full summary.
 */
data class FeedDto(
    val version: Long = 0,
    val latest: List<SearchIndexPodcastDto> = emptyList(),
    val trending: List<SearchIndexPodcastDto> = emptyList(),
    val featured: List<SearchIndexPodcastDto> = emptyList(),
    val podcasts: List<SearchIndexPodcastDto> = emptyList(),
)

data class SearchIndexCreatorDto(
    val id: String = "",
    val data: CreatorDto = CreatorDto(),
)
