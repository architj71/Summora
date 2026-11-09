package com.summora.app.ui.legal

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.summora.core.common.AppError
import com.summora.core.common.AppResult
import com.summora.domain.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface LegalUiState {
    data object Idle : LegalUiState
    data object Deleting : LegalUiState
    data object Deleted : LegalUiState
    data class Error(val message: String) : LegalUiState
}

@HiltViewModel
class LegalViewModel @Inject constructor(
    private val authRepository: AuthRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow<LegalUiState>(LegalUiState.Idle)
    val uiState: StateFlow<LegalUiState> = _uiState.asStateFlow()

    fun deleteAccount(onSuccess: () -> Unit) {
        viewModelScope.launch {
            _uiState.value = LegalUiState.Deleting
            when (val result = authRepository.deleteAccount()) {
                is AppResult.Success -> {
                    _uiState.value = LegalUiState.Deleted
                    onSuccess()
                }
                is AppResult.Failure -> {
                    val message = when (val err = result.error) {
                        is AppError.Remote -> err.message
                        is AppError.Unauthorized -> "Session expired. Please log in again."
                        else -> "Failed to delete account. Please try again."
                    }
                    _uiState.value = LegalUiState.Error(message)
                }
            }
        }
    }

    fun resetState() {
        _uiState.value = LegalUiState.Idle
    }
}
