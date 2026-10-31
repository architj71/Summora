package com.summora.data.source

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.summora.core.common.AppError
import com.summora.core.common.AppResult
import com.summora.core.model.Creator
import com.summora.data.firebase.FirestorePaths
import com.summora.data.firebase.mapper.toCreator
import com.summora.data.firebase.toAppError
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RemoteCreatorDataSource @Inject constructor(
    private val firestore: FirebaseFirestore,
) : CreatorDataSource {
    private val preferredFeaturedSequence = listOf(
        "raj shamani",
        "call her daddy",
        "nikhil kamath",
        "mel robbins",
        "joe rogan",
        "diary of a ceo",
        "the ranveer show",
        "crime junkie"
    )

    private fun getPreferredSequenceRank(name: String): Int {
        val lower = name.trim().lowercase(Locale.ROOT)
        val index = preferredFeaturedSequence.indexOfFirst { key ->
            lower.contains(key) || key.contains(lower)
        }
        return if (index != -1) index else Int.MAX_VALUE
    }

    private fun List<Creator>.dedupeByChannelOrName(): List<Creator> =
        sortedWith(
            compareByDescending<Creator> { it.id == it.youtubeChannelId }
                .thenByDescending { it.updatedAtEpochMillis }
                .thenBy { it.name }
        ).distinctBy { creator ->
            creator.name.trim().lowercase(Locale.ROOT)
        }.sortedBy { it.name.lowercase(Locale.ROOT) }

    private fun List<Creator>.sortFeaturedCreators(): List<Creator> {
        val deduped = sortedWith(
            compareByDescending<Creator> { it.id == it.youtubeChannelId }
                .thenByDescending { it.updatedAtEpochMillis }
                .thenBy { it.name }
        ).distinctBy { creator ->
            creator.name.trim().lowercase(Locale.ROOT)
        }

        return deduped.sortedWith(
            compareBy<Creator> { it.featuredOrder }
                .thenBy { getPreferredSequenceRank(it.name) }
                .thenBy { it.name.lowercase(Locale.ROOT) }
        )
    }

    override fun observeCreators(): Flow<AppResult<List<Creator>>> = callbackFlow {
        val registration = firestore.collection(FirestorePaths.CREATORS)
            .orderBy("name", Query.Direction.ASCENDING)
            .addSnapshotListener { snapshot, error ->
                when {
                    error != null -> trySend(AppResult.Failure(error.toAppError()))
                    snapshot == null -> trySend(AppResult.Failure(AppError.Remote("Creator snapshot was empty")))
                    else -> trySend(AppResult.Success(snapshot.documents.mapNotNull { it.toCreator() }.dedupeByChannelOrName()))
                }
            }
        awaitClose { registration.remove() }
    }

    override fun observeCreator(creatorId: String): Flow<AppResult<Creator>> = callbackFlow {
        val registration = firestore.collection(FirestorePaths.CREATORS)
            .document(creatorId)
            .addSnapshotListener { snapshot, error ->
                when {
                    error != null -> trySend(AppResult.Failure(error.toAppError()))
                    snapshot?.exists() != true -> trySend(AppResult.Failure(AppError.NotFound))
                    else -> snapshot.toCreator()?.let { trySend(AppResult.Success(it)) }
                        ?: trySend(AppResult.Failure(AppError.Remote("Creator data was invalid")))
                }
            }
        awaitClose { registration.remove() }
    }

    override fun observeFeaturedCreators(): Flow<AppResult<List<Creator>>> = callbackFlow {
        val registration = firestore.collection(FirestorePaths.CREATORS)
            .whereEqualTo("isFeatured", true)
            .addSnapshotListener { snapshot, error ->
                when {
                    error != null -> trySend(AppResult.Failure(error.toAppError()))
                    snapshot == null -> trySend(AppResult.Failure(AppError.Remote("Creator snapshot was empty")))
                    else -> trySend(AppResult.Success(snapshot.documents.mapNotNull { it.toCreator() }.sortFeaturedCreators()))
                }
            }
        awaitClose { registration.remove() }
    }
}
