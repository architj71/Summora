package com.summora.data.firebase

import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.google.firebase.firestore.FirebaseFirestoreException
import com.summora.core.common.AppError

internal fun Throwable.toAppError(): AppError {
    // Record unexpected non-fatals to Crashlytics
    try {
        val shouldRecord = when (this) {
            is FirebaseFirestoreException -> this.code != FirebaseFirestoreException.Code.NOT_FOUND &&
                    this.code != FirebaseFirestoreException.Code.UNAVAILABLE
            else -> true
        }
        if (shouldRecord) {
            FirebaseCrashlytics.getInstance().recordException(this)
        }
    } catch (_: Exception) {
        // Ignored if Firebase is not initialized (e.g. unit tests)
    }

    return when (this) {
        is FirebaseFirestoreException -> when (code) {
            FirebaseFirestoreException.Code.UNAVAILABLE -> AppError.NetworkUnavailable
            FirebaseFirestoreException.Code.NOT_FOUND -> AppError.NotFound
            FirebaseFirestoreException.Code.PERMISSION_DENIED,
            FirebaseFirestoreException.Code.UNAUTHENTICATED -> AppError.Unauthorized
            else -> AppError.Remote(localizedMessage ?: "Firestore request failed")
        }
        is FirebaseAuthException -> AppError.Remote(localizedMessage ?: "Authentication failed")
        else -> AppError.Unknown(this)
    }
}
