package com.summora.app.ui.search

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.summora.core.common.AppResult
import com.summora.core.model.SearchResults
import com.summora.domain.repository.PreferencesRepository
import com.summora.domain.repository.SearchRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface SearchUiState {
    data object Idle : SearchUiState
    data object Loading : SearchUiState
    data class Success(val results: SearchResults) : SearchUiState
    data class Error(val message: String) : SearchUiState
}

@OptIn(FlowPreview::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    private val searchRepository: SearchRepository,
    private val preferencesRepository: PreferencesRepository,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val initialQuery: String? = savedStateHandle["query"]

    val searchQuery = MutableStateFlow(initialQuery ?: "")

    private val _uiState = MutableStateFlow<SearchUiState>(SearchUiState.Idle)
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    /** What this person searched for on this device, newest first. */
    val recentSearches: StateFlow<List<String>> = preferencesRepository.recentSearchesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Topics that come up most in the newest summaries. */
    private val _trendingTopics = MutableStateFlow<List<String>>(emptyList())
    val trendingTopics: StateFlow<List<String>> = _trendingTopics.asStateFlow()

    init {
        // Pre-warm the cache, then pick the trending topics from it.
        viewModelScope.launch {
            searchRepository.initializeCache()
            _trendingTopics.value = runCatching { searchRepository.trendingTopics(TRENDING_TOPIC_COUNT) }
                .getOrDefault(emptyList())
        }

        searchQuery
            .debounce(300)
            .onEach { query ->
                if (query.isBlank()) {
                    _uiState.value = SearchUiState.Idle
                } else {
                    _uiState.value = SearchUiState.Loading
                    try {
                        val results = searchRepository.search(query)
                        _uiState.value = SearchUiState.Success(results)
                    } catch (e: Exception) {
                        _uiState.value = SearchUiState.Error(e.message ?: "Unknown Error")
                    }
                }
            }
            .launchIn(viewModelScope)
    }

    fun onQueryChange(newQuery: String) {
        searchQuery.value = newQuery
    }

    /**
     * Saves the current query as a recent search. Called when the person commits to it (presses
     * search or opens a result), so half-typed queries are never saved.
     */
    fun saveCurrentSearch() {
        val query = searchQuery.value
        if (query.isBlank()) return
        viewModelScope.launch { preferencesRepository.addRecentSearch(query) }
    }

    /** Runs a recent search or a trending topic and moves it to the top of the recent searches. */
    fun onSuggestionClick(query: String) {
        searchQuery.value = query
        viewModelScope.launch { preferencesRepository.addRecentSearch(query) }
    }

    fun removeRecentSearch(query: String) {
        viewModelScope.launch { preferencesRepository.removeRecentSearch(query) }
    }

    fun clearRecentSearches() {
        viewModelScope.launch { preferencesRepository.clearRecentSearches() }
    }

    private companion object {
        const val TRENDING_TOPIC_COUNT = 5
    }
}
