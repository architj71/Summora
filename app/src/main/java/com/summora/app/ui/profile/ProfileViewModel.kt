package com.summora.app.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.summora.core.common.AppResult
import com.summora.core.model.AppPreferences
import com.summora.core.model.AppTheme
import com.summora.core.model.DownloadsPreference
import com.summora.core.model.User
import com.summora.domain.repository.AuthRepository
import com.summora.domain.repository.LibraryRepository
import com.summora.domain.repository.PreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ProfileUiState(
    val user: User? = null,
    val savedCount: Int = 0,
    val followingCount: Int = 0,
    val historyCount: Int = 0,
    val preferences: AppPreferences = AppPreferences(),
    val interests: Set<String> = emptySet(),
    val isLoading: Boolean = false,
    val error: String? = null
)

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val libraryRepository: LibraryRepository,
    private val preferencesRepository: PreferencesRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProfileUiState(isLoading = true))
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                authRepository.currentUser,
                libraryRepository.observeSavedPodcasts(),
                libraryRepository.observeFollowing(),
                libraryRepository.observeHistory(),
                preferencesRepository.preferencesFlow
            ) { user, savedResult, followingResult, historyResult, preferences ->
                
                val savedCount = if (savedResult is AppResult.Success) savedResult.value.size else 0
                val followingCount = if (followingResult is AppResult.Success) followingResult.value.size else 0
                val historyCount = if (historyResult is AppResult.Success) historyResult.value.size else 0

                ProfileUiState(
                    user = user,
                    savedCount = savedCount,
                    followingCount = followingCount,
                    historyCount = historyCount,
                    preferences = preferences,
                    isLoading = false
                )
            }.catch { e ->
                _uiState.update { it.copy(isLoading = false, error = e.message) }
            }.collect { state ->
                // Interests are loaded separately; keep them when the rest of the state refreshes.
                _uiState.update { current -> state.copy(interests = current.interests) }
            }
        }

        // Reload saved interests whenever the signed-in account changes.
        viewModelScope.launch {
            authRepository.currentUser
                .map { it?.id }
                .distinctUntilChanged()
                .collectLatest { userId ->
                    val interests = if (userId == null) {
                        emptySet()
                    } else {
                        (authRepository.getInterests() as? AppResult.Success)?.value?.toSet() ?: emptySet()
                    }
                    _uiState.update { it.copy(interests = interests) }
                }
        }
    }

    fun updateInterests(interests: Set<String>) {
        val previous = _uiState.value.interests
        _uiState.update { it.copy(interests = interests) }
        viewModelScope.launch {
            val result = authRepository.updateInterests(interests.toList())
            if (result is AppResult.Failure) {
                // Roll back so the screen never shows a selection that wasn't saved.
                _uiState.update { it.copy(interests = previous) }
            }
        }
    }

    fun updateProfile(displayName: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            // Name only: passing null leaves the saved interests untouched.
            val result = authRepository.updateProfile(displayName)
            _uiState.update { 
                it.copy(
                    isLoading = false,
                    error = if (result is AppResult.Failure) result.error.toString() else null
                )
            }
        }
    }

    fun updateLanguage(language: String) {
        viewModelScope.launch { preferencesRepository.updateLanguage(language) }
    }

    fun updateTheme(theme: AppTheme) {
        viewModelScope.launch { preferencesRepository.updateTheme(theme) }
    }

    fun updateDownloadsPreference(preference: DownloadsPreference) {
        viewModelScope.launch { preferencesRepository.updateDownloadsPreference(preference) }
    }

    fun updateNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.updateNotificationsEnabled(enabled) }
    }

    fun signOut() {
        viewModelScope.launch { authRepository.signOut() }
    }

    fun deleteAccount(onSuccess: () -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            when (val result = authRepository.deleteAccount()) {
                is AppResult.Success -> {
                    _uiState.update { it.copy(isLoading = false) }
                    onSuccess()
                }
                is AppResult.Failure -> {
                    _uiState.update { it.copy(isLoading = false) }
                    val message = when (val err = result.error) {
                        is com.summora.core.common.AppError.Remote -> err.message
                        is com.summora.core.common.AppError.Unauthorized -> "Session expired. Please log in again."
                        else -> "Failed to delete account. Please try again."
                    }
                    onError(message)
                }
            }
        }
    }
}
