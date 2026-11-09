package com.summora.app.ui.support

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.summora.app.ui.profile.ProfileAccentColor
import com.summora.app.ui.profile.ProfileBackgroundColor
import com.summora.app.ui.profile.ProfileBorderColor
import com.summora.app.ui.profile.ProfileCardColor
import com.summora.app.ui.profile.ProfileDangerColor
import com.summora.app.ui.profile.ProfilePrimaryText
import com.summora.app.ui.profile.ProfileSecondaryText
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SupportScreen(
    onNavigateBack: () -> Unit,
    viewModel: SupportViewModel = hiltViewModel()
) {
    var feedbackText by remember { mutableStateOf("") }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isSending = uiState is SupportUiState.Submitting
    val isSent = uiState is SupportUiState.Success
    val scrollState = rememberScrollState()

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        containerColor = ProfileBackgroundColor,
        topBar = {
            CenterAlignedTopAppBar(
                windowInsets = WindowInsets(0.dp),
                title = {
                    Text(
                        text = "Support & Feedback",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = ProfilePrimaryText
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = ProfilePrimaryText
                        )
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = ProfileBackgroundColor,
                    scrolledContainerColor = ProfileBackgroundColor
                )
            )
        }
    ) { paddingValues ->
        AnimatedContent(
            targetState = isSent,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "support_content"
        ) { sent ->
            if (sent) {
                // Sent confirmation state
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                        .padding(horizontal = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF1B2E24)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "Success",
                            tint = Color(0xFF4ADE80),
                            modifier = Modifier.size(36.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    Text(
                        text = "Message Sent!",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = ProfilePrimaryText
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "Thank you for your feedback. We read every message to make Summora better.",
                        fontSize = 15.sp,
                        color = ProfileSecondaryText,
                        textAlign = TextAlign.Center,
                        lineHeight = 22.sp
                    )

                    Spacer(modifier = Modifier.height(36.dp))

                    Button(
                        onClick = onNavigateBack,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(26.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color.Black
                        )
                    ) {
                        Text(
                            text = "Back to Profile",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    TextButton(
                        onClick = {
                            viewModel.resetState()
                            feedbackText = ""
                        }
                    ) {
                        Text(
                            text = "Send another note",
                            color = ProfileSecondaryText,
                            fontSize = 14.sp
                        )
                    }
                }
            } else {
                // Message composition state
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                        .imePadding()
                        .verticalScroll(scrollState)
                        .padding(horizontal = 24.dp)
                        .padding(bottom = 32.dp)
                ) {
                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = "How can we help?",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = ProfilePrimaryText
                    )
                    
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    Text(
                        text = "Send us your feedback, report a bug, or request a feature.",
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                        color = ProfileSecondaryText
                    )

                    Spacer(modifier = Modifier.height(28.dp))

                    Text(
                        text = "Message",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = ProfileSecondaryText,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )

                    OutlinedTextField(
                        value = feedbackText,
                        onValueChange = { feedbackText = it },
                        placeholder = { Text("Tell us what's on your mind...", color = ProfileSecondaryText.copy(alpha = 0.5f)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ProfileAccentColor,
                            unfocusedBorderColor = ProfileBorderColor,
                            focusedContainerColor = ProfileCardColor,
                            unfocusedContainerColor = ProfileCardColor,
                            focusedTextColor = ProfilePrimaryText,
                            unfocusedTextColor = ProfilePrimaryText,
                            cursorColor = ProfileAccentColor
                        ),
                        shape = RoundedCornerShape(12.dp),
                        enabled = !isSending
                    )

                    if (uiState is SupportUiState.Error) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = (uiState as SupportUiState.Error).message,
                            color = ProfileDangerColor,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(28.dp))

                    Button(
                        onClick = {
                            if (feedbackText.isNotBlank() && !isSending) {
                                viewModel.submitFeedback(feedbackText)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp),
                        shape = RoundedCornerShape(27.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color.Black,
                            disabledContainerColor = Color(0x33FFFFFF),
                            disabledContentColor = Color(0x66FFFFFF)
                        ),
                        enabled = feedbackText.isNotBlank() && !isSending
                    ) {
                        if (isSending) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = Color.Black,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text(
                                text = "Send Message",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}
