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

        val chatHistory = history.map { message ->
            content(if (message.role == ChatRole.USER) "user" else "model") {
                text(message.text)
            }
        }

        return try {
            geminiClient.executeChatStream(
                modelName = "gemini-flash-latest",
                safetySettings = safetySettings,
                systemInstruction = systemInstruction,
                history = chatHistory,
                query = query
            ).timeout(30.seconds).map { response ->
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

    private fun extractFriendlyMessage(e: Throwable): String {
        val msg = e.message ?: return "An unexpected error occurred while communicating with the AI."
        return when {
            msg.contains("no longer available", ignoreCase = true) -> 
                "The AI service requires an update or the model is currently unavailable."
            msg.contains("Unexpected Response:", ignoreCase = true) || msg.contains("MissingFieldException", ignoreCase = true) -> 
                "The AI service returned an invalid response. Please try again later."
            msg.contains("quota", ignoreCase = true) || msg.contains("exhausted", ignoreCase = true) || msg.contains("429") -> 
                "The AI service is currently busy. Please try again in a few moments."
            else -> "Failed to connect to AI. Please check your connection and try again."
        }
    }
}
