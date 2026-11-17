package com.summora.data.repository

import com.summora.core.common.AppResult
import com.summora.core.model.Podcast
import com.summora.domain.repository.AiRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import javax.inject.Inject

import com.google.ai.client.generativeai.GenerativeModel
import com.google.ai.client.generativeai.type.content
import com.google.ai.client.generativeai.type.BlockThreshold
import com.google.ai.client.generativeai.type.HarmCategory
import com.google.ai.client.generativeai.type.SafetySetting
import com.summora.core.common.AppError
import com.summora.core.common.di.GeminiApiKey
import com.summora.core.model.ChatMessage
import com.summora.core.model.ChatRole
import com.summora.data.ai.GeminiFailoverClient
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.timeout
import kotlin.time.Duration.Companion.seconds

class AiRepositoryImpl @Inject constructor(
    @GeminiApiKey private val apiKey: String,
    private val geminiClient: GeminiFailoverClient
) : AiRepository {

    override fun sendMessageStream(
        query: String,
        history: List<ChatMessage>,
        contextPodcasts: List<Podcast>
    ): Flow<AppResult<String>> {
        if (apiKey.isBlank()) {
            return flow { emit(AppResult.Failure(AppError.Local("Gemini API Key is missing. Please check local.properties."))) }
        }

        val safetySettings = listOf(
            SafetySetting(HarmCategory.HARASSMENT, BlockThreshold.ONLY_HIGH),
            SafetySetting(HarmCategory.HATE_SPEECH, BlockThreshold.ONLY_HIGH),
            SafetySetting(HarmCategory.SEXUALLY_EXPLICIT, BlockThreshold.ONLY_HIGH),
            SafetySetting(HarmCategory.DANGEROUS_CONTENT, BlockThreshold.ONLY_HIGH)
        )
        
        val systemInstruction = content {
            text("You are Summora, a premium AI assistant for a podcast and book summary app. Answer concisely and use markdown formatting where appropriate.")
            if (contextPodcasts.isNotEmpty()) {
                val contextStr = contextPodcasts.joinToString("\n\n") { p ->
                    "Title: ${p.title}\nCreator: ${p.creatorName}\nSummary: ${p.tldr}\nTakeaways: ${p.keyTakeaways.joinToString()}"
                }
                text("Here is context from the user's library. Prioritize answering their question using this context if relevant:\n\n$contextStr")
            }
        }

        val chatHistory = sanitizeHistory(history)

        return try {
            geminiClient.executeChatStream(
                modelName = "gemini-3.5-flash",
                fallbackModelName = "gemini-3.5-flash-lite",
                safetySettings = safetySettings,
                systemInstruction = systemInstruction,
                history = chatHistory,
                query = query
            ).timeout(NO_RESPONSE_TIMEOUT).map { response ->
                val finishReason = response.candidates.firstOrNull()?.finishReason?.name
                if (finishReason == "SAFETY" || finishReason == "BLOCKLIST") {
                    throw Exception("The response was blocked due to safety guidelines.")
                }
                val chunk = response.text ?: ""
                AppResult.Success(chunk) as AppResult<String>
            }.catch { e ->
                android.util.Log.e("AiRepository", "Error streaming Gemini response", e)
                val friendlyMessage = extractFriendlyMessage(e)
                emit(AppResult.Failure(AppError.Remote(friendlyMessage)))
            }
        } catch (e: Exception) {
            flow { emit(AppResult.Failure(AppError.Unknown(Exception("An unexpected error occurred.")))) }
        }
    }

    override fun explainContextualSelection(
        selectedText: String,
        podcast: Podcast,
        relevantContext: String?
    ): Flow<AppResult<String>> {
        if (apiKey.isBlank()) {
            return flow { emit(AppResult.Failure(AppError.Local("Gemini API Key is missing. Please check local.properties."))) }
        }

        val safetySettings = listOf(
            SafetySetting(HarmCategory.HARASSMENT, BlockThreshold.ONLY_HIGH),
            SafetySetting(HarmCategory.HATE_SPEECH, BlockThreshold.ONLY_HIGH),
            SafetySetting(HarmCategory.SEXUALLY_EXPLICIT, BlockThreshold.ONLY_HIGH),
            SafetySetting(HarmCategory.DANGEROUS_CONTENT, BlockThreshold.ONLY_HIGH)
        )

        val systemInstruction = content {
            text("You are Summora, an expert editorial reading assistant. Explain user-selected text from podcasts accurately, directly, and concisely.")
        }

        val contextInfo = buildString {
            append("Podcast Title: \"${podcast.title}\"\n")
            append("Host/Creator: \"${podcast.creatorName}\"\n")
            if (!relevantContext.isNullOrBlank()) {
                append("Episode Context:\n$relevantContext\n")
            } else if (podcast.tldr.isNotBlank()) {
                append("Episode Overview: ${podcast.tldr}\n")
            }
        }

        val prompt = """
            $contextInfo
            
            Selected Text:
            "$selectedText"

            Provide a concise explanation of the selected text in two clear sections formatted exactly as:

            **In this podcast**
            [1 to 3 clear sentences explaining what this means in the context of this episode, including the speaker's intended meaning or underlying idea. Keep it grounded in the podcast context.]

            **General meaning**
            [1 to 3 clear sentences explaining the term, phrase, or concept in simple, natural English, independently of the podcast.]

            Rules:
            - Keep the response short, focused, and easy to understand.
            - Do not invent speaker intentions or claim anything unsupported by the context.
            - Avoid greetings, introductions, or repetitive filler.
        """.trimIndent()

        return try {
            // Explanations are 1-3 sentences, so the faster, cheaper lite model goes first.
            geminiClient.executeChatStream(
                modelName = "gemini-3.5-flash-lite",
                fallbackModelName = "gemini-3.5-flash",
                safetySettings = safetySettings,
                systemInstruction = systemInstruction,
                history = emptyList(),
                query = prompt,
                stream = false // short answer: fetch it whole so both sections always arrive
            ).timeout(NO_RESPONSE_TIMEOUT).map { response ->
                val finishReason = response.candidates.firstOrNull()?.finishReason?.name
                if (finishReason == "SAFETY" || finishReason == "BLOCKLIST") {
                    throw Exception("The response was blocked due to safety guidelines.")
                }
                val chunk = response.text ?: ""
                AppResult.Success(chunk) as AppResult<String>
            }.catch { e ->
                android.util.Log.e("AiRepository", "Error explaining contextual selection", e)
                val friendlyMessage = extractFriendlyMessage(e)
                emit(AppResult.Failure(AppError.Remote(friendlyMessage)))
            }
        } catch (e: Exception) {
            flow { emit(AppResult.Failure(AppError.Unknown(Exception("An unexpected error occurred.")))) }
        }
    }

    private fun sanitizeHistory(history: List<ChatMessage>): List<com.google.ai.client.generativeai.type.Content> {
        if (history.isEmpty()) return emptyList()

        val sanitized = mutableListOf<ChatMessage>()
        for (msg in history) {
            val cleanText = msg.text.trim()
            if (cleanText.isEmpty() || cleanText.startsWith("**Error:**") || cleanText.contains("The AI service", ignoreCase = true)) {
                continue
            }
            sanitized.add(msg.copy(text = cleanText))
        }

        if (sanitized.isEmpty()) return emptyList()

        // Enforce alternating user/model turns: USER, MODEL, USER, MODEL...
        val alternating = mutableListOf<ChatMessage>()
        for (msg in sanitized) {
            if (alternating.isEmpty()) {
                if (msg.role == ChatRole.USER) {
                    alternating.add(msg)
                }
            } else {
                val lastRole = alternating.last().role
                if (msg.role != lastRole) {
                    alternating.add(msg)
                } else {
                    val prev = alternating.removeAt(alternating.lastIndex)
                    alternating.add(prev.copy(text = "${prev.text}\n\n${msg.text}"))
                }
            }
        }

        // Gemini requires the history to end with a MODEL message when sending a new query
        while (alternating.isNotEmpty() && alternating.last().role != ChatRole.MODEL) {
            alternating.removeAt(alternating.lastIndex)
        }

        return alternating.map { message ->
            content(if (message.role == ChatRole.USER) "user" else "model") {
                text(message.text)
            }
        }
    }

    private fun extractFriendlyMessage(e: Throwable): String {
        val msg = e.message ?: return "Something went wrong with the AI. Please try again."
        return when {
            // Only blame the connection when it really is the device's network.
            e is java.io.IOException || e.cause is java.io.IOException ||
                msg.contains("Unable to resolve host", ignoreCase = true) ->
                "Couldn't reach the AI. Please check your internet connection and try again."
            msg.contains("blocked due to safety", ignoreCase = true) ->
                "The response was filtered due to safety guidelines."
            msg.contains("no longer available", ignoreCase = true) || msg.contains("404", ignoreCase = true) ->
                "The AI model is being updated. Please try again shortly."
            msg.contains("deadline", ignoreCase = true) || msg.contains("timeout", ignoreCase = true) ||
                msg.contains("timed out", ignoreCase = true) || msg.contains("504", ignoreCase = true) ||
                msg.contains("quota", ignoreCase = true) || msg.contains("exhausted", ignoreCase = true) ||
                msg.contains("429", ignoreCase = true) || msg.contains("overload", ignoreCase = true) ||
                msg.contains("high demand", ignoreCase = true) || msg.contains("503") ||
                msg.contains("Unavailable", ignoreCase = true) || msg.contains("Unexpected Response:", ignoreCase = true) ->
                "Summora's AI is very busy right now. Please try again in a minute."
            else -> "Something went wrong with the AI. Please try again."
        }
    }

    private companion object {
        /**
         * Longest wait with no new part of the answer. Each model/key attempt gives up after
         * [GeminiFailoverClient.FIRST_CHUNK_TIMEOUT_MS] (12 s), so 60 s lets all four attempts run.
         */
        val NO_RESPONSE_TIMEOUT = 60.seconds
    }
}
