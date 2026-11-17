package com.summora.app.ui.podcast

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.summora.app.ui.review.SessionProblems
import com.summora.core.common.AppResult
import com.summora.core.model.Podcast
import com.summora.domain.analytics.AnalyticsEvent
import com.summora.domain.analytics.AnalyticsTracker
import com.summora.domain.repository.AiRepository
import com.summora.domain.repository.AuthRepository
import com.summora.domain.repository.LibraryRepository
import com.summora.domain.repository.PodcastRepository
import com.summora.domain.repository.PreferencesRepository
import com.summora.domain.review.ReviewPromptPolicy
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.TimeZone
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
    private val analytics: AnalyticsTracker,
    private val preferencesRepository: PreferencesRepository,
    private val sessionProblems: SessionProblems,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val podcastId: String = checkNotNull(savedStateHandle["podcastId"])

    private val _uiState = MutableStateFlow<PodcastDetailsUiState>(PodcastDetailsUiState.Loading)
    val uiState: StateFlow<PodcastDetailsUiState> = _uiState.asStateFlow()

    private val _contextualState = MutableStateFlow(ContextualExplanationState())
    val contextualState: StateFlow<ContextualExplanationState> = _contextualState.asStateFlow()

    private var explanationJob: Job? = null

    // Declared before init so it is initialised before loadPodcast() can emit.
    private var historyRecorded = false
    private var openLogged = false
    private var openedAtMillis = 0L
    private var finishedLogged = false
    private var finishJob: Job? = null

    init {
        loadPodcast()
    }

    private fun loadPodcast() {
        podcastRepository.observePodcast(podcastId)
            .combine(libraryRepository.isPodcastSaved(podcastId)) { result, isBookmarked ->
                when (result) {
                    is AppResult.Success -> {
                        recordHistoryOnce(result.value)
                        logOpenOnce(result.value)
                        PodcastDetailsUiState.Success(result.value, isBookmarked)
                    }
                    is AppResult.Failure -> {
                        sessionProblems.report()
                        PodcastDetailsUiState.Error("Failed to load podcast: ${result.error}")
                    }
                }
            }
            .catch {
                sessionProblems.report()
                _uiState.value = PodcastDetailsUiState.Error(it.message ?: "Unknown Error")
            }
            .onEach { _uiState.value = it }
            .launchIn(viewModelScope)
    }

    /**
     * Writes the history entry once per screen visit, outside the UI-state pipeline, so
     * bookmark toggles and snapshot updates don't trigger extra Firestore reads and a
     * failed history write can never turn the reading screen into an error.
     */
    private fun recordHistoryOnce(podcast: Podcast) {
        if (historyRecorded) return
        historyRecorded = true
        viewModelScope.launch {
            try {
                libraryRepository.addToHistory(podcast)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("PodcastDetailsViewModel", "Failed to record history", e)
            }
        }
    }

    private fun logOpenOnce(podcast: Podcast) {
        if (openLogged) return
        openLogged = true
        openedAtMillis = System.currentTimeMillis()
        analytics.log(AnalyticsEvent.SummaryOpen(podcast.id, podcast.creatorId))
    }

    /**
     * Called by the screen when the reader scrolls to the end of the summary. It only counts
     * as read once they have also been on the summary for [ReviewPromptPolicy.MIN_READ_MILLIS],
     * so a quick fling to the bottom isn't treated as reading it. If they reach the end sooner,
     * it counts when that time is up, as long as they are still on the screen.
     */
    fun onSummaryFinished(podcast: Podcast) {
        if (finishedLogged || finishJob?.isActive == true) return
        val readSoFar = System.currentTimeMillis() - openedAtMillis
        val remaining = ReviewPromptPolicy.MIN_READ_MILLIS - readSoFar
        finishJob = viewModelScope.launch {
            if (remaining > 0) delay(remaining)
            finishedLogged = true
            analytics.log(AnalyticsEvent.SummaryFinished(podcast.id, podcast.creatorId))
            maybeRequestReview(podcast.id)
        }
    }

    private val _requestReview = MutableSharedFlow<Unit>()
    /** Emits when the screen should show the Play rating sheet. */
    val requestReview = _requestReview.asSharedFlow()

    /** Asks for a rating at a good moment, per [ReviewPromptPolicy]. Never affects reading. */
    private fun maybeRequestReview(podcastId: String) {
        viewModelScope.launch {
            try {
                val now = System.currentTimeMillis()
                val progress = preferencesRepository.recordFinishedSummary(podcastId, localEpochDay(now))
                val lastPromptAt = preferencesRepository.getLastReviewPromptAt()
                if (ReviewPromptPolicy.shouldPrompt(progress, lastPromptAt, now, sessionProblems.hadProblem)) {
                    preferencesRepository.setLastReviewPromptAt(now)
                    analytics.log(AnalyticsEvent.ReviewPromptRequested(progress.finishedSummaries))
                    _requestReview.emit(Unit)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("PodcastDetailsViewModel", "Review prompt check failed", e)
            }
        }
    }

    /** Days since 1970 in the device's time zone, so "a different day" means a different local date. */
    private fun localEpochDay(nowMillis: Long): Long =
        (nowMillis + TimeZone.getDefault().getOffset(nowMillis)) / ReviewPromptPolicy.DAY_MILLIS

    /** Called by the screen when the share sheet is opened for this summary. */
    fun onShared(podcast: Podcast) {
        analytics.log(AnalyticsEvent.Share(podcast.id, podcast.creatorId))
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
            if (!isCurrentlyBookmarked) {
                analytics.log(AnalyticsEvent.Save(podcast.id, podcast.creatorId))
            }
        }
    }

    fun explainSelectedText(selectedText: String, podcast: Podcast, isRetry: Boolean = false) {
        val trimmed = selectedText.trim()
        if (trimmed.isBlank()) return

        if (!isRetry) {
            analytics.log(AnalyticsEvent.AskAi(AnalyticsEvent.AskAiSource.SELECTION, podcast.id))
        }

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
                        sessionProblems.report()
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
            explainSelectedText(currentText, podcast, isRetry = true)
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

        // 3. Check action items and quotes, which readers select just as often
        val matchingAction = podcast.actionItems.firstOrNull { it.lowercase(Locale.ROOT).contains(lower) }
        if (matchingAction != null) {
            return "Action Item: $matchingAction\nOverview: ${podcast.tldr}"
        }
        val matchingQuote = podcast.importantQuotes.firstOrNull { it.text.lowercase(Locale.ROOT).contains(lower) }
        if (matchingQuote != null) {
            val speaker = matchingQuote.speaker?.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
            return "Quote$speaker: ${matchingQuote.text}\nOverview: ${podcast.tldr}"
        }

        // 4. Fallback to TLDR
        return if (podcast.tldr.isNotBlank()) "Overview: ${podcast.tldr}" else ""
    }
}

sealed interface PodcastDetailsUiState {
    data object Loading : PodcastDetailsUiState
    data class Success(val podcast: Podcast, val isBookmarked: Boolean) : PodcastDetailsUiState
    data class Error(val message: String) : PodcastDetailsUiState
}
