package com.summora.app.ui.podcast

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.summora.core.common.AppResult
import com.summora.core.model.Podcast
import com.summora.domain.repository.LibraryRepository
import com.summora.domain.repository.PodcastRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PodcastDetailsViewModel @Inject constructor(
    private val podcastRepository: PodcastRepository,
    private val libraryRepository: LibraryRepository,
    private val authRepository: com.summora.domain.repository.AuthRepository,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val podcastId: String = checkNotNull(savedStateHandle["podcastId"])

    private val _uiState = MutableStateFlow<PodcastDetailsUiState>(PodcastDetailsUiState.Loading)
    val uiState: StateFlow<PodcastDetailsUiState> = _uiState.asStateFlow()

    init {
        loadPodcast()
    }

    private fun loadPodcast() {
        podcastRepository.observePodcast(podcastId)
            .combine(libraryRepository.isPodcastSaved(podcastId)) { result, isBookmarked ->
                when (result) {
                    is AppResult.Success -> {
                        // Add to history when loaded
                        libraryRepository.addToHistory(result.value)
                        PodcastDetailsUiState.Success(result.value, isBookmarked)
                    }
                    is AppResult.Failure -> PodcastDetailsUiState.Error("Failed to load podcast: ${result.error}")
                }
            }
            .catch { _uiState.value = PodcastDetailsUiState.Error(it.message ?: "Unknown Error") }
            .onEach { _uiState.value = it }
            .launchIn(viewModelScope)
    }

    private val _showAuthGuard = MutableSharedFlow<Unit>()
    val showAuthGuard = _showAuthGuard.asSharedFlow()
    
    private val _showSavedSuccess = MutableSharedFlow<Unit>()
    val showSavedSuccess = _showSavedSuccess.asSharedFlow()

    fun toggleBookmark(podcast: Podcast, isCurrentlyBookmarked: Boolean) {
        viewModelScope.launch {
            val user = authRepository.currentUser.firstOrNull()
            if (user == null || user.isAnonymous) {
                _showAuthGuard.emit(Unit)
                return@launch
            }
            
            val currentState = _uiState.value
            if (currentState is PodcastDetailsUiState.Success) {
                _uiState.value = currentState.copy(isBookmarked = !isCurrentlyBookmarked)
                if (!isCurrentlyBookmarked) {
                    _showSavedSuccess.emit(Unit)
                }
            }
            libraryRepository.toggleSavedPodcast(podcast, isCurrentlyBookmarked)
        }
    }
}

sealed interface PodcastDetailsUiState {
    data object Loading : PodcastDetailsUiState
    data class Success(val podcast: Podcast, val isBookmarked: Boolean) : PodcastDetailsUiState
    data class Error(val message: String) : PodcastDetailsUiState
}
