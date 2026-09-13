package com.summora.data.repository

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.summora.core.common.AppError
import com.summora.core.common.AppResult
import com.summora.core.model.Creator
import com.summora.core.model.FollowingCreator
import com.summora.core.model.HistoryPodcast
import com.summora.core.model.Podcast
import com.summora.core.model.SavedPodcast
import com.summora.data.dto.FollowingCreatorDto
import com.summora.data.dto.HistoryPodcastDto
import com.summora.data.dto.SavedPodcastDto
import com.summora.data.firebase.FirestorePaths
import com.summora.data.firebase.mapper.toFollowingCreator
import com.summora.data.firebase.mapper.toHistoryPodcast
import com.summora.data.firebase.mapper.toSavedPodcast
import com.summora.data.firebase.toAppError
import com.summora.domain.repository.AuthRepository
import com.summora.domain.repository.LibraryRepository
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LibraryRepositoryImpl @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val authRepository: AuthRepository
) : LibraryRepository {

    private fun getUserDocument(userId: String) =
        firestore.collection(FirestorePaths.USERS).document(userId)

    override fun observeSavedPodcasts(): Flow<AppResult<List<SavedPodcast>>> = authRepository.currentUser.flatMapLatest { user ->
        if (user == null) return@flatMapLatest flowOf(AppResult.Success(emptyList()))
        callbackFlow {
            val query = getUserDocument(user.id).collection(FirestorePaths.SAVED)
                .orderBy("savedAt", Query.Direction.DESCENDING)
            val registration = query.addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(AppResult.Failure(error.toAppError()))
                } else if (snapshot != null) {
                    val saved = snapshot.documents.mapNotNull { it.toSavedPodcast() }
                    trySend(AppResult.Success(saved))
                }
            }
            awaitClose { registration.remove() }
        }
    }

    override suspend fun toggleSavedPodcast(podcast: Podcast, isCurrentlySaved: Boolean) {
        val user = authRepository.currentUser.firstOrNull()
        if (user == null || user.isAnonymous) return

        val docRef = getUserDocument(user.id).collection(FirestorePaths.SAVED).document(podcast.id)

        if (isCurrentlySaved) {
            docRef.delete() // Fire and forget for optimistic update
        } else {
            val dto = SavedPodcastDto(
                podcastId = podcast.id,
                title = podcast.title,
                thumbnailUrl = podcast.thumbnailUrl,
                creatorId = podcast.creatorId,
                creatorName = podcast.creatorName,
                durationSeconds = podcast.durationSeconds,
                readingTimeMinutes = podcast.readingTimeMinutes,
                savedAt = System.currentTimeMillis()
            )
            docRef.set(dto, SetOptions.merge())
        }
    }

    override fun isPodcastSaved(podcastId: String): Flow<Boolean> = authRepository.currentUser.flatMapLatest { user ->
        if (user == null) return@flatMapLatest flowOf(false)
        callbackFlow {
            val docRef = getUserDocument(user.id).collection(FirestorePaths.SAVED).document(podcastId)
            val registration = docRef.addSnapshotListener { snapshot, _ ->
                trySend(snapshot?.exists() == true)
            }
            awaitClose { registration.remove() }
        }
    }

    override fun observeHistory(): Flow<AppResult<List<HistoryPodcast>>> = authRepository.currentUser.flatMapLatest { user ->
        if (user == null) return@flatMapLatest flowOf(AppResult.Success(emptyList()))
        callbackFlow {
            val query = getUserDocument(user.id).collection(FirestorePaths.HISTORY)
                .orderBy("lastVisitedAt", Query.Direction.DESCENDING)
            val registration = query.addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(AppResult.Failure(error.toAppError()))
                } else if (snapshot != null) {
                    val history = snapshot.documents.mapNotNull { it.toHistoryPodcast() }
                    trySend(AppResult.Success(history))
                }
            }
            awaitClose { registration.remove() }
        }
    }

    override fun observeContinueReading(limit: Int): Flow<AppResult<List<HistoryPodcast>>> = authRepository.currentUser.flatMapLatest { user ->
        if (user == null) return@flatMapLatest flowOf(AppResult.Success(emptyList()))
        callbackFlow {
            val query = getUserDocument(user.id).collection(FirestorePaths.HISTORY)
                .orderBy("lastVisitedAt", Query.Direction.DESCENDING)
                .limit(limit.toLong())
            val registration = query.addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(AppResult.Failure(error.toAppError()))
                } else if (snapshot != null) {
                    val history = snapshot.documents.mapNotNull { it.toHistoryPodcast() }
                    trySend(AppResult.Success(history))
                }
            }
            awaitClose { registration.remove() }
        }
    }

    override suspend fun addToHistory(podcast: Podcast) {
        val user = authRepository.currentUser.firstOrNull()
        if (user == null || user.isAnonymous) return

        val docRef = getUserDocument(user.id).collection(FirestorePaths.HISTORY).document(podcast.id)
        val snapshot = docRef.get().await()

        val currentTime = System.currentTimeMillis()
        val shouldUpdate = if (snapshot.exists()) {
            val historyPodcast = snapshot.toHistoryPodcast()
            val lastVisited = historyPodcast?.lastVisitedAt ?: 0L
            // Update only if last visit was more than 10 minutes ago
            (currentTime - lastVisited) > 10 * 60 * 1000
        } else {
            true
        }

        if (shouldUpdate) {
            val dto = HistoryPodcastDto(
                podcastId = podcast.id,
                title = podcast.title,
                thumbnailUrl = podcast.thumbnailUrl,
                creatorId = podcast.creatorId,
                creatorName = podcast.creatorName,
                durationSeconds = podcast.durationSeconds,
                readingTimeMinutes = podcast.readingTimeMinutes,
                lastVisitedAt = currentTime
            )
            docRef.set(dto, SetOptions.merge()).await()
        }
    }

    override suspend fun clearHistory() {
        val user = authRepository.currentUser.firstOrNull()
        if (user == null || user.isAnonymous) return

        val collectionRef = getUserDocument(user.id).collection(FirestorePaths.HISTORY)
        val snapshot = collectionRef.get().await()
        
        if (!snapshot.isEmpty) {
            val batch = firestore.batch()
            snapshot.documents.forEach { doc ->
                batch.delete(doc.reference)
            }
            batch.commit().await()
        }
    }

    override suspend fun removeFromHistory(podcastId: String) {
        val user = authRepository.currentUser.firstOrNull()
        if (user == null || user.isAnonymous) return

        getUserDocument(user.id).collection(FirestorePaths.HISTORY).document(podcastId).delete().await()
    }

    override fun observeFollowing(): Flow<AppResult<List<FollowingCreator>>> = authRepository.currentUser.flatMapLatest { user ->
        if (user == null) return@flatMapLatest flowOf(AppResult.Success(emptyList()))
        callbackFlow {
            val query = getUserDocument(user.id).collection(FirestorePaths.FOLLOWING)
                .orderBy("followedAt", Query.Direction.DESCENDING)
            val registration = query.addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(AppResult.Failure(error.toAppError()))
                } else if (snapshot != null) {
                    val following = snapshot.documents.mapNotNull { it.toFollowingCreator() }
                    trySend(AppResult.Success(following))
                }
            }
            awaitClose { registration.remove() }
        }
    }

    override suspend fun toggleFollowing(creator: Creator, isCurrentlyFollowing: Boolean) {
        val user = authRepository.currentUser.firstOrNull()
        if (user == null || user.isAnonymous) return

        val docRef = getUserDocument(user.id).collection(FirestorePaths.FOLLOWING).document(creator.id)

        if (isCurrentlyFollowing) {
            docRef.delete()
        } else {
            val dto = FollowingCreatorDto(
                creatorId = creator.id,
                creatorName = creator.name,
                profileImageUrl = creator.imageUrl,
                subscriberCount = creator.subscriberCount,
                followedAt = System.currentTimeMillis()
            )
            docRef.set(dto, SetOptions.merge())
        }
    }

    override fun isFollowing(creatorId: String): Flow<Boolean> = authRepository.currentUser.flatMapLatest { user ->
        if (user == null) return@flatMapLatest flowOf(false)
        callbackFlow {
            val docRef = getUserDocument(user.id).collection(FirestorePaths.FOLLOWING).document(creatorId)
            val registration = docRef.addSnapshotListener { snapshot, _ ->
                trySend(snapshot?.exists() == true)
            }
            awaitClose { registration.remove() }
        }
    }
}
