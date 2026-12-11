package com.summora.data.source

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.summora.core.common.AppError
import com.summora.core.common.AppResult
import com.summora.core.common.map
import com.summora.core.model.Podcast
import com.summora.data.firebase.FirestorePaths
import com.summora.data.firebase.mapper.toListedPodcast
import com.summora.data.firebase.mapper.toPodcast
import com.summora.data.firebase.toAppError
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import com.summora.data.firebase.dto.FeedDto
import com.summora.data.firebase.dto.SearchIndexPodcastDto
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.tasks.await
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

private val SEARCH_STOP_WORDS = setOf(
    "the", "and", "for", "with", "from", "this", "that", "what", "how", "why", "who",
    "about", "does", "are", "was", "his", "her", "their", "you", "your", "can", "should",
    "tell", "explain", "podcast", "podcasts", "episode",
)

@Singleton
class RemotePodcastDataSource @Inject constructor(
    private val firestore: FirebaseFirestore,
) : PodcastDataSource {
    override fun observePodcasts(
        creatorId: String,
        pageSize: Int,
    ): Flow<AppResult<List<Podcast>>> = observeQuery(
        firestore.collection(FirestorePaths.PODCASTS)
            .whereEqualTo("creatorId", creatorId)
            .orderBy("publishedAt", Query.Direction.DESCENDING)
            .limit(pageSize.coerceIn(1, 100).toLong()),
    )

    override suspend fun getPodcastsForCreatorPaginated(
        creatorId: String,
        limit: Int,
        lastVisibleMillis: Long?
    ): AppResult<List<Podcast>> {
        // The creator's feed (1 small read) has all their browsable podcasts as cards. The first
        // page re-reads it so it's fresh; later pages are served from that copy.
        val feed = if (lastVisibleMillis == null) {
            loadCreatorFeed(creatorId)?.also { creatorFeeds[creatorId] = it }
        } else {
            creatorFeeds[creatorId]
        }
        if (feed != null) {
            val page = feed
                .filter { lastVisibleMillis == null || it.publishedAtEpochMillis < lastVisibleMillis }
                .take(limit)
            return AppResult.Success(page)
        }

        // No feed yet (backend hasn't written it) or it couldn't be read: query the podcasts.
        return try {
            var query = firestore.collection(FirestorePaths.PODCASTS)
                .whereEqualTo("creatorId", creatorId)
                .orderBy("publishedAt", Query.Direction.DESCENDING)
                .limit(limit.toLong())

            if (lastVisibleMillis != null) {
                // Convert epoch millis back to Firebase Timestamp for startAfter
                val timestamp = com.google.firebase.Timestamp(
                    lastVisibleMillis / 1000,
                    ((lastVisibleMillis % 1000) * 1000000).toInt()
                )
                query = query.startAfter(timestamp)
            }

            val snapshot = query.get().await()
            val podcasts = snapshot.documents.mapNotNull { it.toListedPodcast() }
            AppResult.Success(podcasts)
        } catch (e: Exception) {
            AppResult.Failure(e.toAppError())
        }
    }

    override fun observePodcast(podcastId: String): Flow<AppResult<Podcast>> = callbackFlow {
        val registration = firestore.collection(FirestorePaths.PODCASTS)
            .document(podcastId)
            .addSnapshotListener { snapshot, error ->
                when {
                    error != null -> trySend(AppResult.Failure(error.toAppError()))
                    snapshot?.exists() != true -> trySend(AppResult.Failure(AppError.NotFound))
                    else -> {
                        val podcast = snapshot.toPodcast()
                        android.util.Log.d("RemoteDataSource", "Mapped Podcast: title=${podcast?.title}, topics=${podcast?.topics?.size}, keys=${podcast?.keyTakeaways?.size}, tldr length=${podcast?.tldr?.length}, summarySections size=${podcast?.summarySections?.size}")
                        if (podcast != null) trySend(AppResult.Success(podcast))
                        else trySend(AppResult.Failure(AppError.Remote("Podcast data was invalid")))
                    }
                }
            }
        awaitClose { registration.remove() }
    }

    /**
     * Matches podcasts whose `searchTerms` contain any meaningful word from the query.
     *
     * Uses array-contains-any without orderBy so it only needs Firestore's automatic
     * single-field index (array-contains + orderBy(publishedAt) requires a composite
     * index that does not exist in production). Ranking happens client-side.
     */
    override fun search(query: String, limit: Int): Flow<AppResult<List<Podcast>>> {
        val tokens = query.lowercase(Locale.ROOT)
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 3 && it !in SEARCH_STOP_WORDS }
            .distinct()
            .take(10) // array-contains-any accepts at most 10 values
        if (tokens.isEmpty()) return flowOf(AppResult.Success(emptyList()))

        val resultLimit = limit.coerceIn(1, 50)
        // Each matched document is a read. Ask AI uses the top 5, so fetching 15 candidates
        // leaves room for ranking while halving the reads per question.
        val fetchLimit = (resultLimit * 3).coerceIn(15, 50)
        return observeQuery(
            firestore.collection(FirestorePaths.PODCASTS)
                .whereArrayContainsAny("searchTerms", tokens)
                .limit(fetchLimit.toLong()),
        ).map { result ->
            result.map { podcasts -> rankByTokenMatches(podcasts, tokens).take(resultLimit) }
        }
    }

    private fun rankByTokenMatches(podcasts: List<Podcast>, tokens: List<String>): List<Podcast> =
        podcasts.sortedWith(
            compareByDescending<Podcast> { podcast ->
                val haystack = buildString {
                    append(podcast.title.lowercase(Locale.ROOT)).append(' ')
                    podcast.topics.forEach { append(it.lowercase(Locale.ROOT)).append(' ') }
                    append(podcast.tldr.lowercase(Locale.ROOT))
                }
                tokens.count { haystack.contains(it) }
            }.thenByDescending { it.publishedAtEpochMillis }
        )

    override fun observeTrendingPodcasts(): Flow<AppResult<List<Podcast>>> = observeHomeFeed(
        pick = { it.trending },
        fallback = firestore.collection(FirestorePaths.PODCASTS)
            .whereEqualTo("isTrending", true)
            .limit(10)
    )

    override fun observeContinueReading(): Flow<AppResult<List<Podcast>>> = observeQuery(
        firestore.collection(FirestorePaths.PODCASTS)
            .limit(2) // Fallback or basic implementation
    )

    override fun observeLatestPodcasts(): Flow<AppResult<List<Podcast>>> = observeHomeFeed(
        pick = { it.latest },
        fallback = firestore.collection(FirestorePaths.PODCASTS)
            .orderBy("publishedAt", Query.Direction.DESCENDING)
            .limit(10)
    )

    override fun observeFeaturedPodcasts(): Flow<AppResult<List<Podcast>>> = observeHomeFeed(
        pick = { it.featured },
        fallback = firestore.collection(FirestorePaths.PODCASTS)
            .whereEqualTo("featured", true)
            .limit(20)
    )

    /** Creator feeds read this session, for paging through a creator's list without re-reading. */
    private val creatorFeeds = ConcurrentHashMap<String, List<Podcast>>()

    /**
     * Home lists come from search_index/home: one small document of card fields, updated live,
     * instead of 10 full podcast documents per list. Falls back to [fallback] while the feed
     * is missing, unreadable or a version this app doesn't know.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeHomeFeed(
        pick: (FeedDto) -> List<SearchIndexPodcastDto>,
        fallback: Query,
    ): Flow<AppResult<List<Podcast>>> =
        observeFeed(FirestorePaths.HOME_FEED)
            .distinctUntilChanged()
            .flatMapLatest { feed ->
                if (feed == null) observeQuery(fallback) else flowOf(AppResult.Success(pick(feed).toPodcasts()))
            }

    /** Emits the feed document, or null when it's missing, unreadable or an unknown version. */
    private fun observeFeed(documentId: String): Flow<FeedDto?> = callbackFlow {
        val registration = firestore.collection(FirestorePaths.SEARCH_INDEX)
            .document(documentId)
            .addSnapshotListener { snapshot, error ->
                val feed = if (error == null && snapshot?.exists() == true) {
                    runCatching { snapshot.toObject(FeedDto::class.java) }.getOrNull()
                        ?.takeIf { it.version == FirestorePaths.FEED_VERSION }
                } else {
                    null
                }
                trySend(feed)
            }
        awaitClose { registration.remove() }
    }

    private suspend fun loadCreatorFeed(creatorId: String): List<Podcast>? = try {
        val snapshot = firestore.collection(FirestorePaths.SEARCH_INDEX)
            .document(FirestorePaths.CREATOR_FEED_PREFIX + creatorId)
            .get()
            .await()
        if (snapshot.exists()) {
            snapshot.toObject(FeedDto::class.java)
                ?.takeIf { it.version == FirestorePaths.FEED_VERSION }
                ?.podcasts
                ?.toPodcasts()
        } else {
            null
        }
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        android.util.Log.w("RemoteDataSource", "Creator feed unavailable, querying podcasts instead", e)
        null
    }

    private fun List<SearchIndexPodcastDto>.toPodcasts(): List<Podcast> =
        filterNot { it.data.archived }
            .mapNotNull { entry -> entry.id.takeIf(String::isNotBlank)?.let { entry.data.toPodcast(it) } }

    private fun observeQuery(query: Query): Flow<AppResult<List<Podcast>>> = callbackFlow {
        android.util.Log.d("RemoteDataSource", "Starting to observe query: ${query}")
        val registration = query.addSnapshotListener { snapshot, error ->
            when {
                error != null -> {
                    android.util.Log.e("RemoteDataSource", "Firestore query failed: ${error.message}", error)
                    trySend(AppResult.Failure(error.toAppError()))
                }
                snapshot == null -> {
                    android.util.Log.e("RemoteDataSource", "Firestore snapshot is null")
                    trySend(AppResult.Failure(AppError.Remote("Podcast snapshot was empty")))
                }
                else -> {
                    android.util.Log.d("RemoteDataSource", "Received snapshot with ${snapshot.documents.size} documents")
                    val mapped = snapshot.documents.mapNotNull { it.toListedPodcast() }
                    android.util.Log.d("RemoteDataSource", "Mapped to ${mapped.size} Podcast objects")
                    trySend(AppResult.Success(mapped))
                }
            }
        }
        awaitClose { 
            android.util.Log.d("RemoteDataSource", "Closing snapshot listener for query")
            registration.remove() 
        }
    }

    override fun getTranscriptChunks(podcastId: String): Flow<AppResult<List<String>>> = callbackFlow {
        val query = firestore.collection(FirestorePaths.PODCASTS)
            .document(podcastId)
            .collection("transcript_chunks")
            .orderBy("index")
            
        val registration = query.addSnapshotListener { snapshot, error ->
            when {
                error != null -> trySend(AppResult.Failure(error.toAppError()))
                snapshot == null -> trySend(AppResult.Success(emptyList()))
                else -> {
                    val chunks = snapshot.documents.mapNotNull { it.getString("text") }
                    trySend(AppResult.Success(chunks))
                }
            }
        }
        awaitClose { registration.remove() }
    }
}
