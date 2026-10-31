package com.summora.app.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.summora.core.common.AppResult
import com.summora.core.model.FollowingCreator
import com.summora.core.model.HistoryPodcast
import com.summora.core.model.SavedPodcast
import com.summora.domain.repository.LibraryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class LibraryTab(val index: Int, val title: String) {
    SAVED(0, "Saved"),
    FOLLOWING(1, "Following"),
    HISTORY(2, "History");

    companion object {
        fun fromIndex(index: Int): LibraryTab =
            entries.find { it.index == index } ?: SAVED
    }
}

sealed interface LibraryTabState<out T> {
    data object Loading : LibraryTabState<Nothing>
    data class Success<T>(val items: List<T>) : LibraryTabState<T>
    data class Error(val message: String) : LibraryTabState<Nothing>
}

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val libraryRepository: LibraryRepository
) : ViewModel() {

    private val _savedState = MutableStateFlow<LibraryTabState<SavedPodcast>>(LibraryTabState.Loading)
    val savedState: StateFlow<LibraryTabState<SavedPodcast>> = _savedState.asStateFlow()

    private val _historyState = MutableStateFlow<LibraryTabState<HistoryPodcast>>(LibraryTabState.Loading)
    val historyState: StateFlow<LibraryTabState<HistoryPodcast>> = _historyState.asStateFlow()

    private val _followingState = MutableStateFlow<LibraryTabState<FollowingCreator>>(LibraryTabState.Loading)
    val followingState: StateFlow<LibraryTabState<FollowingCreator>> = _followingState.asStateFlow()

    private val _savedPodcasts = MutableStateFlow<List<SavedPodcast>>(emptyList())
    val savedPodcasts: StateFlow<List<SavedPodcast>> = _savedPodcasts.asStateFlow()

    private val _historyPodcasts = MutableStateFlow<List<HistoryPodcast>>(emptyList())
    val historyPodcasts: StateFlow<List<HistoryPodcast>> = _historyPodcasts.asStateFlow()

    private val _followingCreators = MutableStateFlow<List<FollowingCreator>>(emptyList())
    val followingCreators: StateFlow<List<FollowingCreator>> = _followingCreators.asStateFlow()

    init {
        observeSaved()
        observeHistory()
        observeFollowing()
    }

    private fun com.summora.core.common.AppError.toUserMessage(defaultMsg: String): String = when (this) {
        is com.summora.core.common.AppError.Remote -> message
        is com.summora.core.common.AppError.Local -> message
        is com.summora.core.common.AppError.NetworkUnavailable -> "Network unavailable. Please check your connection."
        is com.summora.core.common.AppError.Unauthorized -> "Please sign in to view this content."
        is com.summora.core.common.AppError.NotFound -> "Content not found."
        is com.summora.core.common.AppError.Unknown -> cause?.message ?: defaultMsg
    }

    fun observeSaved() {
        viewModelScope.launch {
            _savedState.value = LibraryTabState.Loading
            libraryRepository.observeSavedPodcasts().collect { result ->
                when (result) {
                    is AppResult.Success -> {
                        _savedPodcasts.value = result.value
                        _savedState.value = LibraryTabState.Success(result.value)
                    }
                    is AppResult.Failure -> {
                        android.util.Log.e("LibraryViewModel", "Error observing saved podcasts: ${result.error}")
                        _savedState.value = LibraryTabState.Error(result.error.toUserMessage("Failed to load saved podcasts"))
                    }
                }
            }
        }
    }

    fun observeHistory() {
        viewModelScope.launch {
            _historyState.value = LibraryTabState.Loading
            libraryRepository.observeHistory().collect { result ->
                when (result) {
                    is AppResult.Success -> {
                        _historyPodcasts.value = result.value
                        _historyState.value = LibraryTabState.Success(result.value)
                    }
                    is AppResult.Failure -> {
                        android.util.Log.e("LibraryViewModel", "Error observing history: ${result.error}")
                        _historyState.value = LibraryTabState.Error(result.error.toUserMessage("Failed to load reading history"))
                    }
                }
            }
        }
    }

    fun observeFollowing() {
        viewModelScope.launch {
            _followingState.value = LibraryTabState.Loading
            libraryRepository.observeFollowing().collect { result ->
                when (result) {
                    is AppResult.Success -> {
                        _followingCreators.value = result.value
                        _followingState.value = LibraryTabState.Success(result.value)
                    }
                    is AppResult.Failure -> {
                        android.util.Log.e("LibraryViewModel", "Error observing following: ${result.error}")
                        _followingState.value = LibraryTabState.Error(result.error.toUserMessage("Failed to load following creators"))
                    }
                }
            }
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            try {
                libraryRepository.clearHistory()
            } catch (e: Exception) {
                android.util.Log.e("LibraryViewModel", "Error clearing history", e)
            }
        }
    }

    fun removeFromHistory(podcastId: String) {
        viewModelScope.launch {
            try {
                libraryRepository.removeFromHistory(podcastId)
            } catch (e: Exception) {
                android.util.Log.e("LibraryViewModel", "Error removing from history", e)
            }
        }
    }
}
