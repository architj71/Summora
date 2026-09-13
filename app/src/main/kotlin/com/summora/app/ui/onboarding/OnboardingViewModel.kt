package com.summora.app.ui.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.summora.core.common.AppResult
import com.summora.domain.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val authRepository: AuthRepository
) : ViewModel() {

    fun completeOnboarding(onSuccess: () -> Unit) {
        viewModelScope.launch {
            when (authRepository.completeOnboarding()) {
                is AppResult.Success -> {
                    onSuccess()
                }
                is AppResult.Failure -> {
                    // Even if it fails to sync, proceed so user isn't stuck
                    onSuccess()
                }
            }
        }
    }
}
