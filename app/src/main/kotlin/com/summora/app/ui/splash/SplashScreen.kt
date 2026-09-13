package com.summora.app.ui.splash

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.summora.app.R
import com.summora.app.ui.auth.AuthState
import com.summora.app.ui.auth.AuthViewModel
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(
    onNavigateToHome: () -> Unit,
    onNavigateToAuth: () -> Unit,
    onNavigateToOnboarding: () -> Unit,
    viewModel: AuthViewModel = hiltViewModel()
) {
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    var startAnimation by remember { mutableStateOf(false) }

    val alphaAnim by animateFloatAsState(
        targetValue = if (startAnimation) 1f else 0f,
        animationSpec = tween(durationMillis = 1000)
    )
    val scaleAnim by animateFloatAsState(
        targetValue = if (startAnimation) 1f else 0.5f,
        animationSpec = tween(durationMillis = 1000)
    )

    LaunchedEffect(key1 = true) {
        startAnimation = true
        delay(1200) // Minimum splash duration

        when (val state = authState) {
            is AuthState.Authenticated -> {
                if (state.user.onboardingCompleted) {
                    onNavigateToHome()
                } else {
                    onNavigateToOnboarding()
                }
            }
            is AuthState.Unauthenticated -> {
                onNavigateToAuth()
            }
            is AuthState.Loading -> {
                // Wait for the auth state to resolve
            }
        }
    }
    
    // Also respond to auth state changes if they resolve after the delay
    LaunchedEffect(authState) {
        if (startAnimation) { // Only navigate after initial render
            delay(1200) // Ensure animation finishes before checking this effect
            when (val state = authState) {
                is AuthState.Authenticated -> {
                    if (state.user.onboardingCompleted) {
                        onNavigateToHome()
                    } else {
                        onNavigateToOnboarding()
                    }
                }
                is AuthState.Unauthenticated -> {
                    onNavigateToAuth()
                }
                is AuthState.Loading -> {}
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.summora_icon),
            contentDescription = "Summora Logo",
            modifier = Modifier
                .size(120.dp)
                .scale(scaleAnim)
                .alpha(alphaAnim)
                .clip(RoundedCornerShape(24.dp))
        )
    }
}
