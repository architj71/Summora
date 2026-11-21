package com.summora.data.ai

import android.util.Log
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.summora.data.firebase.FirestorePaths
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Supplies the Gemini API keys at runtime instead of baking them into the APK.
 *
 * The keys live in the Firestore document app_config/gemini (field `keys`, an ordered list),
 * readable only by signed-in users. With App Check enforced on Firestore, only the genuine
 * app on a real device can read it, so unpacking the APK reveals no keys. Replacing a leaked
 * key is an edit to that document: installed apps pick it up on their next fetch.
 *
 * Keys are held in memory only, refreshed every [CACHE_TTL_MILLIS] or after [invalidate]
 * (called when Gemini rejects a key, e.g. after it was replaced).
 */
@Singleton
class GeminiKeyProvider @Inject constructor(
    private val firestore: FirebaseFirestore
) {
    private val mutex = Mutex()
    private var cachedKeys: List<String> = emptyList()
    private var fetchedAtMillis = 0L

    /** The keys in failover order, or an empty list if none could be loaded. */
    suspend fun keys(): List<String> = mutex.withLock {
        val now = System.currentTimeMillis()
        if (cachedKeys.isNotEmpty() && now - fetchedAtMillis < CACHE_TTL_MILLIS) return cachedKeys

        val fetched = fetch(Source.SERVER) ?: fetch(Source.CACHE)
        if (!fetched.isNullOrEmpty()) {
            cachedKeys = fetched
            fetchedAtMillis = now
        }
        cachedKeys
    }

    /** Forget the cached keys so the next call reads the document again. */
    fun invalidate() {
        fetchedAtMillis = 0L
    }

    private suspend fun fetch(source: Source): List<String>? = try {
        val snapshot = withTimeout(FETCH_TIMEOUT_MILLIS) {
            firestore.collection(FirestorePaths.APP_CONFIG)
                .document(FirestorePaths.APP_CONFIG_GEMINI)
                .get(source)
                .await()
        }
        (snapshot.get(FIELD_KEYS) as? List<*>)
            ?.mapNotNull { (it as? String)?.trim()?.takeIf(String::isNotEmpty) }
            ?.distinct()
    } catch (e: TimeoutCancellationException) {
        Log.w(TAG, "Timed out loading Gemini keys from $source")
        null
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // Not signed in, App Check rejected, offline with nothing cached, or document missing.
        Log.w(TAG, "Could not load Gemini keys from $source", e)
        null
    }

    private companion object {
        const val TAG = "GeminiKeyProvider"
        const val FIELD_KEYS = "keys"
        const val CACHE_TTL_MILLIS = 6 * 60 * 60 * 1000L
        const val FETCH_TIMEOUT_MILLIS = 8_000L
    }
}
