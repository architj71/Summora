package com.summora.data.analytics

import android.content.Context
import android.os.Bundle
import com.google.firebase.analytics.FirebaseAnalytics
import com.summora.domain.analytics.AnalyticsEvent
import com.summora.domain.analytics.AnalyticsTracker
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Sends [AnalyticsEvent]s to Firebase Analytics. Whether collection is on is decided by
 * the `firebase_analytics_collection_enabled` manifest flag (off in debug builds).
 */
@Singleton
class FirebaseAnalyticsTracker @Inject constructor(
    @ApplicationContext private val context: Context
) : AnalyticsTracker {

    private val analytics: FirebaseAnalytics? by lazy {
        try {
            FirebaseAnalytics.getInstance(context)
        } catch (e: Exception) {
            android.util.Log.w(TAG, "Firebase Analytics unavailable", e)
            null
        }
    }

    override fun log(event: AnalyticsEvent) {
        val instance = analytics ?: return
        try {
            val bundle = Bundle().apply {
                event.params.forEach { (key, value) -> putString(key, value.take(MAX_VALUE_LENGTH)) }
            }
            instance.logEvent(event.name, bundle)
        } catch (e: Exception) {
            android.util.Log.w(TAG, "Failed to log analytics event ${event.name}", e)
        }
    }

    private companion object {
        const val TAG = "FirebaseAnalyticsTracker"
        const val MAX_VALUE_LENGTH = 100
    }
}
