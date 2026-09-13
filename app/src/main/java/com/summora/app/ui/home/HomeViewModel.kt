package com.summora.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.summora.core.common.AppResult
import com.summora.core.model.Creator
import com.summora.core.model.Podcast
import com.summora.core.model.HistoryPodcast
import com.summora.domain.repository.CreatorRepository
import com.summora.domain.repository.LibraryRepository
import com.summora.domain.repository.PodcastRepository
import com.summora.domain.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val creatorRepository: CreatorRepository,
    private val podcastRepository: PodcastRepository,
    private val libraryRepository: LibraryRepository,
    private val authRepository: AuthRepository
) : ViewModel() {

    private val trendingFlow = podcastRepository.observeTrendingPodcasts()
    private val continueReadingFlow = libraryRepository.observeContinueReading(10)
    private val latestFlow = podcastRepository.observeLatestPodcasts()
    private val featuredCreatorsFlow = creatorRepository.observeFeaturedCreators()
    private val currentUserFlow = authRepository.currentUser

    val uiState: StateFlow<HomeUiState> = combine(
        trendingFlow,
        continueReadingFlow,
        latestFlow,
        featuredCreatorsFlow,
        currentUserFlow
    ) { trending, continueReading, latest, featured, user ->
        // Simplified error handling for mock data
        val trendingList = (trending as? AppResult.Success)?.value ?: emptyList()
        val continueList = (continueReading as? AppResult.Success)?.value ?: emptyList()
        val latestList = (latest as? AppResult.Success)?.value ?: emptyList()
        val featuredList = (featured as? AppResult.Success)?.value ?: emptyList()
        
        val categories = listOf("Business", "Technology", "Health", "Finance", "Self-Help")

        HomeUiState.Success(
            trendingPodcasts = trendingList,
            continueReading = continueList,
            latestPodcasts = latestList,
            featuredCreators = featuredList,
            categories = categories,
            dailyPicks = latestList.take(2),
            userName = user?.displayName
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = HomeUiState.Loading
    )
}

sealed interface HomeUiState {
    data object Loading : HomeUiState
    data class Success(
        val trendingPodcasts: List<Podcast>,
        val continueReading: List<HistoryPodcast>,
        val latestPodcasts: List<Podcast>,
        val featuredCreators: List<Creator>,
        val categories: List<String>,
        val dailyPicks: List<Podcast>,
        val userName: String?
    ) : HomeUiState
    data class Error(val message: String) : HomeUiState
}
