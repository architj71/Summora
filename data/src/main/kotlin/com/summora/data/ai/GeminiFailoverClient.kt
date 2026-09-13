package com.summora.data.ai

import android.util.Log
import com.google.ai.client.generativeai.GenerativeModel
import com.google.ai.client.generativeai.type.Content
import com.google.ai.client.generativeai.type.GenerateContentResponse
import com.google.ai.client.generativeai.type.RequestOptions
import com.google.ai.client.generativeai.type.SafetySetting
import com.google.ai.client.generativeai.type.ServerException
import com.google.ai.client.generativeai.Chat
import com.summora.core.common.di.GeminiApiKey
import com.summora.core.common.di.GeminiBackupApiKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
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
     * exactly once if a retryable error (like quota exceeded or rate limit) occurs.
     */
    fun executeChatStream(
        modelName: String,
        safetySettings: List<SafetySetting>,
        systemInstruction: Content?,
        history: List<Content>,
        query: String
    ): Flow<GenerateContentResponse> {
        val primaryModel = createModel(primaryKey, modelName, safetySettings, systemInstruction)
        val primaryChat = primaryModel.startChat(history)
        
        return primaryChat.sendMessageStream(query).catch { e ->
            if (isRetryable(e) && backupKey.isNotBlank()) {
                Log.w(TAG, "Primary Gemini API key failed with retryable error. Retrying with backup key in 1.5s.", e)
                kotlinx.coroutines.delay(1500)
                val backupModel = createModel(backupKey, modelName, safetySettings, systemInstruction)
                val backupChat = backupModel.startChat(history)
                emitAll(backupChat.sendMessageStream(query))
            } else {
                throw e
            }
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
        // Standard exceptions that wrap 429 Resource Exhausted or 503 Service Unavailable
        return e is ServerException || 
            (e.message?.contains("quota", ignoreCase = true) == true) ||
            (e.message?.contains("exhausted", ignoreCase = true) == true) ||
            (e.message?.contains("rate", ignoreCase = true) == true)
    }
}
