package com.summora.core.model

import java.util.UUID

enum class ChatRole {
    USER,
    MODEL
}

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: ChatRole,
    val text: String,
    val isStreaming: Boolean = false,
    val suggestedPodcasts: List<Podcast> = emptyList(),
    /** True when the AI answer failed, so the chat can offer a way to report the problem. */
    val isError: Boolean = false
)
