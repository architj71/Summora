package com.summora.app.ui.support

import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.summora.app.BuildConfig
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

sealed interface SupportUiState {
    data object Idle : SupportUiState
    data object Submitting : SupportUiState
    data object Success : SupportUiState
    data class Error(val message: String) : SupportUiState
}

@HiltViewModel
class SupportViewModel @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val auth: FirebaseAuth
) : ViewModel() {

    private val _uiState = MutableStateFlow<SupportUiState>(SupportUiState.Idle)
    val uiState: StateFlow<SupportUiState> = _uiState.asStateFlow()

    fun submitFeedback(message: String) {
        val trimmed = message.trim()
        if (trimmed.isBlank()) return

        viewModelScope.launch {
            _uiState.value = SupportUiState.Submitting
            try {
                val user = auth.currentUser
                val feedbackData = hashMapOf(
                    "message" to trimmed,
                    "userId" to (user?.uid ?: "anonymous"),
                    "userEmail" to (user?.email ?: ""),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "appVersion" to BuildConfig.VERSION_NAME,
                    "buildCode" to BuildConfig.VERSION_CODE,
                    "deviceModel" to "${Build.MANUFACTURER} ${Build.MODEL}",
                    "osVersion" to Build.VERSION.RELEASE
                )

                firestore.collection("feedback").add(feedbackData).await()
                _uiState.value = SupportUiState.Success
            } catch (e: Exception) {
                _uiState.value = SupportUiState.Error(
                    e.localizedMessage ?: "Failed to send feedback. Please try again."
                )
            }
        }
    }

    fun resetState() {
        _uiState.value = SupportUiState.Idle
    }
}
