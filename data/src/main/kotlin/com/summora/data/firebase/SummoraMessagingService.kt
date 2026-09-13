package com.summora.data.firebase

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessagingService
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class SummoraMessagingService : FirebaseMessagingService() {
    @Inject lateinit var auth: FirebaseAuth
    @Inject lateinit var firestore: FirebaseFirestore

    override fun onNewToken(token: String) {
        val userId = auth.currentUser?.uid ?: return
        firestore.collection(FirestorePaths.USERS)
            .document(userId)
            .update("fcmTokens", FieldValue.arrayUnion(token))
    }
}
