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

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val libraryRepository: LibraryRepository
) : ViewModel() {

    private val _savedPodcasts = MutableStateFlow<List<SavedPodcast>>(emptyList())
    val savedPodcasts: StateFlow<List<SavedPodcast>> = _savedPodcasts.asStateFlow()

    private val _historyPodcasts = MutableStateFlow<List<HistoryPodcast>>(emptyList())
    val historyPodcasts: StateFlow<List<HistoryPodcast>> = _historyPodcasts.asStateFlow()

    private val _followingCreators = MutableStateFlow<List<FollowingCreator>>(emptyList())
    val followingCreators: StateFlow<List<FollowingCreator>> = _followingCreators.asStateFlow()

    init {
        viewModelScope.launch {
            libraryRepository.observeSavedPodcasts().collect { result ->
                if (result is AppResult.Success) {
                    _savedPodcasts.value = result.value
                } else if (result is AppResult.Failure) {
                    android.util.Log.e("LibraryViewModel", "Error observing saved podcasts: ${result.error}")
                }
            }
        }
        viewModelScope.launch {
            libraryRepository.observeHistory().collect { result ->
                if (result is AppResult.Success) {
                    _historyPodcasts.value = result.value
                } else if (result is AppResult.Failure) {
                    android.util.Log.e("LibraryViewModel", "Error observing history: ${result.error}")
                }
            }
        }
        viewModelScope.launch {
            libraryRepository.observeFollowing().collect { result ->
                if (result is AppResult.Success) {
                    _followingCreators.value = result.value
                } else if (result is AppResult.Failure) {
                    android.util.Log.e("LibraryViewModel", "Error observing following: ${result.error}")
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
