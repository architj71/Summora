package com.summora.app.ui.ai

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.summora.app.ui.review.SessionProblems
import com.summora.core.common.AppResult
import com.summora.core.model.ChatMessage
import com.summora.core.model.ChatRole
import com.summora.core.model.Podcast
import com.summora.domain.analytics.AnalyticsEvent
import com.summora.domain.analytics.AnalyticsTracker
import com.summora.domain.repository.AiRepository
import com.summora.domain.repository.PodcastRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import java.util.Locale

data class AiUiState(
    val query: String = "",
    val messages: List<ChatMessage> = emptyList(),
    val isProcessing: Boolean = false,
    val error: String? = null,
    val contextPodcast: Podcast? = null,
    val transcriptChunks: List<String> = emptyList()
)

@HiltViewModel
class AiViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val aiRepository: AiRepository,
    private val podcastRepository: PodcastRepository,
    private val analytics: AnalyticsTracker,
    private val sessionProblems: SessionProblems
) : ViewModel() {

    private val _uiState = MutableStateFlow(AiUiState())
    val uiState: StateFlow<AiUiState> = _uiState.asStateFlow()

    private var currentJob: Job? = null
    
    init {
        val podcastId = savedStateHandle.get<String>("podcastId")
        if (podcastId != null) {
            loadContextPodcast(podcastId)
        }
        val initialQuery = savedStateHandle.get<String>("query")
        if (!initialQuery.isNullOrBlank()) {
            _uiState.value = _uiState.value.copy(query = initialQuery)
        }
    }
    
    private fun loadContextPodcast(podcastId: String) {
        viewModelScope.launch {
            // Load the podcast details
            podcastRepository.observePodcast(podcastId).collectLatest { result ->
                if (result is AppResult.Success) {
                    _uiState.value = _uiState.value.copy(contextPodcast = result.value)
                }
            }
        }
        
        viewModelScope.launch {
            // Load the transcript chunks
            val chunksResult = podcastRepository.getTranscriptChunks(podcastId).firstOrNull()
            if (chunksResult is AppResult.Success) {
                _uiState.value = _uiState.value.copy(transcriptChunks = chunksResult.value)
            }
        }
    }
    
    fun clearContext() {
        _uiState.value = _uiState.value.copy(contextPodcast = null, transcriptChunks = emptyList())
        // Reset messages if you want to start fresh, or keep them.
    }

    fun onQueryChange(query: String) {
        _uiState.value = _uiState.value.copy(query = query)
    }

    fun stopGenerating() {
        currentJob?.cancel()
        currentJob = null
        val currentMessages = _uiState.value.messages.toMutableList()
        val lastMessage = currentMessages.lastOrNull()
        if (lastMessage != null && lastMessage.isStreaming) {
            currentMessages[currentMessages.size - 1] = lastMessage.copy(isStreaming = false)
            _uiState.value = _uiState.value.copy(messages = currentMessages, isProcessing = false)
        }
    }
    
    private fun retrieveRelevantChunks(query: String, chunks: List<String>): List<String> {
        if (chunks.isEmpty()) return emptyList()
        val queryTokens = query.lowercase(Locale.ROOT).split(Regex("\\W+")).filter { it.length > 2 }
        if (queryTokens.isEmpty()) return chunks.take(3)
        
        // Simple scoring based on word occurrences
        val scoredChunks = chunks.map { chunk ->
            val chunkLower = chunk.lowercase(Locale.ROOT)
            val score = queryTokens.count { token -> chunkLower.contains(token) }
            Pair(chunk, score)
        }
        
        return scoredChunks.sortedByDescending { it.second }.take(4).map { it.first }
    }

    /**
     * The answer without the AI's closing "SOURCES: ..." line (see AiRepositoryImpl). While the
     * answer is still streaming, a half-written marker at the very end is hidden too, so the
     * reader never sees it appear.
     */
    private fun visibleAnswer(raw: String): String {
        val idx = raw.indexOf(SOURCES_MARKER, ignoreCase = true)
        if (idx >= 0) return raw.substring(0, idx).trimEnd()
        for (k in SOURCES_MARKER.length - 1 downTo 3) {
            if (raw.endsWith(SOURCES_MARKER.take(k), ignoreCase = true)) return raw.dropLast(k).trimEnd()
        }
        return raw
    }

    /** IDs of the library podcasts the AI said it used, in the order it listed them. */
    private fun citedIds(raw: String): List<String> {
        val idx = raw.lastIndexOf(SOURCES_MARKER, ignoreCase = true)
        if (idx < 0) return emptyList()
        return raw.substring(idx + SOURCES_MARKER.length)
            .lineSequence().firstOrNull().orEmpty()
            .split(',')
            .map { it.trim().trim('[', ']', '`', '*', '.') }
            .filter { it.isNotEmpty() && !it.equals("none", ignoreCase = true) }
            .distinct()
            .take(MAX_SOURCES)
    }

    private companion object {
        /** Must match the marker the AI is told to use in AiRepositoryImpl. */
        const val SOURCES_MARKER = "SOURCES:"
        const val MAX_SOURCES = 3
    }

    fun submitQuery() {
        if (_uiState.value.isProcessing) return
        
        val currentQuery = _uiState.value.query.trim()
        if (currentQuery.isBlank()) return

        analytics.log(
            AnalyticsEvent.AskAi(AnalyticsEvent.AskAiSource.CHAT, _uiState.value.contextPodcast?.id)
        )

        stopGenerating()

        val userMessage = ChatMessage(role = ChatRole.USER, text = currentQuery)
        val initialHistory = _uiState.value.messages
        
        _uiState.value = _uiState.value.copy(
            query = "",
            messages = initialHistory + userMessage,
            isProcessing = true,
            error = null
        )

        currentJob = viewModelScope.launch {
            var relevantPodcasts = emptyList<Podcast>()
            val contextPodcast = _uiState.value.contextPodcast
            
            if (contextPodcast != null) {
                // If we are in context mode, we just pass the context podcast
                relevantPodcasts = listOf(contextPodcast)
            } else {
                // General mode: Search Firestore for context
                try {
                    // Take the first emission (success or failure) so a failed query can't
                    // leave the chat waiting forever on a listener that will never succeed.
                    val searchResult = withTimeoutOrNull(8_000) {
                        podcastRepository.search(currentQuery, limit = 5).firstOrNull()
                    }
                    if (searchResult is AppResult.Success) {
                        // Candidates only: the AI says which ones it actually used (see SOURCES_MARKER),
                        // and only those are shown as sources.
                        relevantPodcasts = searchResult.value
                    }
                } catch (e: Exception) {
                    // Ignore search failure
                }
            }

            val aiMessageId = java.util.UUID.randomUUID().toString()
            val initialAiMessage = ChatMessage(
                id = aiMessageId,
                role = ChatRole.MODEL,
                text = "",
                isStreaming = true
                // Sources are filled in when the answer finishes, from the podcasts the AI cited.
            )
            
            _uiState.value = _uiState.value.copy(
                messages = _uiState.value.messages + initialAiMessage
            )

            // Step 2: Retrieve relevant chunks if we have them
            var queryToSend = currentQuery
            val chunks = _uiState.value.transcriptChunks
            if (contextPodcast != null && chunks.isNotEmpty()) {
                val relevantChunks = retrieveRelevantChunks(currentQuery, chunks)
                queryToSend = "User Query: $currentQuery\n\nRelevant Transcript Chunks:\n" + relevantChunks.joinToString("\n\n---\n\n")
            }

            var accumulatedText = ""
            aiRepository.sendMessageStream(queryToSend, initialHistory, relevantPodcasts).collectLatest { aiResult ->
                val currentMessages = _uiState.value.messages.toMutableList()
                val targetIndex = currentMessages.indexOfFirst { it.id == aiMessageId }
                if (targetIndex != -1) {
                    when (aiResult) {
                        is AppResult.Success -> {
                            accumulatedText += aiResult.value
                            currentMessages[targetIndex] = currentMessages[targetIndex].copy(
                                text = visibleAnswer(accumulatedText)
                            )
                            _uiState.value = _uiState.value.copy(messages = currentMessages)
                        }
                        is AppResult.Failure -> {
                            sessionProblems.report()
                            val errorMessage = when (val e = aiResult.error) {
                                is com.summora.core.common.AppError.Remote -> e.message
                                is com.summora.core.common.AppError.Local -> e.message
                                else -> "An unexpected error occurred"
                            }
                            currentMessages[targetIndex] = currentMessages[targetIndex].copy(
                                text = visibleAnswer(accumulatedText) + "\n\n**Error:** $errorMessage",
                                isStreaming = false,
                                isError = true
                            )
                            _uiState.value = _uiState.value.copy(
                                messages = currentMessages,
                                isProcessing = false
                            )
                        }
                    }
                }
            }
            
            val finalMessages = _uiState.value.messages.toMutableList()
            val finalTargetIndex = finalMessages.indexOfFirst { it.id == aiMessageId }
            if (finalTargetIndex != -1) {
                val finished = finalMessages[finalTargetIndex]
                // Show only the library podcasts the AI said it used, in the order it cited them.
                // None in a single-podcast chat: the podcast being discussed is already on screen.
                val cited = if (contextPodcast == null && !finished.isError) {
                    citedIds(accumulatedText).mapNotNull { id -> relevantPodcasts.firstOrNull { it.id == id } }
                } else {
                    emptyList()
                }
                finalMessages[finalTargetIndex] = finished.copy(
                    isStreaming = false,
                    text = if (finished.isError) finished.text else visibleAnswer(accumulatedText),
                    suggestedPodcasts = cited
                )
                _uiState.value = _uiState.value.copy(
                    messages = finalMessages,
                    isProcessing = false
                )
            }
        }
    }
}
