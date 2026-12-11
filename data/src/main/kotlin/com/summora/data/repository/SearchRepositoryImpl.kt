package com.summora.data.repository

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.summora.core.common.AppError
import com.summora.core.common.AppResult
import com.summora.core.model.Creator
import com.summora.core.model.Podcast
import com.summora.core.model.SearchResults
import com.summora.core.model.SummaryStatus
import com.summora.data.firebase.FirestorePaths
import com.summora.data.firebase.dto.SearchIndexDto
import com.summora.data.firebase.mapper.toCreator
import com.summora.data.firebase.mapper.toListedPodcast
import com.summora.data.firebase.mapper.toPodcast
import com.summora.data.firebase.toAppError
import com.summora.domain.repository.SearchRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SearchRepositoryImpl @Inject constructor(
    private val firestore: FirebaseFirestore
) : SearchRepository {

    private companion object {
        const val CACHE_TTL_MILLIS = 60 * 60 * 1000L
        /** How many of the newest summaries "Trending Topics" looks at. */
        const val TRENDING_TOPIC_PODCASTS = 60
    }

    private var isCacheInitialized = false
    private var lastCacheTimeMillis = 0L
    private val cacheMutex = Mutex()
    private val cachedCreators = mutableListOf<Creator>()
    private val cachedPodcasts = mutableListOf<Podcast>()

    private val stopWords = setOf(
        "a", "an", "the", "in", "on", "of", "to", "for", "is", "it",
        "by", "at", "and", "or", "with", "from", "as", "be", "this", "that"
    )

    private fun List<Creator>.dedupeByName(): List<Creator> =
        sortedWith(
            compareByDescending<Creator> { it.id == it.youtubeChannelId }
                .thenByDescending { it.updatedAtEpochMillis }
                .thenBy { it.name }
        ).distinctBy { it.name.trim().lowercase(Locale.ROOT) }

    override suspend fun initializeCache(): AppResult<Unit> = cacheMutex.withLock {
        val now = System.currentTimeMillis()
        // If cache exists and is fresh, return immediately. The backend adds episodes at most
        // every 3 hours, so a 60-minute window keeps search fresh enough.
        if (isCacheInitialized && (now - lastCacheTimeMillis) < CACHE_TTL_MILLIS && cachedPodcasts.isNotEmpty()) {
            return AppResult.Success(Unit)
        }

        // Preferred: the backend's search index, 1 read for every podcast and creator.
        val indexed = loadFromSearchIndex()
        if (indexed != null) {
            val (creators, podcasts) = indexed
            cachedCreators.clear()
            cachedCreators.addAll(creators)
            cachedPodcasts.clear()
            cachedPodcasts.addAll(podcasts)
            isCacheInitialized = true
            lastCacheTimeMillis = now
            return AppResult.Success(Unit)
        }

        // Fallback (index missing, unreadable, or a version this app doesn't know):
        // read the full collections, one read per document.
        return try {
            val creatorsTask = firestore.collection(FirestorePaths.CREATORS).get()
            val podcastsTask = firestore.collection(FirestorePaths.PODCASTS)
                .orderBy("publishedAt", Query.Direction.DESCENDING)
                .get()

            val creatorsSnapshot = creatorsTask.await()
            val podcastsSnapshot = podcastsTask.await()

            val creators = creatorsSnapshot.documents.mapNotNull { it.toCreator() }.dedupeByName()
            val podcasts = podcastsSnapshot.documents.mapNotNull { it.toListedPodcast() }

            cachedCreators.clear()
            cachedCreators.addAll(creators)

            cachedPodcasts.clear()
            cachedPodcasts.addAll(podcasts)

            isCacheInitialized = true
            lastCacheTimeMillis = now
            AppResult.Success(Unit)
        } catch (e: Exception) {
            // Fallback: try fetching podcasts without orderBy in case index or field issues occur
            try {
                val fallbackPodcastsSnapshot = firestore.collection(FirestorePaths.PODCASTS).get().await()
                val fallbackPodcasts = fallbackPodcastsSnapshot.documents.mapNotNull { it.toListedPodcast() }
                if (fallbackPodcasts.isNotEmpty()) {
                    cachedPodcasts.clear()
                    cachedPodcasts.addAll(fallbackPodcasts)
                    isCacheInitialized = true
                    lastCacheTimeMillis = now
                    return AppResult.Success(Unit)
                }
            } catch (_: Exception) { }

            if (cachedPodcasts.isNotEmpty()) {
                AppResult.Success(Unit)
            } else {
                AppResult.Failure(e.toAppError())
            }
        }
    }

    override suspend fun search(query: String): SearchResults {
        val trimmedQuery = query.trim()
        if (trimmedQuery.isBlank()) {
            return SearchResults()
        }

        if (!isCacheInitialized || cachedPodcasts.isEmpty()) {
            initializeCache()
        }

        val lowerQuery = trimmedQuery.lowercase(Locale.getDefault())
        val queryTokens = lowerQuery
            .split(Regex("[^a-z0-9]+"))
            .filter { it.isNotBlank() }

        val contentTokens = queryTokens.filter { it !in stopWords }
        val effectiveTokens = if (contentTokens.isNotEmpty()) contentTokens else queryTokens

        // 1. Search Creators (In-Memory from small cache)
        val matchedCreators = mutableListOf<Pair<Creator, Double>>()
        for (creator in cachedCreators) {
            val lowerName = creator.name.lowercase(Locale.getDefault())
            var score = 0.0

            if (lowerName == lowerQuery) {
                score += 1000.0
            } else if (lowerName.startsWith(lowerQuery)) {
                score += 800.0
            } else if (lowerName.contains(lowerQuery)) {
                score += 600.0
            } else {
                for (token in effectiveTokens) {
                    if (token.length >= 2 && lowerName.contains(token)) {
                        score += 200.0
                    }
                }
            }

            if (score > 0) {
                matchedCreators.add(creator to score)
            }
        }

        // 2. Search & Rank Podcasts (High-Performance In-Memory Matching)
        val scoredPodcasts = mutableListOf<Pair<Podcast, Double>>()
        val matchedTopics = linkedSetOf<String>()

        for (podcast in cachedPodcasts) {
            val lowerTitle = podcast.title.lowercase(Locale.getDefault())
            val lowerCreatorName = podcast.creatorName.lowercase(Locale.getDefault())
            val lowerCategory = podcast.category.lowercase(Locale.getDefault())

            var score = 0.0

            // Exact / Prefix / Substring Phrase Matching in Title (Highest Priority)
            if (lowerTitle == lowerQuery) {
                score += 3000.0
            } else if (lowerTitle.startsWith(lowerQuery)) {
                score += 2000.0 // e.g. "How To Train Your Brain..." matches "how to train"
            } else if (lowerTitle.contains(lowerQuery)) {
                score += 1500.0
            }

            // Creator matches
            if (lowerCreatorName == lowerQuery) {
                score += 1200.0
            } else if (lowerCreatorName.contains(lowerQuery)) {
                score += 800.0
            }

            // Category matching
            if (lowerCategory == lowerQuery) {
                score += 500.0
            } else if (lowerCategory.contains(lowerQuery)) {
                score += 250.0
            }

            // Token-based matching in Title
            var matchedTokenCountInTitle = 0
            for (token in effectiveTokens) {
                if (lowerTitle.contains(token)) {
                    matchedTokenCountInTitle++
                    val isWordBoundary = Regex("(^|[^a-z0-9])${Regex.escape(token)}").containsMatchIn(lowerTitle)
                    if (isWordBoundary) {
                        score += 250.0
                    } else {
                        score += 100.0
                    }
                }
            }

            // Bonus if ALL query tokens appear anywhere in title (e.g. "train brain")
            if (effectiveTokens.size > 1 && matchedTokenCountInTitle == effectiveTokens.size) {
                score += 800.0
            }

            // Topic matching
            for (topic in podcast.topics) {
                val lowerTopic = topic.lowercase(Locale.getDefault())
                if (lowerTopic == lowerQuery) {
                    score += 600.0
                    matchedTopics.add(topic)
                } else if (lowerTopic.contains(lowerQuery)) {
                    score += 400.0
                    matchedTopics.add(topic)
                } else {
                    for (token in effectiveTokens) {
                        if (token.length >= 3 && lowerTopic.contains(token)) {
                            score += 200.0
                            matchedTopics.add(topic)
                            break
                        }
                    }
                }
            }

            // Creator name token matching (e.g. "raj brain" where "raj" matches creator name)
            for (token in effectiveTokens) {
                if (token.length >= 3 && lowerCreatorName.contains(token)) {
                    score += 150.0
                }
            }

            // Key Takeaways & Quotes matching
            for (takeaway in podcast.keyTakeaways) {
                if (takeaway.contains(lowerQuery, ignoreCase = true)) {
                    score += 200.0
                    break
                }
            }
            for (quote in podcast.importantQuotes) {
                if (quote.text.contains(lowerQuery, ignoreCase = true) ||
                    (quote.speaker?.contains(lowerQuery, ignoreCase = true) == true)
                ) {
                    score += 200.0
                    break
                }
            }

            // Description matching (fallback if title doesn't match)
            if (score == 0.0 && podcast.description.isNotBlank()) {
                if (podcast.description.contains(lowerQuery, ignoreCase = true)) {
                    score += 150.0
                } else if (effectiveTokens.any { it.length >= 4 && podcast.description.contains(it, ignoreCase = true) }) {
                    score += 50.0
                }
            }

            // Relevance & recency tie-breaker
            if (score > 0) {
                if (podcast.summaryStatus == SummaryStatus.READY) {
                    score += 30.0
                }
                score += (podcast.publishedAtEpochMillis / 1_000_000_000_000.0)
                scoredPodcasts.add(podcast to score)
            }
        }

        // Server fallback if cache is completely empty (e.g. initial offline cold start)
        if (scoredPodcasts.isEmpty() && cachedPodcasts.isEmpty()) {
            val fallbackResults = serverFallbackSearch(effectiveTokens, lowerQuery)
            if (fallbackResults.isNotEmpty()) {
                return SearchResults(
                    podcasts = fallbackResults,
                    creators = matchedCreators.sortedByDescending { it.second }.map { it.first }.dedupeByName().take(5),
                    topics = matchedTopics.take(6)
                )
            }
        }

        val rankedPodcasts = scoredPodcasts
            .sortedByDescending { it.second }
            .map { it.first }
            .distinctBy { it.id }

        val rankedCreators = matchedCreators
            .sortedByDescending { it.second }
            .map { it.first }
            .dedupeByName()
            .take(5)

        return SearchResults(
            podcasts = rankedPodcasts,
            creators = rankedCreators,
            topics = matchedTopics.take(6)
        )
    }

    override suspend fun trendingTopics(limit: Int): List<String> {
        if (!isCacheInitialized || cachedPodcasts.isEmpty()) {
            initializeCache()
        }
        val recent = cacheMutex.withLock {
            cachedPodcasts.sortedByDescending { it.publishedAtEpochMillis }.take(TRENDING_TOPIC_PODCASTS)
        }
        // Count each topic once per podcast, case-insensitively, keeping its first spelling.
        val counts = linkedMapOf<String, Pair<String, Int>>()
        for (podcast in recent) {
            podcast.topics.map { it.trim() }.filter { it.isNotEmpty() }
                .distinctBy { it.lowercase(Locale.ROOT) }
                .forEach { topic ->
                    val key = topic.lowercase(Locale.ROOT)
                    val (label, count) = counts[key] ?: (topic to 0)
                    counts[key] = label to count + 1
                }
        }
        return counts.values.filter { it.second >= 2 }
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first }
    }

    override suspend fun getPodcastsByCategory(category: String): List<Podcast> {
        val trimmedCat = category.trim()
        if (trimmedCat.isBlank()) return emptyList()

        if (!isCacheInitialized || cachedPodcasts.isEmpty()) {
            initializeCache()
        }

        val normCat = trimmedCat.lowercase(Locale.getDefault())

        val categoryKeywords: Set<String> = when {
            normCat.contains("health") -> setOf(
                "health", "fitness", "mental health", "neuroscience", "brain", "sleep", "longevity",
                "nutrition", "diet", "wellness", "medicine", "doctor", "psychology", "burnout",
                "anxiety", "depression", "sugar", "diabetes", "body", "therapy", "fatigue", "hormones"
            )
            normCat.contains("tech") -> setOf(
                "technology", "tech", "artificial intelligence", "ai", "software", "robotics",
                "automation", "computing", "cybersecurity", "data", "biotech", "engineering",
                "batteries", "solar", "energy", "deep tech", "chips", "semiconductor", "openai", "nvidia"
            )
            normCat.contains("self") || normCat.contains("help") -> setOf(
                "self-help", "personal development", "personal growth", "mindset", "habits",
                "productivity", "focus", "discipline", "motivation", "communication", "relationships",
                "happiness", "purpose", "career", "decision making", "routine", "life advice", "success"
            )
            normCat.contains("business") -> setOf(
                "business", "entrepreneurship", "startup", "startups", "founder", "marketing",
                "sales", "strategy", "leadership", "management", "company", "scaling", "ceo", "brand"
            )
            normCat.contains("finance") -> setOf(
                "finance", "personal finance", "investing", "money", "wealth", "crypto",
                "bitcoin", "stock market", "stocks", "real estate", "economics", "inflation",
                "taxes", "venture capital", "crore", "rich"
            )
            else -> setOf(normCat)
        }

        val scoredList = mutableListOf<Pair<Podcast, Double>>()

        for (podcast in cachedPodcasts) {
            val lowerCategory = podcast.category.lowercase(Locale.getDefault())
            val lowerTitle = podcast.title.lowercase(Locale.getDefault())
            val lowerTopics = podcast.topics.map { it.lowercase(Locale.getDefault()) }

            var score = 0.0

            // 1. Direct Category Match
            if (lowerCategory == normCat) {
                score += 1000.0
            } else if (categoryKeywords.any { kw -> kw.length >= 3 && (lowerCategory.contains(kw) || kw.contains(lowerCategory)) }) {
                score += 800.0
            }

            // 2. Topic Matches
            for (topic in lowerTopics) {
                if (topic == normCat) {
                    score += 600.0
                } else if (categoryKeywords.any { kw -> kw.length >= 3 && (topic.contains(kw) || kw.contains(topic)) }) {
                    score += 400.0
                }
            }

            // 3. Title Keyword Matches
            for (kw in categoryKeywords) {
                if (kw.length >= 3) {
                    val isWordBoundary = Regex("(^|[^a-z0-9])${Regex.escape(kw)}").containsMatchIn(lowerTitle)
                    if (isWordBoundary) {
                        score += 200.0
                    }
                }
            }

            if (score > 0) {
                score += (podcast.publishedAtEpochMillis / 1_000_000_000_000.0)
                scoredList.add(podcast to score)
            }
        }

        return scoredList
            .sortedByDescending { it.second }
            .map { it.first }
            .distinctBy { it.id }
    }

    /**
     * Reads search_index/podcasts. Returns null when it can't be used, so the caller falls back
     * to reading the collections: missing document, no permission (rules not deployed yet),
     * an unknown version, an unreadable shape, or no podcasts in it.
     */
    private suspend fun loadFromSearchIndex(): Pair<List<Creator>, List<Podcast>>? = try {
        val snapshot = firestore.collection(FirestorePaths.SEARCH_INDEX)
            .document(FirestorePaths.SEARCH_INDEX_PODCASTS)
            .get()
            .await()
        val index = if (snapshot.exists()) snapshot.toObject(SearchIndexDto::class.java) else null
        if (index == null || index.version != FirestorePaths.SEARCH_INDEX_VERSION) {
            null
        } else {
            val podcasts = index.podcasts
                .filterNot { it.data.archived }
                .mapNotNull { entry -> entry.id.takeIf(String::isNotBlank)?.let { entry.data.toPodcast(it) } }
                .sortedByDescending { it.publishedAtEpochMillis }
            val creators = index.creators
                .mapNotNull { entry -> entry.id.takeIf(String::isNotBlank)?.let { entry.data.toCreator(it) } }
                .dedupeByName()
            if (podcasts.isEmpty()) null else creators to podcasts
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        android.util.Log.w("SearchRepository", "Search index unavailable, reading podcasts instead", e)
        null
    }

    private suspend fun serverFallbackSearch(tokens: List<String>, rawQuery: String): List<Podcast> {
        val queryToken = tokens.firstOrNull { it.length >= 3 } ?: rawQuery
        return try {
            val snapshot = firestore.collection(FirestorePaths.PODCASTS)
                .whereArrayContains("searchTerms", queryToken)
                .limit(30)
                .get()
                .await()
            snapshot.documents.mapNotNull { it.toListedPodcast() }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
