package com.summora.app.ui.support

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Email
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.summora.app.ui.profile.ProfileAccentColor
import com.summora.app.ui.profile.ProfileBackgroundColor
import com.summora.app.ui.profile.ProfileBorderColor
import com.summora.app.ui.profile.ProfileCardColor
import com.summora.app.ui.profile.ProfilePrimaryText
import com.summora.app.ui.profile.ProfileSecondaryText

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SupportScreen(
    onNavigateBack: () -> Unit
) {
    var feedbackText by remember { mutableStateOf("") }
    val context = LocalContext.current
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
            
            // Direct Support contact card
            Surface(
                color = ProfileCardColor,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, ProfileBorderColor),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(ProfileAccentColor.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Email,
                            contentDescription = "Support Email",
                            tint = ProfileAccentColor,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Column {
                        Text(
                            text = "Direct Support",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ProfilePrimaryText
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "support@summora.app",
                            fontSize = 13.sp,
                            color = ProfileSecondaryText
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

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

            Spacer(modifier = Modifier.height(24.dp))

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
                shape = RoundedCornerShape(12.dp)
            )

            Spacer(modifier = Modifier.height(28.dp))

            Button(
                onClick = {
                    val intent = Intent(Intent.ACTION_SENDTO).apply {
                        data = Uri.parse("mailto:support@summora.app")
                        putExtra(Intent.EXTRA_SUBJECT, "Summora App Feedback")
                        putExtra(Intent.EXTRA_TEXT, feedbackText)
                    }
                    try {
                        context.startActivity(Intent.createChooser(intent, "Send Feedback via Email"))
                    } catch (_: Exception) {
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
                enabled = feedbackText.isNotBlank()
            ) {
                Text(
                    text = "Send Message",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
