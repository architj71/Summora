package com.summora.app.ui.profile

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.summora.core.model.AppTheme
import com.summora.core.model.DownloadsPreference

val ProfileBackgroundColor = Color(0xFF000000)
val ProfileCardColor = Color(0xFF181818)
val ProfilePrimaryText = Color(0xFFFFFFFF)
val ProfileSecondaryText = Color(0xFFA9A9A9)
val ProfileDividerColor = Color(0x14FFFFFF) // 8% White
val ProfileBorderColor = Color(0x0AFFFFFF) // 4% White
val ProfileIconMuted = Color(0xFFA9A9A9)
val ProfileAccentColor = Color(0xFF7C5CFF)
val ProfileDangerColor = Color(0xFFFF6B6B)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    onNavigateToLibrary: (Int) -> Unit = {},
    onNavigateToLegal: (String) -> Unit = {},
    onNavigateToSupport: () -> Unit = {},
    onNavigateToAuth: () -> Unit = {},
    viewModel: ProfileViewModel = androidx.hilt.navigation.compose.hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    var showLogoutDialog by remember { mutableStateOf(false) }
    var showEditProfileSheet by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var showDownloadsDialog by remember { mutableStateOf(false) }
    var showInterestsSheet by remember { mutableStateOf(false) }
    
    val coroutineScope = rememberCoroutineScope()
    var toastJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var showToast by remember { mutableStateOf(false) }
    
    val showComingSoonMessage: () -> Unit = {
        toastJob?.cancel()
        toastJob = coroutineScope.launch {
            showToast = true
            delay(1800)
            showToast = false
        }
    }
    
    // Saved per account in Firestore (users/{uid}.interests) via ProfileViewModel.
    val selectedInterests = uiState.interests

    val user = uiState.user
    val isGuest = user?.isAnonymous == true || user == null
    val username = if (isGuest) "Guest" else user?.displayName?.takeIf { it.isNotBlank() } ?: "User Name"
    val email = if (isGuest) "Sign in to save your library" else user?.email?.takeIf { it.isNotBlank() } ?: "user@example.com"
    val firstInitial = if (isGuest) "G" else username.firstOrNull()?.toString()?.uppercase() ?: "U"

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        containerColor = ProfileBackgroundColor
    ) { paddingValues ->
        Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = paddingValues.calculateBottomPadding())
                    .statusBarsPadding(),
                contentPadding = PaddingValues(top = 0.dp, bottom = 24.dp)
            ) {
                item {
                Text(
                    text = "Profile",
                    style = MaterialTheme.typography.displayMedium,
                    color = ProfilePrimaryText,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 0.dp, bottom = 24.dp)
                )
            }

            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 24.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(88.dp)
                                .clip(CircleShape)
                                .background(ProfileAccentColor),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = firstInitial,
                                fontSize = 36.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                        
                        Spacer(modifier = Modifier.width(20.dp))
                        
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = username,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ProfilePrimaryText,
                                lineHeight = 30.sp
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = email,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = ProfileSecondaryText
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "${uiState.followingCount} Following",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = ProfileSecondaryText
                            )
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(20.dp))
                    
                    if (isGuest) {
                        Button(
                            onClick = {
                                // The in-app sign-in screen keeps the guest session until sign-in succeeds.
                                onNavigateToAuth()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = Color.Black
                            )
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    painter = androidx.compose.ui.res.painterResource(id = com.summora.app.R.drawable.ic_google),
                                    contentDescription = "Google Logo",
                                    tint = Color.Unspecified,
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text("Continue with Google", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            }
                        }
                    } else {
                        Row {
                            Surface(
                                color = ProfileCardColor,
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier
                                    .height(36.dp)
                                    .border(1.dp, ProfileBorderColor, RoundedCornerShape(18.dp))
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable { showEditProfileSheet = true }
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Edit Profile",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = ProfilePrimaryText
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    QuickActionCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Default.BookmarkBorder,
                        title = "Saved",
                        count = uiState.savedCount.toString(),
                        onClick = { onNavigateToLibrary(0) }
                    )
                    QuickActionCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Default.PeopleOutline,
                        title = "Following",
                        count = uiState.followingCount.toString(),
                        onClick = { onNavigateToLibrary(1) }
                    )
                    QuickActionCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Default.History,
                        title = "History",
                        count = uiState.historyCount.toString(),
                        onClick = { onNavigateToLibrary(2) }
                    )
                }
            }

            item {
                val currentThemeName = when (uiState.preferences.theme) {
                    AppTheme.DARK -> "Dark"
                    AppTheme.LIGHT -> "Light"
                    AppTheme.SYSTEM -> "System Default"
                }
                val currentDownloadsName = when (uiState.preferences.downloadsPreference) {
                    DownloadsPreference.WIFI_ONLY -> "Wi-Fi Only"
                    DownloadsPreference.MOBILE_AND_WIFI -> "Mobile + Wi-Fi"
                    DownloadsPreference.NEVER -> "Never"
                }

                ProfileSection(title = "Personalization") {
                    ProfileRowItem(
                        icon = Icons.Default.Language, 
                        title = "Language", 
                        value = uiState.preferences.language,
                        onClick = { showLanguageDialog = true }
                    )
                    ProfileDivider()
                    ProfileRowItem(
                        icon = Icons.Default.Interests, 
                        title = "Interests", 
                        value = if (selectedInterests.isNotEmpty()) "${selectedInterests.size} Selected" else "Manage",
                        onClick = { showInterestsSheet = true }
                    )
                    ProfileDivider()
                    ProfileRowItem(
                        icon = Icons.Default.Notifications, 
                        title = "Notifications", 
                        value = if (uiState.preferences.notificationsEnabled) "On" else "Off",
                        onClick = { viewModel.updateNotificationsEnabled(!uiState.preferences.notificationsEnabled) }
                    )
                    ProfileDivider()
                    ProfileRowItem(
                        icon = Icons.Default.ColorLens, 
                        title = "Appearance", 
                        value = currentThemeName,
                        onClick = { showThemeDialog = true }
                    )
                    ProfileDivider()
                    ProfileRowItem(
                        icon = Icons.Default.Download, 
                        title = "Downloads", 
                        value = currentDownloadsName,
                        onClick = { showDownloadsDialog = true }
                    )
                }
            }

            item {
                ProfileSection(title = "Follow Summora") {
                    ProfileRowItem(
                        icon = Icons.Default.PhotoCamera,
                        title = "Instagram",
                        onClick = { openLink(context, INSTAGRAM_URL) }
                    )
                    ProfileDivider()
                    ProfileRowItem(
                        icon = Icons.Default.BusinessCenter,
                        title = "LinkedIn",
                        onClick = { openLink(context, LINKEDIN_URL) }
                    )
                }
            }

            item {
                ProfileSection(title = "Account") {
                    ProfileRowItem(
                        icon = Icons.Default.WorkspacePremium,
                        title = "Current Plan", 
                        value = "Free",
                        iconTint = ProfileAccentColor
                    )
                    ProfileDivider()
                    ProfileRowItem(
                        icon = Icons.Default.SupportAgent, 
                        title = "Support & Feedback",
                        onClick = { onNavigateToSupport() }
                    )
                    ProfileDivider()
                    ProfileRowItem(
                        icon = Icons.Default.StarRate,
                        title = "Rate Summora",
                        onClick = { openPlayStoreListing(context) }
                    )
                    ProfileDivider()
                    ProfileRowItem(
                        icon = Icons.Default.PrivacyTip, 
                        title = "Privacy Policy",
                        onClick = { onNavigateToLegal("privacy_policy") }
                    )
                    ProfileDivider()
                    ProfileRowItem(
                        icon = Icons.Default.Description, 
                        title = "Terms of Service",
                        onClick = { onNavigateToLegal("terms_of_service") }
                    )
                    if (!isGuest) {
                        ProfileDivider()
                        ProfileRowItem(
                            icon = Icons.AutoMirrored.Filled.Logout,
                            title = "Log Out",
                            textColor = ProfileDangerColor,
                            iconTint = ProfileDangerColor,
                            onClick = { showLogoutDialog = true }
                        )
                    }
                }
            }

            item {
                // Same sign-off as Home and Library, with the app version below it.
                com.summora.app.ui.components.BrandSignOff(
                    com.summora.app.ui.components.SignOffText.PROFILE,
                    Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp)
                )
                Spacer(modifier = Modifier.height(20.dp))
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Summora v${com.summora.app.BuildConfig.VERSION_NAME}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Normal,
                        color = ProfileSecondaryText.copy(alpha = 0.35f)
                    )
                }
                Spacer(modifier = Modifier.height(36.dp))
            }
        }
        
        if (showLogoutDialog) {
            AlertDialog(
                onDismissRequest = { showLogoutDialog = false },
                title = { Text("Log out?") },
                text = { Text("You'll need to sign in again to access your saved podcasts, history, and preferences.") },
                confirmButton = {
                    TextButton(onClick = {
                        viewModel.signOut()
                        showLogoutDialog = false
                    }) {
                        Text("Log Out", color = ProfileDangerColor)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showLogoutDialog = false }) {
                        Text("Cancel", color = ProfilePrimaryText)
                    }
                },
                containerColor = ProfileCardColor,
                titleContentColor = ProfilePrimaryText,
                textContentColor = ProfileSecondaryText
            )
        }

        if (showEditProfileSheet) {
            EditProfileSheet(
                initialName = username,
                onDismiss = { showEditProfileSheet = false },
                onSave = { newName -> viewModel.updateProfile(newName) }
            )
        }


        if (showLanguageDialog) {
            val languageOptions = listOf("English", "Spanish", "French", "German", "Japanese")
            RadioDialog(
                title = "Select Language",
                options = languageOptions,
                selectedOption = uiState.preferences.language,
                onOptionSelected = { selected ->
                    if (selected == "English") {
                        viewModel.updateLanguage(selected)
                    } else {
                        showComingSoonMessage()
                    }
                },
                onDismiss = { showLanguageDialog = false }
            )
        }

        if (showThemeDialog) {
            val themeOptions = listOf("Dark", "Light", "System Default")
            val selectedThemeName = when (uiState.preferences.theme) {
                AppTheme.DARK -> "Dark"
                AppTheme.LIGHT -> "Light"
                AppTheme.SYSTEM -> "System Default"
            }
            RadioDialog(
                title = "Appearance",
                options = themeOptions,
                selectedOption = selectedThemeName,
                onOptionSelected = { selected ->
                    when (selected) {
                        "Dark" -> viewModel.updateTheme(AppTheme.DARK)
                        "System Default" -> viewModel.updateTheme(AppTheme.SYSTEM)
                        "Light" -> showComingSoonMessage()
                    }
                },
                onDismiss = { showThemeDialog = false }
            )
        }

        if (showDownloadsDialog) {
            val downloadsOptions = listOf("Wi-Fi Only", "Mobile + Wi-Fi", "Never")
            val selectedDownloadsName = when (uiState.preferences.downloadsPreference) {
                DownloadsPreference.WIFI_ONLY -> "Wi-Fi Only"
                DownloadsPreference.MOBILE_AND_WIFI -> "Mobile + Wi-Fi"
                DownloadsPreference.NEVER -> "Never"
            }
            RadioDialog(
                title = "Downloads Preference",
                options = downloadsOptions,
                selectedOption = selectedDownloadsName,
                onOptionSelected = { selected ->
                    when (selected) {
                        "Wi-Fi Only" -> viewModel.updateDownloadsPreference(DownloadsPreference.WIFI_ONLY)
                        "Never" -> viewModel.updateDownloadsPreference(DownloadsPreference.NEVER)
                        "Mobile + Wi-Fi" -> showComingSoonMessage()
                    }
                },
                onDismiss = { showDownloadsDialog = false }
            )
        }

        if (showInterestsSheet) {
            InterestsSheet(
                initialInterests = selectedInterests,
                onDismiss = { showInterestsSheet = false },
                onSave = { interests ->
                    viewModel.updateInterests(interests)
                    showInterestsSheet = false
                }
            )
        }

        AnimatedVisibility(
            visible = showToast,
            enter = fadeIn(tween(durationMillis = 220, easing = LinearOutSlowInEasing)) + 
                    slideInVertically(
                        animationSpec = tween(durationMillis = 220, easing = LinearOutSlowInEasing),
                        initialOffsetY = { 32 }
                    ),
            exit = fadeOut(tween(durationMillis = 180, easing = FastOutLinearInEasing)) + 
                   slideOutVertically(
                       animationSpec = tween(durationMillis = 180, easing = FastOutLinearInEasing),
                       targetOffsetY = { 20 }
                   ),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 24.dp)
                .padding(horizontal = 24.dp)
        ) {
            Surface(
                color = Color(0xFF26262B),
                shape = CircleShape,
                border = BorderStroke(1.dp, Color(0x38FFFFFF)),
                shadowElevation = 8.dp
            ) {
                Text(
                    text = "Coming soon",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.2.sp,
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 12.dp)
                )
            }
        }
    }
}
}

@Composable
fun QuickActionCard(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    title: String,
    count: String,
    onClick: () -> Unit
) {
    Surface(
        color = ProfileCardColor,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, ProfileBorderColor),
        modifier = modifier
            .height(88.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.Start
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = ProfileIconMuted,
                modifier = Modifier.size(24.dp)
            )
            Column {
                Text(
                    text = count,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = ProfilePrimaryText
                )
                Text(
                    text = title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = ProfileSecondaryText
                )
            }
        }
    }
}

@Composable
fun ProfileSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 0.dp).padding(bottom = 24.dp)) {
        Text(
            text = title,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            color = ProfilePrimaryText,
            modifier = Modifier.padding(bottom = 12.dp)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(ProfileCardColor)
                .border(1.dp, ProfileBorderColor, RoundedCornerShape(16.dp))
        ) {
            content()
        }
    }
}

@Composable
fun ProfileRowItem(
    icon: ImageVector,
    title: String,
    value: String? = null,
    textColor: Color = ProfilePrimaryText,
    iconTint: Color = ProfileIconMuted,
    chevronRotation: Float = 0f,
    onClick: () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = title,
            fontSize = 18.sp,
            fontWeight = FontWeight.Medium,
            color = textColor,
            modifier = Modifier.weight(1f)
        )
        if (value != null) {
            Text(
                text = value,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = ProfileSecondaryText,
                modifier = Modifier.padding(end = 8.dp)
            )
        }
        if (value == null) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                contentDescription = null,
                tint = ProfileIconMuted,
                modifier = Modifier.size(16.dp).rotate(chevronRotation)
            )
        }
    }
}

private const val INSTAGRAM_URL = "https://www.instagram.com/summora.app/"
private const val LINKEDIN_URL = "https://www.linkedin.com/company/summora-app/"

/** Opens a web link; the Instagram or LinkedIn app takes it over if installed. */
private fun openLink(context: android.content.Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (e: android.content.ActivityNotFoundException) {
        android.widget.Toast.makeText(context, "Couldn't open the link", android.widget.Toast.LENGTH_SHORT).show()
    }
}

/**
 * Opens Summora's Play Store page so readers can rate whenever they like. This is a plain
 * link to the listing, not the in-app rating card: Google asks apps not to put that card
 * behind a button, because Play may silently decide not to show it.
 */
private fun openPlayStoreListing(context: android.content.Context) {
    val packageName = context.packageName
    val playApp = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageName"))
        .setPackage("com.android.vending")
    val browser = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$packageName"))
    try {
        context.startActivity(playApp)
    } catch (e: android.content.ActivityNotFoundException) {
        try {
            context.startActivity(browser)
        } catch (e: android.content.ActivityNotFoundException) {
            android.widget.Toast.makeText(context, "Couldn't open the Play Store", android.widget.Toast.LENGTH_SHORT).show()
        }
    }
}

@Composable
fun ProfileDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 20.dp),
        thickness = 1.dp,
        color = ProfileDividerColor
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InterestsSheet(
    initialInterests: Set<String>,
    onDismiss: () -> Unit,
    onSave: (Set<String>) -> Unit
) {
    val availableTopics = listOf(
        "Business", "Health & Fitness", "Technology", 
        "Sports", "Science", "History", 
        "Arts & Culture", "Self-Improvement"
    )
    
    var selectedTopics by remember { mutableStateOf(initialInterests) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ProfileCardColor,
        dragHandle = { BottomSheetDefaults.DragHandle(color = ProfileSecondaryText) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp)
        ) {
            Text(
                text = "Your Interests",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = ProfilePrimaryText,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            
            Text(
                text = "Select topics you'd like to hear more about.",
                fontSize = 15.sp,
                color = ProfileSecondaryText,
                modifier = Modifier.padding(bottom = 24.dp)
            )
            
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.heightIn(max = 300.dp)
            ) {
                items(availableTopics) { topic ->
                    val isSelected = selectedTopics.contains(topic)
                    val backgroundColor by animateColorAsState(
                        targetValue = if (isSelected) Color.White else ProfileBackgroundColor,
                        animationSpec = tween(durationMillis = 180),
                        label = "interest_bg"
                    )
                    val contentColor by animateColorAsState(
                        targetValue = if (isSelected) Color(0xFF101010) else ProfilePrimaryText,
                        animationSpec = tween(durationMillis = 180),
                        label = "interest_text"
                    )
                    val borderColor by animateColorAsState(
                        targetValue = if (isSelected) Color.White else Color(0x24FFFFFF),
                        animationSpec = tween(durationMillis = 180),
                        label = "interest_border"
                    )

                    Surface(
                        color = backgroundColor,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, borderColor),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                selectedTopics = if (isSelected) {
                                    selectedTopics - topic
                                } else {
                                    selectedTopics + topic
                                }
                            }
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                text = topic,
                                fontSize = 14.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                color = contentColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            
            Spacer(modifier = Modifier.height(32.dp))
            
            Button(
                onClick = { onSave(selectedTopics) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ProfilePrimaryText
                )
            ) {
                Text(
                    text = "Save Interests",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = ProfileBackgroundColor
                )
            }
        }
    }
}

