package com.summora.app.ui.category

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.summora.core.common.AppResult
import com.summora.core.model.Podcast
import com.summora.domain.repository.PodcastRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface CategoryUiState {
    data object Loading : CategoryUiState
    data class Success(val results: List<Podcast>) : CategoryUiState
    data class Error(val message: String) : CategoryUiState
}

@HiltViewModel
class CategoryViewModel @Inject constructor(
    private val podcastRepository: PodcastRepository,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    val category: String = checkNotNull(savedStateHandle["category"])

    private val _uiState = MutableStateFlow<CategoryUiState>(CategoryUiState.Loading)
    val uiState: StateFlow<CategoryUiState> = _uiState.asStateFlow()

    init {
        loadCategory(category)
    }

    private fun loadCategory(cat: String) {
        viewModelScope.launch {
            _uiState.value = CategoryUiState.Loading
            podcastRepository.search(cat, limit = 50).collect { result ->
                when (result) {
                    is AppResult.Success -> {
                        _uiState.value = CategoryUiState.Success(result.value)
                    }
                    is AppResult.Failure -> {
                        _uiState.value = CategoryUiState.Error(result.error.toString())
                    }
                }
            }
        }
    }
}
