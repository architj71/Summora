package com.summora.app.ui.support

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
    var emailText by remember { mutableStateOf("") }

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
                .padding(horizontal = 24.dp)
        ) {
            Spacer(modifier = Modifier.height(24.dp))
            
            // Coming soon banner
            Surface(
                color = ProfileAccentColor.copy(alpha = 0.1f),
                shape = RoundedCornerShape(12.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, ProfileAccentColor.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = "Info",
                        tint = ProfileAccentColor,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Text(
                        text = "This feature is coming soon. The backend systems are currently being connected.",
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        color = ProfilePrimaryText
                    )
                }
            }

            Spacer(modifier = Modifier.height(32.dp))

            Text(
                text = "How can we help you today?",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = ProfilePrimaryText
            )
            
            Spacer(modifier = Modifier.height(8.dp))
            
            Text(
                text = "Send us your feedback, report a bug, or request a feature.",
                fontSize = 16.sp,
                color = ProfileSecondaryText
            )

            Spacer(modifier = Modifier.height(32.dp))

            Text(
                text = "Email Address",
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = ProfileSecondaryText,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            OutlinedTextField(
                value = emailText,
                onValueChange = { emailText = it },
                placeholder = { Text("you@example.com", color = ProfileSecondaryText.copy(alpha = 0.5f)) },
                modifier = Modifier.fillMaxWidth(),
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
                singleLine = true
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
                    .height(160.dp),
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

            Spacer(modifier = Modifier.height(32.dp))

            Button(
                onClick = { /* Coming soon */ },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ProfileAccentColor,
                    disabledContainerColor = ProfileAccentColor.copy(alpha = 0.5f)
                ),
                enabled = false // Disabled because it's coming soon
            ) {
                Text(
                    text = "Send Message",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }
    }
}
