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
import com.summora.domain.repository.PreferencesRepository
import com.summora.domain.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import kotlin.random.Random

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val creatorRepository: CreatorRepository,
    private val podcastRepository: PodcastRepository,
    private val libraryRepository: LibraryRepository,
    private val authRepository: AuthRepository,
    preferencesRepository: PreferencesRepository
) : ViewModel() {

    // Trending and Must-Listen both come from the Home feed; paired to stay within combine's 5 flows.
    private val trendingFlow = combine(
        podcastRepository.observeTrendingPodcasts(),
        podcastRepository.observeFeaturedPodcasts(),
        ::Pair
    )
    // History is "recently opened"; summaries already read to the end don't need continuing.
    private val continueReadingFlow = combine(
        libraryRepository.observeContinueReading(15),
        preferencesRepository.recentlyFinishedIdsFlow
    ) { history, finishedIds ->
        if (history is AppResult.Success) {
            AppResult.Success(history.value.filterNot { it.podcastId in finishedIds }.take(10))
        } else {
            history
        }
    }
    private val latestFlow = podcastRepository.observeLatestPodcasts()
    private val featuredCreatorsFlow = creatorRepository.observeFeaturedCreators()
    private val currentUserFlow = authRepository.currentUser

    val uiState: StateFlow<HomeUiState> = combine(
        trendingFlow,
        continueReadingFlow,
        latestFlow,
        featuredCreatorsFlow,
        currentUserFlow
    ) { (trending, mustListen), continueReading, latest, featured, user ->
        // Simplified error handling for mock data
        val trendingList = (trending as? AppResult.Success)?.value ?: emptyList()
        val continueList = (continueReading as? AppResult.Success)?.value ?: emptyList()
        val latestList = (latest as? AppResult.Success)?.value ?: emptyList()
        val featuredList = (featured as? AppResult.Success)?.value ?: emptyList()
        val mustListenAll = (mustListen as? AppResult.Success)?.value ?: emptyList()

        // Daily Picks: two hand-picked episodes that change every day (a reason to come back),
        // skipping ones already started or already in Latest. Same two all day, on every visit.
        val startedIds = continueList.map { it.podcastId }.toSet()
        val latestIds = latestList.map { it.id }.toSet()
        val dailyPicks = mustListenAll
            .filterNot { it.id in startedIds || it.id in latestIds }
            .shuffled(Random(localEpochDay()))
            .take(2)

        // Rows lower down skip episodes already shown higher up.
        val trendingRow = trendingList.filterNot { podcast -> dailyPicks.any { it.id == podcast.id } }
        val shownAbove = (dailyPicks + latestList + trendingRow).map { it.id }.toSet()
        val mustListenList = mustListenAll.filterNot { it.id in shownAbove }
        
        // Ordered by how many summaries each has (Self-Help ~65, Business ~38, Health ~33,
        // Technology ~31, True Crime ~29, Sports ~22, Finance ~11).
        val categories = listOf("Self-Help", "Business", "Health", "Technology", "True Crime", "Sports", "Finance")

        HomeUiState.Success(
            trendingPodcasts = trendingRow,
            mustListenPodcasts = mustListenList,
            continueReading = continueList,
            latestPodcasts = latestList,
            featuredCreators = featuredList,
            categories = categories,
            dailyPicks = dailyPicks,
            userName = user?.displayName
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = HomeUiState.Loading
    )

    /** Today as days since 1970 in the phone's time zone, so picks change at local midnight. */
    private fun localEpochDay(): Long {
        val now = System.currentTimeMillis()
        return (now + java.util.TimeZone.getDefault().getOffset(now)) / 86_400_000L
    }
}

sealed interface HomeUiState {
    data object Loading : HomeUiState
    data class Success(
        val trendingPodcasts: List<Podcast>,
        val mustListenPodcasts: List<Podcast>,
        val continueReading: List<HistoryPodcast>,
        val latestPodcasts: List<Podcast>,
        val featuredCreators: List<Creator>,
        val categories: List<String>,
        val dailyPicks: List<Podcast>,
        val userName: String?
    ) : HomeUiState
    data class Error(val message: String) : HomeUiState
}
