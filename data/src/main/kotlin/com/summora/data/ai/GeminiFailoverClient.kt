package com.summora.data.ai

import android.util.Log
import com.google.ai.client.generativeai.GenerativeModel
import com.google.ai.client.generativeai.type.Content
import com.google.ai.client.generativeai.type.GenerateContentResponse
import com.google.ai.client.generativeai.type.SafetySetting
import com.google.ai.client.generativeai.type.ServerException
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
    private val keyProvider: GeminiKeyProvider
) {
    private val TAG = "GeminiFailoverClient"

    /**
     * Executes a chat stream, failing over when a retryable error occurs (quota exceeded,
     * 503 overload, timeout, model unavailable, rejected key).
     *
     * Order: the main model with every key in turn, and only when all keys fail, the fallback
     * (lower) model with every key. So the better model answers whenever any key can reach it.
     * Each attempt must start answering in time ([MAIN_MODEL_FIRST_CHUNK_TIMEOUT_MS] for the main
     * model, which can take ~5-12 s to start, [FIRST_CHUNK_TIMEOUT_MS] for the fallback);
     * a model that hangs is abandoned instead of using up the caller's whole time budget.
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
        // Keys come from Firestore at runtime (see GeminiKeyProvider), in failover order.
        val keys = keyProvider.keys()
        if (keys.isEmpty()) throw NoGeminiKeysException()
        // Main model on every key first, then the lower model on every key.
        val attempts = models.indices.flatMap { m -> keys.indices.map { k -> m to k } }
        var lastException: Throwable? = null

        for ((attempt, pair) in attempts.withIndex()) {
            val (modelIdx, keyIdx) = pair
            val currentModel = models[modelIdx]
            val isMainModel = modelIdx == 0
            var hasEmittedChunk = false

            try {
                Log.d(TAG, "Attempting Gemini call with model $currentModel, key ${keyIdx + 1} (attempt ${attempt + 1}/${attempts.size})")
                val chat = createModel(keys[keyIdx], currentModel, safetySettings, systemInstruction).startChat(history)
                coroutineScope {
                    // Abandon an attempt that hasn't started answering in time.
                    val watchdog = launch {
                        val limit = when {
                            stream && isMainModel -> MAIN_MODEL_FIRST_CHUNK_TIMEOUT_MS
                            stream -> FIRST_CHUNK_TIMEOUT_MS
                            else -> FULL_RESPONSE_TIMEOUT_MS
                        }
                        delay(limit)
                        throw FirstChunkTimeoutException(currentModel, limit)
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
                val keyRejected = isKeyRejected(e)
                // The key may have been replaced in Firestore: re-read the keys on the next request.
                if (keyRejected) keyProvider.invalidate()
                // Once part of an answer is shown, retrying would duplicate it.
                if (hasEmittedChunk || !(keyRejected || isRetryable(e))) throw e
                delay(RETRY_DELAY_MS)
            }
        }

        throw lastException ?: NoGeminiKeysException()
    }

    /** A key Gemini refuses outright (invalid, deleted, restricted) rather than a busy model. */
    private fun isKeyRejected(e: Throwable): Boolean {
        val msg = e.message.orEmpty()
        return msg.contains("API key not valid", ignoreCase = true) ||
            msg.contains("API_KEY_INVALID", ignoreCase = true) ||
            msg.contains("API key expired", ignoreCase = true) ||
            msg.contains("PERMISSION_DENIED", ignoreCase = true) ||
            msg.contains("403")
    }

    /** No keys could be loaded (not signed in, App Check rejected, offline on first use). */
    class NoGeminiKeysException : Exception("AI keys are unavailable")

    private fun isUnparseableChunk(e: Throwable): Boolean {
        val msg = e.message.orEmpty()
        return e.javaClass.name.contains("Serialization") ||
            msg.contains("deserializ", ignoreCase = true) ||
            msg.contains("MissingFieldException", ignoreCase = true)
    }

    /** Thrown when a model has not started answering within its time limit. */
    class FirstChunkTimeoutException(model: String, limitMs: Long) :
        Exception("Timeout: $model did not start answering within ${limitMs / 1000}s")

    companion object {
        /** The main model (gemini-3.5-flash) was measured taking 4.5-11.5 s to start answering. */
        const val MAIN_MODEL_FIRST_CHUNK_TIMEOUT_MS = 20_000L
        /** The fallback (lite) model normally starts in under a second. */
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
