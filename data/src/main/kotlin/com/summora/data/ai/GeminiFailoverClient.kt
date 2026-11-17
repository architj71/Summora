package com.summora.data.ai

import android.util.Log
import com.google.ai.client.generativeai.GenerativeModel
import com.google.ai.client.generativeai.type.Content
import com.google.ai.client.generativeai.type.GenerateContentResponse
import com.google.ai.client.generativeai.type.SafetySetting
import com.google.ai.client.generativeai.type.ServerException
import com.summora.core.common.di.GeminiApiKey
import com.summora.core.common.di.GeminiBackupApiKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GeminiFailoverClient @Inject constructor(
    @GeminiApiKey private val primaryKey: String,
    @GeminiBackupApiKey private val backupKey: String
) {
    private val TAG = "GeminiFailoverClient"

    /**
     * Executes a chat stream, failing over between models and API keys when a retryable
     * error (quota exceeded, 503 overload, timeout, model unavailability) occurs.
     *
     * Each attempt must start answering within [FIRST_CHUNK_TIMEOUT_MS]; a model that hangs is
     * abandoned quickly instead of using up the caller's whole time budget. What to try next
     * depends on the error:
     *  - quota / rate limit (429) is per key, so the same model is retried with the other key;
     *  - overload (503), timeouts and other server errors are per model, so the other model is
     *    tried first, since another key would hit the same overloaded model.
     * Every model/key pair is tried at most once.
     */
    fun executeChatStream(
        modelName: String = "gemini-3.5-flash",
        fallbackModelName: String = "gemini-3.5-flash-lite",
        safetySettings: List<SafetySetting>,
        systemInstruction: Content?,
        history: List<Content>,
        query: String,
        /**
         * False fetches the whole reply in one response. Use it for short answers: the legacy
         * SDK occasionally fails to parse a streamed chunk from newer models mid-answer.
         */
        stream: Boolean = true
    ): Flow<GenerateContentResponse> = flow {
        val models = listOf(modelName, fallbackModelName).filter { it.isNotBlank() }.distinct()
        val keys = listOf(primaryKey, backupKey).filter { it.isNotBlank() }.distinct()
        val tried = mutableSetOf<Pair<Int, Int>>()
        val total = models.size * keys.size
        var modelIdx = 0
        var keyIdx = 0
        var lastException: Throwable? = null

        while (tried.size < total) {
            tried += modelIdx to keyIdx
            val currentModel = models[modelIdx]
            var hasEmittedChunk = false

            try {
                Log.d(TAG, "Attempting Gemini call with model $currentModel, key ${keyIdx + 1} (attempt ${tried.size}/$total)")
                val chat = createModel(keys[keyIdx], currentModel, safetySettings, systemInstruction).startChat(history)
                coroutineScope {
                    // Abandon an attempt that hasn't started answering in time.
                    val watchdog = launch {
                        delay(if (stream) FIRST_CHUNK_TIMEOUT_MS else FULL_RESPONSE_TIMEOUT_MS)
                        throw FirstChunkTimeoutException(currentModel)
                    }
                    if (stream) {
                        chat.sendMessageStream(query).collect { response ->
                            if (!hasEmittedChunk) watchdog.cancel()
                            hasEmittedChunk = true
                            emit(response)
                        }
                    } else {
                        val response = chat.sendMessage(query)
                        watchdog.cancel()
                        hasEmittedChunk = true
                        emit(response)
                    }
                    watchdog.cancel()
                }
                return@flow
            } catch (e: CancellationException) {
                throw e // the caller stopped listening (e.g. "Stop generating"); never retry that
            } catch (e: Throwable) {
                if (hasEmittedChunk && isUnparseableChunk(e)) {
                    // The legacy SDK can't parse some trailing stream chunks from newer models.
                    // The text already shown is the answer, so end normally instead of showing an error.
                    Log.w(TAG, "Ignoring unparseable chunk after the answer started from $currentModel: ${e.message}")
                    return@flow
                }
                lastException = e
                Log.w(TAG, "Gemini call failed for model $currentModel, key ${keyIdx + 1} (hasEmitted=$hasEmittedChunk): ${e.message}", e)
                // Once part of an answer is shown, retrying would duplicate it.
                if (hasEmittedChunk || !isRetryable(e)) throw e

                val next = nextAttempt(modelIdx, keyIdx, models.size, keys.size, isQuotaError(e), tried) ?: break
                modelIdx = next.first
                keyIdx = next.second
                delay(RETRY_DELAY_MS)
            }
        }

        throw lastException ?: IllegalStateException("No Gemini API key configured")
    }

    /** Picks the next untried model/key pair, preferring a new key for quota errors and a new model otherwise. */
    private fun nextAttempt(
        modelIdx: Int,
        keyIdx: Int,
        modelCount: Int,
        keyCount: Int,
        quotaError: Boolean,
        tried: Set<Pair<Int, Int>>
    ): Pair<Int, Int>? {
        // Pairs are (model index, key index).
        val sameModelOtherKey = modelIdx to (keyIdx + 1) % keyCount
        val otherModelSameKey = (modelIdx + 1) % modelCount to keyIdx
        val preferred = if (quotaError) {
            listOf(sameModelOtherKey, otherModelSameKey)
        } else {
            listOf(otherModelSameKey, sameModelOtherKey)
        }
        val all = (0 until modelCount).flatMap { m -> (0 until keyCount).map { k -> m to k } }
        return (preferred + all).firstOrNull { it !in tried }
    }

    private fun isUnparseableChunk(e: Throwable): Boolean {
        val msg = e.message.orEmpty()
        return e.javaClass.name.contains("Serialization") ||
            msg.contains("deserializ", ignoreCase = true) ||
            msg.contains("MissingFieldException", ignoreCase = true)
    }

    private fun isQuotaError(e: Throwable): Boolean {
        val msg = e.message.orEmpty()
        return msg.contains("429") ||
            msg.contains("quota", ignoreCase = true) ||
            msg.contains("exhausted", ignoreCase = true) ||
            msg.contains("ResourceExhausted", ignoreCase = true) ||
            msg.contains("rate limit", ignoreCase = true)
    }

    /** Thrown when a model has not started answering within [FIRST_CHUNK_TIMEOUT_MS]. */
    class FirstChunkTimeoutException(model: String) :
        Exception("Timeout: $model did not start answering within ${FIRST_CHUNK_TIMEOUT_MS / 1000}s")

    companion object {
        const val FIRST_CHUNK_TIMEOUT_MS = 12_000L
        /** For non-streamed calls the whole (short) reply must arrive within this time. */
        const val FULL_RESPONSE_TIMEOUT_MS = 15_000L
        private const val RETRY_DELAY_MS = 400L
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
