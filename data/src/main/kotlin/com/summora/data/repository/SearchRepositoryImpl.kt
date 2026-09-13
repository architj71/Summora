package com.summora.data.repository

import com.google.firebase.firestore.FirebaseFirestore
import com.summora.core.common.AppError
import com.summora.core.common.AppResult
import com.summora.core.model.Creator
import com.summora.core.model.Podcast
import com.summora.core.model.SearchResults
import com.summora.data.firebase.FirestorePaths
import com.summora.data.firebase.mapper.toCreator
import com.summora.data.firebase.mapper.toPodcast
import com.summora.data.firebase.toAppError
import com.summora.domain.repository.SearchRepository
import kotlinx.coroutines.tasks.await
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Singleton
class SearchRepositoryImpl @Inject constructor(
    private val firestore: FirebaseFirestore
) : SearchRepository {

    private var isCacheInitialized = false
    private val cacheMutex = Mutex()
    private val cachedCreators = mutableListOf<Creator>()

    private fun List<Creator>.dedupeByName(): List<Creator> =
        sortedWith(
            compareByDescending<Creator> { it.id == it.youtubeChannelId }
                .thenByDescending { it.updatedAtEpochMillis }
                .thenBy { it.name }
        ).distinctBy { it.name.trim().lowercase(Locale.ROOT) }

    override suspend fun initializeCache(): AppResult<Unit> = cacheMutex.withLock {
        if (isCacheInitialized) {
            return AppResult.Success(Unit)
        }
        return try {
            // Only cache creators since there are very few of them.
            // DO NOT cache podcasts to prevent out-of-memory and massive quota reads.
            val creatorsSnapshot = firestore.collection(FirestorePaths.CREATORS).get().await()
            val creators = creatorsSnapshot.documents.mapNotNull { it.toCreator() }.dedupeByName()
            cachedCreators.clear()
            cachedCreators.addAll(creators)
            isCacheInitialized = true
            AppResult.Success(Unit)
        } catch (e: Exception) {
            AppResult.Failure(e.toAppError())
        }
    }

    override suspend fun search(query: String): SearchResults {
        if (!isCacheInitialized) {
            initializeCache()
        }

        val trimmedQuery = query.trim()
        if (trimmedQuery.isBlank()) {
            return SearchResults()
        }

        val lowerQuery = trimmedQuery.lowercase(Locale.getDefault())

        // 1. Search Creators (Locally from small cache)
        val matchedCreators = mutableListOf<Creator>()
        for (creator in cachedCreators) {
            val lowerName = creator.name.lowercase(Locale.getDefault())
            if (lowerName == lowerQuery || lowerName.contains(lowerQuery)) {
                matchedCreators.add(creator)
            }
        }

        // 2. Search Podcasts (Server-Side using whereArrayContains for exact and fuzzy prefix)
        val podcastsSnapshot = try {
            firestore.collection(FirestorePaths.PODCASTS)
                .whereArrayContains("searchTerms", lowerQuery)
                .limit(50)
                .get()
                .await()
        } catch (e: Exception) {
            return SearchResults(emptyList(), matchedCreators, emptyList())
        }

        val fetchedPodcasts = podcastsSnapshot.documents.mapNotNull { it.toPodcast() }

        // 3. Rank Podcasts (Client-Side on the limited 50 results)
        val exactPodcasts = mutableListOf<Podcast>()
        val creatorPodcasts = mutableListOf<Podcast>()
        val topicPodcasts = mutableListOf<Podcast>()
        val partialPodcasts = mutableListOf<Podcast>()
        val topicsSet = mutableSetOf<String>()

        for (podcast in fetchedPodcasts) {
            val lowerTitle = podcast.title.lowercase(Locale.getDefault())
            val lowerCreatorName = podcast.creatorName.lowercase(Locale.getDefault())
            val lowerCategory = podcast.category.lowercase(Locale.getDefault())
            
            var added = false

            if (lowerTitle == lowerQuery) {
                exactPodcasts.add(podcast)
                added = true
            }

            if (!added && (lowerCreatorName == lowerQuery || lowerCreatorName.contains(lowerQuery))) {
                creatorPodcasts.add(podcast)
                added = true
            }

            if (!added) {
                var topicMatched = false
                for (topic in podcast.topics) {
                    val lowerTopic = topic.lowercase(Locale.getDefault())
                    if (lowerTopic.contains(lowerQuery)) {
                        topicPodcasts.add(podcast)
                        topicsSet.add(topic)
                        topicMatched = true
                        added = true
                        break
                    }
                }
            }

            if (!added) {
                partialPodcasts.add(podcast)
            }
        }

        val rankedPodcasts = mutableListOf<Podcast>()
        rankedPodcasts.addAll(exactPodcasts)
        rankedPodcasts.addAll(creatorPodcasts)
        rankedPodcasts.addAll(topicPodcasts)
        rankedPodcasts.addAll(partialPodcasts)

        return SearchResults(
            podcasts = rankedPodcasts.distinctBy { it.id },
            creators = matchedCreators.dedupeByName(),
            topics = topicsSet.toList().sorted()
        )
    }
}
