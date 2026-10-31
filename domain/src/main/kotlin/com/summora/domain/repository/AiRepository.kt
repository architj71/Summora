package com.summora.domain.repository

import com.summora.core.common.AppResult
import com.summora.core.model.Podcast
import kotlinx.coroutines.flow.Flow

import com.summora.core.model.ChatMessage

interface AiRepository {
    fun sendMessageStream(
        query: String,
        history: List<ChatMessage>,
        contextPodcasts: List<Podcast>
    ): Flow<AppResult<String>>

    fun explainContextualSelection(
        selectedText: String,
        podcast: Podcast,
        relevantContext: String? = null
    ): Flow<AppResult<String>>
}
