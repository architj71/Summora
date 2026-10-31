package com.summora.data.ai

import android.util.Log
import com.google.ai.client.generativeai.GenerativeModel
import com.google.ai.client.generativeai.type.Content
import com.google.ai.client.generativeai.type.GenerateContentResponse
import com.google.ai.client.generativeai.type.SafetySetting
import com.google.ai.client.generativeai.type.ServerException
import com.summora.core.common.di.GeminiApiKey
import com.summora.core.common.di.GeminiBackupApiKey
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GeminiFailoverClient @Inject constructor(
    @GeminiApiKey private val primaryKey: String,
    @GeminiBackupApiKey private val backupKey: String
) {
    private val TAG = "GeminiFailoverClient"

    /**
     * Executes a chat stream using the primary key, falling back to the backup key
     * or fallback model if a retryable error (like quota exceeded, 503 overload,
     * timeout, or model unavailability) occurs.
     */
    fun executeChatStream(
        modelName: String = "gemini-3.5-flash",
        fallbackModelName: String = "gemini-3.5-flash-lite",
        safetySettings: List<SafetySetting>,
        systemInstruction: Content?,
        history: List<Content>,
        query: String
    ): Flow<GenerateContentResponse> = flow {
        val attempts = mutableListOf<Pair<String, String>>()
        if (primaryKey.isNotBlank()) {
            attempts.add(modelName to primaryKey)
        }
        if (backupKey.isNotBlank()) {
            attempts.add(modelName to backupKey)
        }
        if (fallbackModelName.isNotBlank() && fallbackModelName != modelName) {
            if (primaryKey.isNotBlank()) {
                attempts.add(fallbackModelName to primaryKey)
            }
            if (backupKey.isNotBlank()) {
                attempts.add(fallbackModelName to backupKey)
            }
        }

        var lastException: Throwable? = null
        for (i in attempts.indices) {
            val (currentModel, currentKey) = attempts[i]
            val isLastAttempt = (i == attempts.lastIndex)
            var hasEmittedChunk = false

            try {
                Log.d(TAG, "Attempting Gemini call with model $currentModel (attempt ${i + 1}/${attempts.size})")
                val model = createModel(currentKey, currentModel, safetySettings, systemInstruction)
                val chat = model.startChat(history)
                chat.sendMessageStream(query).collect { response ->
                    hasEmittedChunk = true
                    emit(response)
                }
                return@flow
            } catch (e: Throwable) {
                lastException = e
                Log.w(TAG, "Gemini call failed for model $currentModel (attempt ${i + 1}/${attempts.size}, hasEmitted=$hasEmittedChunk): ${e.message}", e)
                if (hasEmittedChunk || isLastAttempt || !isRetryable(e)) {
                    throw e
                }
                delay(600)
            }
        }

        if (lastException != null) {
            throw lastException
        }
    }

    private fun createModel(
        apiKey: String,
        modelName: String,
        safetySettings: List<SafetySetting>,
        systemInstruction: Content?
    ): GenerativeModel {
        return GenerativeModel(
            modelName = modelName,
            apiKey = apiKey,
            safetySettings = safetySettings,
            systemInstruction = systemInstruction
        )
    }

    private fun isRetryable(e: Throwable): Boolean {
        val msg = e.message.orEmpty()
        val className = e.javaClass.name
        return e is ServerException ||
            className.contains("SerializationException") ||
            className.contains("Timeout") ||
            msg.contains("quota", ignoreCase = true) ||
            msg.contains("exhausted", ignoreCase = true) ||
            msg.contains("rate", ignoreCase = true) ||
            msg.contains("429") ||
            msg.contains("503") ||
            msg.contains("500") ||
            msg.contains("504") ||
            msg.contains("deadline", ignoreCase = true) ||
            msg.contains("timeout", ignoreCase = true) ||
            msg.contains("overload", ignoreCase = true) ||
            msg.contains("Unexpected Response", ignoreCase = true) ||
            msg.contains("MissingFieldException", ignoreCase = true) ||
            msg.contains("ResourceExhausted", ignoreCase = true) ||
            msg.contains("Unavailable", ignoreCase = true) ||
            msg.contains("404") ||
            msg.contains("not found", ignoreCase = true) ||
            msg.contains("no longer available", ignoreCase = true)
    }
}
