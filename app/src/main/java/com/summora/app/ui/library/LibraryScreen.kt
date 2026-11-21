package com.summora.app.ui.library

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import com.summora.app.ui.components.BrandSignOff
import com.summora.app.ui.components.SignOffText
import com.summora.app.ui.components.signOffAtBottom
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PeopleOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.summora.core.model.FollowingCreator
import com.summora.core.model.HistoryPodcast
import com.summora.core.model.SavedPodcast
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    initialTab: Int = 0,
    onNavigateToPodcast: (String) -> Unit = {},
    onNavigateToCreator: (String) -> Unit = {},
    viewModel: LibraryViewModel = hiltViewModel()
) {
    var selectedTab by remember(initialTab) { mutableStateOf(LibraryTab.fromIndex(initialTab)) }
    var showClearHistoryDialog by remember { mutableStateOf(false) }

    val savedState by viewModel.savedState.collectAsState()
    val historyState by viewModel.historyState.collectAsState()
    val followingState by viewModel.followingState.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val pendingDeletions = remember { mutableStateListOf<String>() }

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            Text(
                text = "Library",
                style = MaterialTheme.typography.displayMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 0.dp, bottom = 20.dp)
            )

            LazyRow(
                contentPadding = PaddingValues(horizontal = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(bottom = 16.dp)
            ) {
                items(LibraryTab.entries.toTypedArray()) { tab ->
                    val isSelected = selectedTab == tab
                    val backgroundColor by animateColorAsState(
                        if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                        label = "tab_bg"
                    )
                    val textColor by animateColorAsState(
                        if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onBackground,
                        label = "tab_text"
                    )

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(24.dp))
                            .background(backgroundColor)
                            .clickable { selectedTab = tab }
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tab.title,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = textColor
                        )
                    }
                }
            }

            Box(modifier = Modifier.fillMaxSize()) {
                when (selectedTab) {
                    LibraryTab.SAVED -> {
                        when (val state = savedState) {
                            is LibraryTabState.Loading -> {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(36.dp),
                                        strokeWidth = 2.5.dp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            is LibraryTabState.Error -> {
                                LibraryErrorState(
                                    message = state.message,
                                    onRetry = { viewModel.observeSaved() }
                                )
                            }
                            is LibraryTabState.Success -> {
                                if (state.items.isEmpty()) {
                                    LibraryEmptyState(LibraryTab.SAVED)
                                } else {
                                    LazyColumn(
                                        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 24.dp),
                                        verticalArrangement = signOffAtBottom(12.dp),
                                        modifier = Modifier.fillMaxSize()
                                    ) {
                                        items(items = state.items, key = { it.podcastId }) { podcast ->
                                            LibraryPodcastItem(
                                                title = podcast.title,
                                                creatorName = podcast.creatorName,
                                                thumbnailUrl = podcast.thumbnailUrl,
                                                readingTimeMinutes = podcast.readingTimeMinutes,
                                                onClick = { onNavigateToPodcast(podcast.podcastId) },
                                                onCreatorClick = { onNavigateToCreator(podcast.creatorId) }
                                            )
                                        }
                                        item { BrandSignOff(SignOffText.LIBRARY, Modifier.padding(top = 16.dp)) }
                                    }
                                }
                            }
                        }
                    }
                    LibraryTab.FOLLOWING -> {
                        when (val state = followingState) {
                            is LibraryTabState.Loading -> {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(36.dp),
                                        strokeWidth = 2.5.dp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            is LibraryTabState.Error -> {
                                LibraryErrorState(
                                    message = state.message,
                                    onRetry = { viewModel.observeFollowing() }
                                )
                            }
                            is LibraryTabState.Success -> {
                                if (state.items.isEmpty()) {
                                    LibraryEmptyState(LibraryTab.FOLLOWING)
                                } else {
                                    LazyColumn(
                                        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 24.dp),
                                        verticalArrangement = signOffAtBottom(16.dp),
                                        modifier = Modifier.fillMaxSize()
                                    ) {
                                        items(items = state.items, key = { it.creatorId }) { creator ->
                                            LibraryCreatorItem(
                                                creator = creator,
                                                onClick = { onNavigateToCreator(creator.creatorId) }
                                            )
                                        }
                                        item { BrandSignOff(SignOffText.LIBRARY, Modifier.padding(top = 16.dp)) }
                                    }
                                }
                            }
                        }
                    }
                    LibraryTab.HISTORY -> {
                        when (val state = historyState) {
                            is LibraryTabState.Loading -> {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(36.dp),
                                        strokeWidth = 2.5.dp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            is LibraryTabState.Error -> {
                                LibraryErrorState(
                                    message = state.message,
                                    onRetry = { viewModel.observeHistory() }
                                )
                            }
                            is LibraryTabState.Success -> {
                                if (state.items.isEmpty()) {
                                    LibraryEmptyState(LibraryTab.HISTORY)
                                } else {
                                    Column(modifier = Modifier.fillMaxSize()) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 24.dp, vertical = 0.dp),
                                            horizontalArrangement = Arrangement.End
                                        ) {
                                            TextButton(onClick = { showClearHistoryDialog = true }) {
                                                Text("Clear All", color = MaterialTheme.colorScheme.error)
                                            }
                                        }
                                        LazyColumn(
                                            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 24.dp),
                                            verticalArrangement = signOffAtBottom(12.dp),
                                            modifier = Modifier.fillMaxSize()
                                        ) {
                                            val visibleHistory = state.items.filter { it.podcastId !in pendingDeletions }
                                            items(visibleHistory, key = { it.podcastId }) { podcast ->
                                                val dismissState = rememberSwipeToDismissBoxState(
                                                    confirmValueChange = { dismissValue ->
                                                        if (dismissValue == SwipeToDismissBoxValue.EndToStart || dismissValue == SwipeToDismissBoxValue.StartToEnd) {
                                                            val pid = podcast.podcastId
                                                            pendingDeletions.add(pid)
                                                            coroutineScope.launch {
                                                                val result = snackbarHostState.showSnackbar(
                                                                    message = "Removed from History",
                                                                    actionLabel = "Undo",
                                                                    duration = SnackbarDuration.Short
                                                                )
                                                                if (result == SnackbarResult.ActionPerformed) {
                                                                    pendingDeletions.remove(pid)
                                                                } else {
                                                                    viewModel.removeFromHistory(pid)
                                                                    pendingDeletions.remove(pid)
                                                                }
                                                            }
                                                            true
                                                        } else {
                                                            false
                                                        }
                                                    }
                                                )

                                                SwipeToDismissBox(
                                                    state = dismissState,
                                                    backgroundContent = {
                                                        Box(
                                                            modifier = Modifier
                                                                .fillMaxSize()
                                                                .clip(RoundedCornerShape(12.dp))
                                                                .background(MaterialTheme.colorScheme.errorContainer),
                                                            contentAlignment = Alignment.CenterEnd
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Default.Delete,
                                                                contentDescription = "Delete",
                                                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                                                modifier = Modifier.padding(end = 24.dp)
                                                            )
                                                        }
                                                    },
                                                    content = {
                                                        LibraryPodcastItem(
                                                            title = podcast.title,
                                                            creatorName = podcast.creatorName,
                                                            thumbnailUrl = podcast.thumbnailUrl,
                                                            readingTimeMinutes = podcast.readingTimeMinutes,
                                                            onClick = { onNavigateToPodcast(podcast.podcastId) },
                                                            onCreatorClick = { onNavigateToCreator(podcast.creatorId) }
                                                        )
                                                    }
                                                )
                                            }
                                            if (visibleHistory.isNotEmpty()) {
                                                item { BrandSignOff(SignOffText.LIBRARY, Modifier.padding(top = 16.dp)) }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        
        if (showClearHistoryDialog) {
            AlertDialog(
                onDismissRequest = { showClearHistoryDialog = false },
                title = { Text("Clear History") },
                text = { Text("Are you sure you want to clear your entire reading history? This cannot be undone.") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            viewModel.clearHistory()
                            showClearHistoryDialog = false
                        }
                    ) {
                        Text("Clear", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showClearHistoryDialog = false }) {
                        Text("Cancel")
                    }
                }
            )
        }
    }
}

@Composable
fun LibraryPodcastItem(
    title: String,
    creatorName: String,
    thumbnailUrl: String,
    readingTimeMinutes: Int,
    onClick: () -> Unit,
    onCreatorClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by androidx.compose.animation.core.animateFloatAsState(if (isPressed) 0.98f else 1f, label = "press")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .scale(scale)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.background)
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsyncImage(
            model = thumbnailUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .height(72.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(16.dp))
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 20.sp
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = creatorName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.clickable(onClick = onCreatorClick)
                )
                Text(
                    text = " • $readingTimeMinutes min",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun LibraryCreatorItem(
    creator: FollowingCreator,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.secondary)
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsyncImage(
            model = creator.profileImageUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(60.dp)
                .clip(CircleShape)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column {
            Text(
                text = creator.creatorName,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
    }
}

@Composable
fun LibraryEmptyState(tab: LibraryTab) {
    val (icon, title, message) = when (tab) {
        LibraryTab.SAVED -> Triple(
            Icons.Default.BookmarkBorder,
            "Nothing saved yet",
            "Save podcast summaries to read them anytime, even offline."
        )
        LibraryTab.FOLLOWING -> Triple(
            Icons.Default.PeopleOutline,
            "No creators followed yet",
            "Follow your favorite podcast creators to keep up with their latest episodes."
        )
        LibraryTab.HISTORY -> Triple(
            Icons.Default.History,
            "No reading history yet",
            "Summaries you read will appear here so you can easily revisit them."
        )
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .padding(horizontal = 32.dp, vertical = 24.dp)
            .fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .size(88.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(MaterialTheme.colorScheme.secondary),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(38.dp),
                tint = MaterialTheme.colorScheme.primary
            )
        }
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            fontWeight = FontWeight.Bold,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.widthIn(max = 280.dp),
            lineHeight = 20.sp
        )
    }
}

@Composable
fun LibraryEmptyState(tabIndex: Int) {
    LibraryEmptyState(LibraryTab.fromIndex(tabIndex))
}

@Composable
fun LibraryErrorState(
    message: String,
    onRetry: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp, vertical = 24.dp)
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        Spacer(modifier = Modifier.height(16.dp))
        OutlinedButton(
            onClick = onRetry,
            shape = RoundedCornerShape(20.dp)
        ) {
            Text("Retry")
        }
    }
}
