package com.summora.data.firebase

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.messaging.FirebaseMessaging
import com.summora.core.common.AppError
import com.summora.core.common.AppResult
import com.summora.core.model.User
import com.summora.data.firebase.mapper.toDomain
import com.summora.domain.repository.AuthRepository
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

import com.google.firebase.auth.GoogleAuthProvider
import com.summora.domain.repository.PreferencesRepository

@Singleton
class FirebaseAuthRepository @Inject constructor(
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore,
    private val messaging: FirebaseMessaging,
    private val preferencesRepository: PreferencesRepository
) : AuthRepository {
    private val _currentUser = kotlinx.coroutines.flow.MutableStateFlow(auth.currentUser?.toDomain())
    
    override val currentUser: Flow<User?> = kotlinx.coroutines.flow.combine(
        _currentUser,
        preferencesRepository.preferencesFlow
    ) { user, prefs ->
        user?.copy(onboardingCompleted = prefs.onboardingCompleted)
    }

    init {
        auth.addAuthStateListener { firebaseAuth ->
            _currentUser.value = firebaseAuth.currentUser?.toDomain()
        }
    }

    override suspend fun signInWithGoogle(idToken: String): AppResult<User> {
        return try {
            val credential = GoogleAuthProvider.getCredential(idToken, null)
            val authResult = auth.signInWithCredential(credential).await()
            val firebaseUser = authResult.user ?: return AppResult.Failure(AppError.Unauthorized)

            val userDocument = firestore.collection(FirestorePaths.USERS).document(firebaseUser.uid)
            val snapshot = userDocument.get().await()
            val onboardingCompleted = snapshot.getBoolean("onboardingCompleted") ?: false
            
            // Save to local cache for fast startup
            preferencesRepository.updateOnboardingCompleted(onboardingCompleted)

            val updateData = mutableMapOf<String, Any>(
                "name" to (firebaseUser.displayName ?: ""),
                "email" to (firebaseUser.email ?: ""),
                "photoUrl" to (firebaseUser.photoUrl?.toString() ?: ""),
                "lastLoginAt" to FieldValue.serverTimestamp()
            )
            
            if (!snapshot.exists()) {
                updateData["createdAt"] = FieldValue.serverTimestamp()
                updateData["onboardingCompleted"] = false
            }

            userDocument.set(updateData, SetOptions.merge()).await()

            runCatching {
                val token = messaging.token.await()
                userDocument.update("fcmTokens", FieldValue.arrayUnion(token)).await()
            }

            val user = firebaseUser.toDomain().copy(onboardingCompleted = onboardingCompleted)
            _currentUser.value = user
            AppResult.Success(user)
        } catch (error: Exception) {
            android.util.Log.e("AuthRepository", "signInWithGoogle failed", error)
            AppResult.Failure(error.toAppError())
        }
    }

    override suspend fun signInAnonymously(): AppResult<User> {
        return try {
            val authResult = auth.signInAnonymously().await()
            val firebaseUser = authResult.user ?: return AppResult.Failure(AppError.Unauthorized)

            // For anonymous users, we might not strictly need a Firestore document immediately,
            // but it's good practice to initialize one if they later link accounts.
            val userDocument = firestore.collection(FirestorePaths.USERS).document(firebaseUser.uid)
            val snapshot = userDocument.get().await()

            if (!snapshot.exists()) {
                userDocument.set(
                    mapOf(
                        "createdAt" to FieldValue.serverTimestamp(),
                        "lastLoginAt" to FieldValue.serverTimestamp(),
                        "onboardingCompleted" to false,
                        "isAnonymous" to true
                    )
                ).await()
            } else {
                userDocument.update("lastLoginAt", FieldValue.serverTimestamp()).await()
            }

            val user = firebaseUser.toDomain().copy(isAnonymous = true, onboardingCompleted = false)
            _currentUser.value = user
            AppResult.Success(user)
        } catch (error: Exception) {
            android.util.Log.e("AuthRepository", "signInAnonymously failed", error)
            AppResult.Failure(error.toAppError())
        }
    }

    override suspend fun completeOnboarding(): AppResult<Unit> {
        return try {
            val firebaseUser = auth.currentUser ?: return AppResult.Failure(AppError.Unauthorized)
            
            val userDocument = firestore.collection(FirestorePaths.USERS).document(firebaseUser.uid)
            userDocument.set(
                mapOf("onboardingCompleted" to true),
                SetOptions.merge()
            ).await()
            
            preferencesRepository.updateOnboardingCompleted(true)
            
            _currentUser.value = _currentUser.value?.copy(onboardingCompleted = true)
            AppResult.Success(Unit)
        } catch (e: Exception) {
            AppResult.Failure(AppError.Unknown(e))
        }
    }

    override suspend fun signOut() {
        auth.signOut()
        preferencesRepository.updateOnboardingCompleted(false)
        // Searches are kept on this device; don't show them to the next person who signs in.
        preferencesRepository.clearRecentSearches()
        _currentUser.value = null
    }

    override suspend fun deleteAccount(): AppResult<Unit> {
        return try {
            val user = auth.currentUser ?: return AppResult.Failure(AppError.Unauthorized)
            val userId = user.uid

            // Best-effort cleanup of user Firestore data
            try {
                val userRef = firestore.collection(FirestorePaths.USERS).document(userId)
                val subcollections = listOf(FirestorePaths.SAVED, FirestorePaths.FOLLOWING, FirestorePaths.HISTORY)
                for (sub in subcollections) {
                    val snapshot = userRef.collection(sub).get().await()
                    for (doc in snapshot.documents) {
                        doc.reference.delete().await()
                    }
                }
                userRef.delete().await()
            } catch (cleanupEx: Exception) {
                android.util.Log.w("FirebaseAuthRepository", "Failed cleaning user data before account deletion: ${cleanupEx.message}")
            }

            // Delete Firebase Auth user
            user.delete().await()
            preferencesRepository.updateOnboardingCompleted(false)
            preferencesRepository.clearRecentSearches()
            _currentUser.value = null
            AppResult.Success(Unit)
        } catch (e: com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException) {
            AppResult.Failure(AppError.Remote("For security reasons, please log in again before deleting your account."))
        } catch (e: Exception) {
            AppResult.Failure(AppError.Unknown(e))
        }
    }

    override suspend fun getInterests(): AppResult<List<String>> {
        return try {
            val user = auth.currentUser ?: return AppResult.Success(emptyList())
            val snapshot = firestore.collection(FirestorePaths.USERS).document(user.uid).get().await()
            val interests = (snapshot.get("interests") as? List<*>)
                ?.filterIsInstance<String>()
                ?.filter { it.isNotBlank() }
                .orEmpty()
            AppResult.Success(interests)
        } catch (e: Exception) {
            AppResult.Failure(e.toAppError())
        }
    }

    override suspend fun updateInterests(interests: List<String>): AppResult<Unit> {
        return try {
            val user = auth.currentUser ?: return AppResult.Failure(AppError.Unauthorized)
            firestore.collection(FirestorePaths.USERS).document(user.uid)
                .set(mapOf("interests" to interests), SetOptions.merge())
                .await()
            AppResult.Success(Unit)
        } catch (e: Exception) {
            AppResult.Failure(e.toAppError())
        }
    }

    override suspend fun updateProfile(displayName: String, interests: List<String>?): AppResult<Unit> {
        return try {
            val user = auth.currentUser ?: return AppResult.Failure(AppError.Unauthorized)
            
            // Update Firebase Auth profile
            val profileUpdates = com.google.firebase.auth.UserProfileChangeRequest.Builder()
                .setDisplayName(displayName)
                .build()
            user.updateProfile(profileUpdates).await()
            user.reload().await() // Refresh user data
            _currentUser.value = auth.currentUser?.toDomain() // Trigger UI update
            
            // Update Firestore user document. Interests are only touched when provided,
            // so editing the name never wipes previously saved interests.
            val updates = mutableMapOf<String, Any>("displayName" to displayName)
            if (interests != null) {
                updates["interests"] = interests
            }
            firestore.collection(FirestorePaths.USERS).document(user.uid)
                .set(updates, SetOptions.merge())
                .await()
                
            AppResult.Success(Unit)
        } catch (e: Exception) {
            AppResult.Failure(AppError.Unknown(e))
        }
    }
}
