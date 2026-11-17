package com.summora.app.ui.podcast

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.runtime.CompositionLocalProvider
import kotlinx.coroutines.flow.filter
import com.summora.app.ui.review.InAppReview
import com.summora.app.ui.review.findActivity
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.summora.core.model.ImportantQuote
import com.summora.core.model.Podcast

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PodcastDetailsScreen(
    onNavigateBack: () -> Unit,
    onNavigateToAi: () -> Unit,
    onNavigateToAiWithQuery: ((String) -> Unit)? = null,
    onNavigateToCreator: (String) -> Unit,
    onNavigateToAuth: (() -> Unit)? = null,
    onReportProblem: () -> Unit = {},
    viewModel: PodcastDetailsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val contextualState by viewModel.contextualState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val view = LocalView.current
    val clipboardManager = LocalClipboardManager.current
    var showSavedBottomSheet by remember { mutableStateOf(false) }
    var showAuthBottomSheet by remember { mutableStateOf(false) }
    
    LaunchedEffect(viewModel) {
        viewModel.showAuthGuard.collect {
            showAuthBottomSheet = true
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.showSavedSuccess.collect {
            showSavedBottomSheet = true
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.requestReview.collect {
            context.findActivity()?.let { InAppReview.launch(it) }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0.dp),
                title = { },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (uiState is PodcastDetailsUiState.Success) {
                        val state = uiState as PodcastDetailsUiState.Success
                        val podcast = state.podcast
                        IconButton(
                            onClick = {
                                val shareIntent = Intent().apply {
                                    action = Intent.ACTION_SEND
                                    putExtra(Intent.EXTRA_TEXT, ShareText.build(podcast))
                                    type = "text/plain"
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Share Summary"))
                                viewModel.onShared(podcast)
                            }
                        ) {
                            Icon(Icons.Default.Share, contentDescription = "Share")
                        }
                        IconButton(
                            onClick = { 
                                viewModel.toggleBookmark(podcast, state.isBookmarked) 
                            }
                        ) {
                            Icon(
                                imageVector = if (state.isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                contentDescription = "Bookmark",
                                tint = if (state.isBookmarked) MaterialTheme.colorScheme.primary else LocalContentColor.current
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent
                )
            )
        }
    ) { paddingValues ->
        
        

        if (showSavedBottomSheet) {
            ModalBottomSheet(
                onDismissRequest = { showSavedBottomSheet = false },
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                dragHandle = { BottomSheetDefaults.DragHandle() },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 24.dp, end = 24.dp, bottom = 48.dp, top = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Saved",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Saved",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Podcast saved successfully.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                    )
                }
            }

            LaunchedEffect(showSavedBottomSheet) {
                kotlinx.coroutines.delay(600)
                showSavedBottomSheet = false
            }
        }
        
        if (showAuthBottomSheet) {
            ModalBottomSheet(
                onDismissRequest = { showAuthBottomSheet = false },
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                dragHandle = { BottomSheetDefaults.DragHandle() },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 24.dp, end = 24.dp, bottom = 48.dp, top = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.Bookmark,
                        contentDescription = "Sign In Required",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Sign In to Save",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Create an account or sign in to save your favorite podcasts, quotes, and more.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    if (onNavigateToAuth != null) {
                        Button(
                            onClick = {
                                showAuthBottomSheet = false
                                onNavigateToAuth()
                            },
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Sign in")
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        TextButton(
                            onClick = { showAuthBottomSheet = false },
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Text("Not now", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        Button(
                            onClick = { showAuthBottomSheet = false },
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Got it")
                        }
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            when (val state = uiState) {
                is PodcastDetailsUiState.Loading -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }
                is PodcastDetailsUiState.Error -> {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = state.message,
                            color = MaterialTheme.colorScheme.error
                        )
                        TextButton(onClick = onReportProblem) {
                            Text("Report a problem")
                        }
                    }
                }
                is PodcastDetailsUiState.Success -> {
                    // Update state to trigger bottom sheet properly
                    if (showSavedBottomSheet) {
                        // handled above
                    }
                    val customTextSelectionColors = TextSelectionColors(
                        handleColor = Color(0xFF8AB4F8),
                        backgroundColor = Color(0xFF8AB4F8).copy(alpha = 0.25f)
                    )
                    val askAiTextToolbar = remember(view, clipboardManager, state.podcast) {
                        AskAiTextToolbar(
                            view = view,
                            clipboardManager = clipboardManager,
                            onAskAiClicked = { selectedText ->
                                viewModel.explainSelectedText(selectedText, state.podcast)
                            }
                        )
                    }
                    CompositionLocalProvider(
                        LocalTextSelectionColors provides customTextSelectionColors,
                        LocalTextToolbar provides askAiTextToolbar
                    ) {
                        SelectionContainer {
                            PodcastDetailsContent(
                                podcast = state.podcast,
                                paddingValues = paddingValues,
                                onNavigateToAi = onNavigateToAi,
                                onNavigateToCreator = onNavigateToCreator,
                                onReachedEnd = { viewModel.onSummaryFinished(state.podcast) }
                            )
                        }
                    }

                    ContextualAskAiBottomSheet(
                        state = contextualState,
                        podcastTitle = state.podcast.title,
                        onDismiss = { viewModel.dismissContextualExplanation() },
                        onRetry = { viewModel.retryContextualExplanation(state.podcast) },
                        onReportProblem = {
                            viewModel.dismissContextualExplanation()
                            onReportProblem()
                        },
                        onNavigateToAskAi = { query ->
                            if (onNavigateToAiWithQuery != null) {
                                onNavigateToAiWithQuery(query)
                            } else {
                                onNavigateToAi()
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun PodcastDetailsContent(
    podcast: Podcast, 
    paddingValues: PaddingValues,
    onNavigateToAi: () -> Unit,
    onNavigateToCreator: (String) -> Unit,
    onReachedEnd: () -> Unit = {}
) {
    var isVisible by remember { mutableStateOf(false) }
    var showAllSummary by remember { mutableStateOf(false) }
    val context = LocalContext.current
    
    LaunchedEffect(Unit) {
        isVisible = true
    }

    val scrollState = rememberScrollState()

    // "Finished" = the reader scrolled to the bottom of a summary long enough to scroll.
    // The view model logs it once per visit, so repeated hits here are harmless.
    val latestOnReachedEnd by rememberUpdatedState(onReachedEnd)
    LaunchedEffect(scrollState) {
        snapshotFlow { scrollState.maxValue > 0 && scrollState.value >= scrollState.maxValue }
            .filter { it }
            .collect { latestOnReachedEnd() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = paddingValues.calculateTopPadding())
            .verticalScroll(scrollState)
            .padding(bottom = 80.dp)
    ) {
        AsyncImage(
                model = podcast.thumbnailUrl,
                contentDescription = podcast.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(16.dp))
            )
            Column(modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 4.dp)) {
                var isTitleExpanded by remember { mutableStateOf(false) }
                var showMoreButton by remember { mutableStateOf(false) }

                Box(modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { if (showMoreButton || isTitleExpanded) isTitleExpanded = !isTitleExpanded }
                ) {
                    Text(
                        text = podcast.title,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onBackground,
                        lineHeight = MaterialTheme.typography.headlineMedium.lineHeight * 1.1f,
                        maxLines = if (isTitleExpanded) Int.MAX_VALUE else 4,
                        overflow = TextOverflow.Ellipsis,
                        onTextLayout = { textLayoutResult ->
                            if (textLayoutResult.hasVisualOverflow) {
                                showMoreButton = true
                            }
                        }
                    )
                    if (showMoreButton && !isTitleExpanded) {
                        DisableSelection {
                            Text(
                                text = "... more",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(Color.Transparent, MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.background)
                                        )
                                    )
                                    .padding(start = 32.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                DisableSelection {
                    Text(
                        text = "By ${podcast.creatorName}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onNavigateToCreator(podcast.creatorId) }
                            .padding(vertical = 4.dp, horizontal = 2.dp)
                    )
                }
                
                Spacer(modifier = Modifier.height(12.dp))
                DisableSelection {
                    Button(
                        onClick = {
                            val url = "https://www.youtube.com/watch?v=${podcast.youtubeVideoId}"
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                            context.startActivity(intent)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color.Black
                        ),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp)
                    ) {
                        Text(
                            text = "Watch on YouTube",
                            style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp),
                            fontWeight = FontWeight.Bold,
                            color = Color.Black
                        )
                    }
                }
            }
                    
        if (podcast.tldr.isNotEmpty()) {
            ExpandableSection(title = "About", initiallyExpanded = true) {
                Text(
                    text = podcast.tldr,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 16.sp,
                        lineHeight = 26.sp,
                        letterSpacing = 0.2.sp
                    ),
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f),
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
            }
        }

        if (podcast.summarySections.isNotEmpty()) {
            ExpandableSection(title = "Summary", initiallyExpanded = true) {
                val visibleSections = if (showAllSummary) podcast.summarySections else podcast.summarySections.take(2)
                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                    visibleSections.forEach { section ->
                        PremiumSummaryCard(
                            title = section.heading,
                            body = section.content
                        )
                    }
                    
                    if (!showAllSummary && podcast.summarySections.size > 2) {
                        Spacer(modifier = Modifier.height(4.dp))
                        DisableSelection {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(24.dp))
                                    .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(24.dp))
                                    .clickable { showAllSummary = true },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Show all sections",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }
                
        if (podcast.keyTakeaways.isNotEmpty()) {
            ExpandableSection(title = "Key Takeaways", initiallyExpanded = false) {
                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                    podcast.keyTakeaways.forEachIndexed { index, takeaway ->
                        PremiumSummaryCard(
                            body = takeaway,
                            prefix = {
                                Text(
                                    text = "${index + 1}.",
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                )
                            }
                        )
                    }
                }
            }
        }

        if (podcast.actionItems.isNotEmpty()) {
            ExpandableSection(title = "Action Items", initiallyExpanded = false) {
                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                    podcast.actionItems.forEach { item ->
                        PremiumSummaryCard(
                            body = item,
                            prefix = {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp).offset(y = 2.dp)
                                )
                            }
                        )
                    }
                }
            }
        }

        if (podcast.importantQuotes.isNotEmpty()) {
            ExpandableSection(title = "Important Quotes", initiallyExpanded = false) {
                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                    podcast.importantQuotes.forEach { quote ->
                        QuoteItem(quote)
                    }
                }
            }
        }

        if (podcast.topics.isNotEmpty()) {
            ExpandableSection(title = "Topics Discussed", initiallyExpanded = false) {
                DisableSelection {
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(
                        modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp, top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        podcast.topics.forEach { topic ->
                            com.summora.app.ui.components.PremiumChip(text = topic)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(48.dp))
        DisableSelection {
            Button(
                onClick = onNavigateToAi,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 24.dp),
                shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Icon(Icons.Default.FormatQuote, contentDescription = null)
                Spacer(modifier = Modifier.width(12.dp))
                Text("Ask AI", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(modifier = Modifier.height(48.dp))
    }
}

@Composable
fun QuoteItem(quote: ImportantQuote) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF181818),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.04f))
    ) {
        Row(modifier = Modifier.padding(horizontal = 11.dp, vertical = 14.dp)) {
            DisableSelection {
                Text(
                    text = "❝",
                    fontSize = 22.sp,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.offset(y = (-2).dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = quote.text,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Normal,
                        fontStyle = FontStyle.Italic,
                        lineHeight = 25.sp,
                        letterSpacing = 0.15.sp
                    ),
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.9f)
                )
                if (!quote.speaker.isNullOrBlank() && quote.speaker != "Speaker") {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "— ${quote.speaker}",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)
                    )
                }
            }
        }
    }
}

@Composable
fun PremiumSummaryCard(
    title: String? = null,
    body: String,
    prefix: @Composable (() -> Unit)? = null
) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF181818),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.04f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 14.dp)
        ) {
            if (title != null) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    lineHeight = 24.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
            }
            Row(verticalAlignment = Alignment.Top) {
                if (prefix != null) {
                    DisableSelection {
                        prefix()
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                }
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 15.sp,
                        lineHeight = 26.sp,
                        letterSpacing = 0.1.sp
                    ),
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f)
                )
            }
        }
    }
}

@Composable
fun ExpandableSection(
    title: String,
    modifier: Modifier = Modifier,
    initiallyExpanded: Boolean = false,
    content: @Composable () -> Unit
) {
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(250)
    )

    Column(modifier = modifier.fillMaxWidth()) {
        DisableSelection {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(vertical = 12.dp, horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
                    modifier = Modifier.rotate(rotation)
                )
            }
        }
        
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(animationSpec = tween(250)) + fadeIn(animationSpec = tween(250)),
            exit = shrinkVertically(animationSpec = tween(250)) + fadeOut(animationSpec = tween(250))
        ) {
            Column {
                content()
            }
        }
    }
}
