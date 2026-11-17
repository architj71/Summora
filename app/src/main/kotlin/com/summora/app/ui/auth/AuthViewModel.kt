package com.summora.app.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.summora.core.common.AppError
import com.summora.core.common.AppResult
import com.summora.core.model.User
import com.summora.domain.analytics.AnalyticsEvent
import com.summora.domain.analytics.AnalyticsTracker
import com.summora.domain.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed class AuthState {
    object Loading : AuthState()
    data class Authenticated(val user: User) : AuthState()
    object Unauthenticated : AuthState()
}

sealed class SignInState {
    object Idle : SignInState()
    object Loading : SignInState()
    data class Success(val user: User) : SignInState()
    data class Error(val message: String) : SignInState()
}

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val analytics: AnalyticsTracker
) : ViewModel() {

    val authState: StateFlow<AuthState> = authRepository.currentUser
        .map { user ->
            if (user != null) {
                AuthState.Authenticated(user)
            } else {
                AuthState.Unauthenticated
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = AuthState.Loading
        )
        
    private val _signInState = MutableStateFlow<SignInState>(SignInState.Idle)
    val signInState: StateFlow<SignInState> = _signInState

    fun signInWithGoogle(idToken: String) {
        viewModelScope.launch {
            _signInState.value = SignInState.Loading
            when (val result = authRepository.signInWithGoogle(idToken)) {
                is AppResult.Success -> {
                    analytics.log(AnalyticsEvent.Login(AnalyticsEvent.LoginMethod.GOOGLE))
                    _signInState.value = SignInState.Success(result.value)
                }
                is AppResult.Failure -> {
                    val errorMsg = when(val e = result.error) {
                        is AppError.Remote -> e.message
                        is AppError.Local -> e.message
                        is AppError.Unknown -> e.cause?.message ?: "Unknown error"
                        else -> e.javaClass.simpleName
                    }
                    _signInState.value = SignInState.Error(errorMsg)
                }
            }
        }
    }

    fun signInAnonymously() {
        viewModelScope.launch {
            _signInState.value = SignInState.Loading
            when (val result = authRepository.signInAnonymously()) {
                is AppResult.Success -> {
                    analytics.log(AnalyticsEvent.Login(AnalyticsEvent.LoginMethod.GUEST))
                    _signInState.value = SignInState.Success(result.value)
                }
                is AppResult.Failure -> {
                    _signInState.value = SignInState.Error(
                        "Anonymous sign in failed"
                    )
                }
            }
        }
    }
    
    fun resetSignInState() {
        _signInState.value = SignInState.Idle
    }

    fun setSignInLoading() {
        _signInState.value = SignInState.Loading
    }

    fun setSignInError(message: String) {
        _signInState.value = SignInState.Error(message)
    }
}
