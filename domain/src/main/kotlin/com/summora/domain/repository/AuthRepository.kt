package com.summora.domain.repository

import com.summora.core.common.AppResult
import com.summora.core.model.User
import kotlinx.coroutines.flow.Flow

interface AuthRepository {
    val currentUser: Flow<User?>
    suspend fun signInWithGoogle(idToken: String): AppResult<User>
    suspend fun signInAnonymously(): AppResult<User>
    suspend fun completeOnboarding(): AppResult<Unit>
    suspend fun signOut()
    suspend fun deleteAccount(): AppResult<Unit>
    /** Updates the display name. Interests are only written when [interests] is non-null. */
    suspend fun updateProfile(displayName: String, interests: List<String>? = null): AppResult<Unit>
    suspend fun getInterests(): AppResult<List<String>>
    suspend fun updateInterests(interests: List<String>): AppResult<Unit>
}
