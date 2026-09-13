package com.summora.data.source

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.summora.core.common.AppError
import com.summora.core.common.AppResult
import com.summora.core.model.Podcast
import com.summora.data.firebase.FirestorePaths
import com.summora.data.firebase.mapper.toPodcast
import com.summora.data.firebase.toAppError
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.tasks.await
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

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
            val podcasts = snapshot.documents.mapNotNull { it.toPodcast() }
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

    override fun search(query: String, limit: Int): Flow<AppResult<List<Podcast>>> {
        val term = query.trim().lowercase(Locale.ROOT)
        if (term.isBlank()) return flowOf(AppResult.Success(emptyList()))
        return observeQuery(
            firestore.collection(FirestorePaths.PODCASTS)
                .whereArrayContains("searchTerms", term)
                .orderBy("publishedAt", Query.Direction.DESCENDING)
                .limit(limit.coerceIn(1, 50).toLong()),
        )
    }

    override fun observeTrendingPodcasts(): Flow<AppResult<List<Podcast>>> = observeQuery(
        firestore.collection(FirestorePaths.PODCASTS)
            .whereEqualTo("isTrending", true)
            .limit(10)
    )

    override fun observeContinueReading(): Flow<AppResult<List<Podcast>>> = observeQuery(
        firestore.collection(FirestorePaths.PODCASTS)
            .limit(2) // Fallback or basic implementation
    )

    override fun observeLatestPodcasts(): Flow<AppResult<List<Podcast>>> = observeQuery(
        firestore.collection(FirestorePaths.PODCASTS)
            .orderBy("publishedAt", Query.Direction.DESCENDING)
            .limit(10)
    )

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
                    val mapped = snapshot.documents.mapNotNull { it.toPodcast() }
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
