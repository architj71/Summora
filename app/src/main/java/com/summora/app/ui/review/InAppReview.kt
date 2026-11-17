package com.summora.app.ui.review

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import com.google.android.play.core.review.ReviewManagerFactory

/**
 * Shows Google Play's in-app rating sheet. Best-effort: Play decides whether the sheet
 * actually appears (quota, install source), and any failure is logged and ignored so it
 * never interrupts reading. It only appears for installs from Play (including internal
 * testing / internal app sharing), never for a sideloaded debug APK.
 */
object InAppReview {
    private const val TAG = "InAppReview"

    fun launch(activity: Activity) {
        try {
            val manager = ReviewManagerFactory.create(activity)
            manager.requestReviewFlow().addOnCompleteListener { request ->
                if (!request.isSuccessful) {
                    Log.w(TAG, "Review flow unavailable", request.exception)
                    return@addOnCompleteListener
                }
                if (activity.isFinishing || activity.isDestroyed) return@addOnCompleteListener
                manager.launchReviewFlow(activity, request.result)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not start review flow", e)
        }
    }
}

/** The Activity behind a Compose context, if there is one. */
fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}
