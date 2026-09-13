package com.summora.app.ui.creator

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.summora.core.common.AppResult
import com.summora.core.model.Creator
import com.summora.core.model.Podcast
import com.summora.domain.repository.CreatorRepository
import com.summora.domain.repository.PodcastRepository
import com.summora.domain.repository.LibraryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class CreatorViewModel @Inject constructor(
    private val creatorRepository: CreatorRepository,
    private val podcastRepository: PodcastRepository,
    private val libraryRepository: LibraryRepository,
    private val authRepository: com.summora.domain.repository.AuthRepository,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val creatorId: String = checkNotNull(savedStateHandle["creatorId"])

    private val _uiState = MutableStateFlow<CreatorUiState>(CreatorUiState.Loading)
    val uiState: StateFlow<CreatorUiState> = _uiState.asStateFlow()

    private var isPaginating = false
    private var hasMorePodcasts = true
    private var currentPodcasts = mutableListOf<Podcast>()
    private var currentCreator: Creator? = null
    private var currentIsFollowing: Boolean = false

    private val _showAuthGuard = kotlinx.coroutines.flow.MutableSharedFlow<Unit>()
    val showAuthGuard = _showAuthGuard.asSharedFlow()

    init {
        loadData()
    }

    private fun loadData() {
        _uiState.value = CreatorUiState.Loading
        
        creatorRepository.observeCreator(creatorId)
            .combine(libraryRepository.isFollowing(creatorId)) { result, isFollowing ->
                when (result) {
                    is AppResult.Success -> {
                        currentCreator = result.value
                        currentIsFollowing = isFollowing
                        
                        if (currentPodcasts.isEmpty() && !isPaginating && hasMorePodcasts) {
                            loadNextPage()
                        } else {
                            _uiState.value = CreatorUiState.Success(
                                creator = result.value,
                                podcasts = currentPodcasts.toList(),
                                isFollowing = isFollowing,
                                isLoadingMore = isPaginating,
                                hasMore = hasMorePodcasts
                            )
                        }
                    }
                    is AppResult.Failure -> {
                        _uiState.value = CreatorUiState.Error("Failed to load creator: ${result.error}")
                    }
                }
            }
            .catch { _uiState.value = CreatorUiState.Error(it.message ?: "Unknown Error") }
            .launchIn(viewModelScope)
    }

    fun loadNextPage() {
        if (isPaginating || !hasMorePodcasts) return
        val creator = currentCreator ?: return
        
        isPaginating = true
        
        if (currentPodcasts.isNotEmpty()) {
            _uiState.value = CreatorUiState.Success(
                creator = creator,
                podcasts = currentPodcasts.toList(),
                isFollowing = currentIsFollowing,
                isLoadingMore = true,
                hasMore = hasMorePodcasts
            )
        }

        viewModelScope.launch {
            val lastVisibleMillis = currentPodcasts.lastOrNull()?.publishedAtEpochMillis
            val result = podcastRepository.getPodcastsForCreatorPaginated(creatorId, 20, lastVisibleMillis)
            
            isPaginating = false
            
            when (result) {
                is AppResult.Success -> {
                    val newPodcasts = result.value
                    if (newPodcasts.size < 20) {
                        hasMorePodcasts = false
                    }
                    
                    // Prevent duplicates
                    val existingIds = currentPodcasts.map { it.id }.toSet()
                    val uniqueNewPodcasts = newPodcasts.filter { it.id !in existingIds }
                    
                    currentPodcasts.addAll(uniqueNewPodcasts)
                    _uiState.value = CreatorUiState.Success(
                        creator = creator,
                        podcasts = currentPodcasts.toList(),
                        isFollowing = currentIsFollowing,
                        isLoadingMore = false,
                        hasMore = hasMorePodcasts
                    )
                }
                is AppResult.Failure -> {
                    _uiState.value = CreatorUiState.Success(
                        creator = creator,
                        podcasts = currentPodcasts.toList(),
                        isFollowing = currentIsFollowing,
                        isLoadingMore = false,
                        hasMore = hasMorePodcasts,
                        error = "Failed to load more: ${result.error}"
                    )
                }
            }
        }
    }

    fun toggleFollow(creator: Creator, isCurrentlyFollowing: Boolean) {
        viewModelScope.launch {
            val user = authRepository.currentUser.firstOrNull()
            if (user == null || user.isAnonymous) {
                _showAuthGuard.emit(Unit)
                return@launch
            }
            
            val currentState = _uiState.value
            if (currentState is CreatorUiState.Success) {
                _uiState.value = currentState.copy(isFollowing = !isCurrentlyFollowing)
            }
            libraryRepository.toggleFollowing(creator, isCurrentlyFollowing)
        }
    }
}

sealed interface CreatorUiState {
    data object Loading : CreatorUiState
    data class Success(
        val creator: Creator, 
        val podcasts: List<Podcast>, 
        val isFollowing: Boolean,
        val isLoadingMore: Boolean = false,
        val hasMore: Boolean = true,
        val error: String? = null
    ) : CreatorUiState
    data class Error(val message: String) : CreatorUiState
}
