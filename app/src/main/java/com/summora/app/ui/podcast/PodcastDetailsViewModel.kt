package com.summora.app.ui.podcast

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.summora.core.common.AppResult
import com.summora.core.model.Podcast
import com.summora.domain.repository.AiRepository
import com.summora.domain.repository.AuthRepository
import com.summora.domain.repository.LibraryRepository
import com.summora.domain.repository.PodcastRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

data class ContextualExplanationState(
    val isVisible: Boolean = false,
    val selectedText: String = "",
    val isLoading: Boolean = false,
    val inPodcastExplanation: String = "",
    val generalExplanation: String = "",
    val rawExplanation: String = "",
    val error: String? = null
)

fun parseContextualExplanation(rawText: String): Pair<String, String> {
    if (rawText.isBlank()) return Pair("", "")

    val inPodcastRegex = Regex("(?i)(\\*\\*\\s*In this podcast\\s*\\*\\*|###?\\s*In this podcast|In this podcast:?)")
    val generalMeaningRegex = Regex("(?i)(\\*\\*\\s*General meaning\\s*\\*\\*|###?\\s*General meaning|General meaning:?)")

    val generalMatch = generalMeaningRegex.find(rawText)

    if (generalMatch != null) {
        val inPodcastPart = rawText.substring(0, generalMatch.range.first)
            .replace(inPodcastRegex, "")
            .trim()
        val generalPart = rawText.substring(generalMatch.range.last + 1)
            .trim()
        return Pair(inPodcastPart, generalPart)
    } else {
        val inPodcastMatch = inPodcastRegex.find(rawText)
        if (inPodcastMatch != null) {
            val inPodcastPart = rawText.substring(inPodcastMatch.range.last + 1).trim()
            return Pair(inPodcastPart, "")
        }
        return Pair(rawText.trim(), "")
    }
}

@HiltViewModel
class PodcastDetailsViewModel @Inject constructor(
    private val podcastRepository: PodcastRepository,
    private val libraryRepository: LibraryRepository,
    private val authRepository: AuthRepository,
    private val aiRepository: AiRepository,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val podcastId: String = checkNotNull(savedStateHandle["podcastId"])

    private val _uiState = MutableStateFlow<PodcastDetailsUiState>(PodcastDetailsUiState.Loading)
    val uiState: StateFlow<PodcastDetailsUiState> = _uiState.asStateFlow()

    private val _contextualState = MutableStateFlow(ContextualExplanationState())
    val contextualState: StateFlow<ContextualExplanationState> = _contextualState.asStateFlow()

    private var explanationJob: Job? = null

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

    fun explainSelectedText(selectedText: String, podcast: Podcast) {
        val trimmed = selectedText.trim()
        if (trimmed.isBlank()) return

        explanationJob?.cancel()

        _contextualState.value = ContextualExplanationState(
            isVisible = true,
            selectedText = trimmed,
            isLoading = true,
            error = null
        )

        explanationJob = viewModelScope.launch {
            val relevantContext = findRelevantContext(trimmed, podcast)
            var accumulatedText = ""

            aiRepository.explainContextualSelection(trimmed, podcast, relevantContext).collectLatest { result ->
                when (result) {
                    is AppResult.Success -> {
                        accumulatedText += result.value
                        val (inPodcast, general) = parseContextualExplanation(accumulatedText)
                        _contextualState.value = _contextualState.value.copy(
                            isLoading = false,
                            rawExplanation = accumulatedText,
                            inPodcastExplanation = inPodcast,
                            generalExplanation = general
                        )
                    }
                    is AppResult.Failure -> {
                        val message = when (val e = result.error) {
                            is com.summora.core.common.AppError.Remote -> e.message
                            is com.summora.core.common.AppError.Local -> e.message
                            else -> "Failed to generate explanation. Please try again."
                        }
                        _contextualState.value = _contextualState.value.copy(
                            isLoading = false,
                            error = message
                        )
                    }
                }
            }
        }
    }

    fun retryContextualExplanation(podcast: Podcast) {
        val currentText = _contextualState.value.selectedText
        if (currentText.isNotBlank()) {
            explainSelectedText(currentText, podcast)
        }
    }

    fun dismissContextualExplanation() {
        explanationJob?.cancel()
        explanationJob = null
        _contextualState.value = _contextualState.value.copy(
            isVisible = false,
            isLoading = false
        )
    }

    private fun findRelevantContext(selectedText: String, podcast: Podcast): String {
        val lower = selectedText.lowercase(Locale.ROOT)
        // 1. Check if selected text is inside any summarySection
        val matchingSection = podcast.summarySections.firstOrNull { 
            it.content.lowercase(Locale.ROOT).contains(lower) || it.heading.lowercase(Locale.ROOT).contains(lower)
        }
        if (matchingSection != null) {
            return "Section '${matchingSection.heading}': ${matchingSection.content}"
        }

        // 2. Check if selected text is in key takeaways
        val matchingTakeaway = podcast.keyTakeaways.firstOrNull { it.lowercase(Locale.ROOT).contains(lower) }
        if (matchingTakeaway != null) {
            return "Key Takeaway: $matchingTakeaway"
        }

        // 3. Fallback to TLDR
        return if (podcast.tldr.isNotBlank()) "Overview: ${podcast.tldr}" else ""
    }
}

sealed interface PodcastDetailsUiState {
    data object Loading : PodcastDetailsUiState
    data class Success(val podcast: Podcast, val isBookmarked: Boolean) : PodcastDetailsUiState
    data class Error(val message: String) : PodcastDetailsUiState
}
