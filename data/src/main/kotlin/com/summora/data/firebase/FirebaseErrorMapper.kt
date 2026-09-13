package com.summora.data.firebase

import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.firestore.FirebaseFirestoreException
import com.summora.core.common.AppError

internal fun Throwable.toAppError(): AppError = when (this) {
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
