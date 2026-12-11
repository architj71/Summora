package com.summora.app.ui.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.summora.app.R
import com.summora.app.ui.components.BrandSignOff
import com.summora.app.ui.components.SignOffText
import com.summora.app.ui.components.PremiumChip
import com.summora.app.ui.components.PremiumCreatorAvatar
import com.summora.app.ui.components.PodcastCardSize
import com.summora.app.ui.components.PremiumPodcastCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onNavigateToCreator: (String) -> Unit,
    onNavigateToPodcast: (String) -> Unit,
    onNavigateToSearch: (String) -> Unit,
    onNavigateToCategory: (String) -> Unit,
    onNavigateToNotifications: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var searchQuery by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        containerColor = MaterialTheme.colorScheme.background
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            when (val state = uiState) {
                is HomeUiState.Loading -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }
                is HomeUiState.Error -> {
                    Text(
                        text = "Error: ${state.message}",
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                is HomeUiState.Success -> {
                    // The feed ends with a brand sign-off, then 32dp so it rests clearly above the
                    // bottom bar instead of hugging it.
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Column(modifier = Modifier.padding(horizontal = 24.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Image(
                                        painter = painterResource(R.drawable.summora_icon),
                                        contentDescription = "Summora",
                                        modifier = Modifier
                                            .size(36.dp)
                                            .offset(x = (-4).dp), // adjust padding slightly to align the visual weight of the icon
                                        contentScale = ContentScale.Fit
                                    )
                                    IconButton(
                                        onClick = onNavigateToNotifications,
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Notifications,
                                            contentDescription = "Notifications",
                                            tint = MaterialTheme.colorScheme.onBackground
                                        )
                                    }
                                }
                                
                                val timeOfDay = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
                                val greetingPrefix = when (timeOfDay) {
                                    in 0..11 -> "Good morning"
                                    in 12..16 -> "Good afternoon"
                                    else -> "Good evening"
                                }
                                val greetingText = if (state.userName.isNullOrBlank()) {
                                    greetingPrefix
                                } else {
                                    "$greetingPrefix, ${state.userName}"
                                }

                                Text(
                                    text = greetingText,
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                
                                com.summora.app.ui.components.GlassSearchBar(
                                    query = "",
                                    onQueryChange = {},
                                    readOnly = true,
                                    onClick = { onNavigateToSearch("") },
                                    modifier = Modifier.padding(bottom = 8.dp)
                                )
                            }
                        }

                        if (state.continueReading.isNotEmpty()) {
                            item {
                                SectionHeader("Continue Reading")
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 24.dp),
                                    horizontalArrangement = Arrangement.spacedBy(PodcastCardSize.LargeGap)
                                ) {
                                    items(state.continueReading) { podcast ->
                                        com.summora.app.ui.components.HistoryPremiumPodcastCard(
                                            podcast = podcast, 
                                            onClick = { onNavigateToPodcast(podcast.podcastId) }, 
                                            isLarge = true
                                        )
                                    }
                                }
                            }
                        }

                        // Order: today's picks and what's new first, then ways to explore (categories
                        // and creators together), then the classics and what's trending.
                        if (state.dailyPicks.isNotEmpty()) {
                            item {
                                SectionHeader("Today's Picks")
                                // Only two picks: they share the screen width evenly instead of scrolling.
                                Row(
                                    modifier = Modifier.padding(horizontal = 24.dp),
                                    horizontalArrangement = Arrangement.spacedBy(PodcastCardSize.SmallGap)
                                ) {
                                    state.dailyPicks.forEach { podcast ->
                                        PremiumPodcastCard(
                                            podcast = podcast,
                                            onClick = { onNavigateToPodcast(podcast.id) },
                                            isLarge = false,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    if (state.dailyPicks.size == 1) Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }

                        if (state.latestPodcasts.isNotEmpty()) {
                            item {
                                SectionHeader("New Summaries")
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 24.dp),
                                    horizontalArrangement = Arrangement.spacedBy(PodcastCardSize.LargeGap)
                                ) {
                                    items(items = state.latestPodcasts, key = { it.id }) { podcast ->
                                        PremiumPodcastCard(
                                            podcast = podcast,
                                            onClick = { onNavigateToPodcast(podcast.id) },
                                            isLarge = true
                                        )
                                    }
                                }
                            }
                        }

                        if (state.categories.isNotEmpty()) {
                            item {
                                SectionHeader("Categories")
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 24.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(items = state.categories, key = { it }) { category ->
                                        PremiumChip(
                                            text = category,
                                            onClick = { onNavigateToCategory(category) },
                                            isLarge = true
                                        )
                                    }
                                }
                            }
                        }

                        if (state.featuredCreators.isNotEmpty()) {
                            item {
                                SectionHeader("Featured Creators")
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 24.dp),
                                    horizontalArrangement = Arrangement.spacedBy(24.dp)
                                ) {
                                    items(items = state.featuredCreators, key = { it.id }) { creator ->
                                        PremiumCreatorAvatar(
                                            creator = creator,
                                            onClick = { onNavigateToCreator(creator.id) }
                                        )
                                    }
                                }
                            }
                        }

                        if (state.mustListenPodcasts.isNotEmpty()) {
                            item {
                                SectionHeader("Must-Listen Episodes")
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 24.dp),
                                    horizontalArrangement = Arrangement.spacedBy(PodcastCardSize.LargeGap)
                                ) {
                                    items(items = state.mustListenPodcasts, key = { it.id }) { podcast ->
                                        PremiumPodcastCard(
                                            podcast = podcast,
                                            onClick = { onNavigateToPodcast(podcast.id) },
                                            isLarge = true
                                        )
                                    }
                                }
                            }
                        }

                        if (state.trendingPodcasts.isNotEmpty()) {
                            item {
                                SectionHeader("Trending")
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 24.dp),
                                    horizontalArrangement = Arrangement.spacedBy(PodcastCardSize.SmallGap)
                                ) {
                                    items(items = state.trendingPodcasts, key = { it.id }) { podcast ->
                                        PremiumPodcastCard(
                                            podcast = podcast,
                                            onClick = { onNavigateToPodcast(podcast.id) },
                                            isLarge = false
                                        )
                                    }
                                }
                            }
                        }

                        // Brand sign-off so the end of the feed feels intentional.
                        item {
                            BrandSignOff(SignOffText.HOME, Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 12.dp)
    )
}
