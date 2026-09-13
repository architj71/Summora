package com.summora.app.ui.search

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.summora.core.common.AppResult
import com.summora.core.model.SearchResults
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
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val initialQuery: String? = savedStateHandle["query"]

    val searchQuery = MutableStateFlow(initialQuery ?: "")

    private val _uiState = MutableStateFlow<SearchUiState>(SearchUiState.Idle)
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    init {
        // Pre-warm the cache
        viewModelScope.launch {
            searchRepository.initializeCache()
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
}
