package com.summora.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.summora.core.model.Creator
import com.summora.core.model.Podcast

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor

@Composable
fun GlassSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    readOnly: Boolean = false,
    onClick: () -> Unit = {},
    onSearch: (String) -> Unit = {}
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .background(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = CircleShape
            )
            .clip(CircleShape)
            .clickable(enabled = readOnly, onClick = onClick)
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = "Search",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier.weight(1f),
                enabled = !readOnly,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onBackground),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = { onSearch(query) }
                ),
                decorationBox = { innerTextField ->
                    if (query.isEmpty()) {
                        Text(
                            text = "Search podcasts, creators...",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    innerTextField()
                }
            )
        }
    }
}

/**
 * Podcast card sizes used across Home. Large is for the hero rows (Continue Reading, New
 * Summaries, Must-Listen) and leaves a clear peek of the next card; small is for Today's Picks
 * and Trending, and fits two cards plus a peek.
 */
object PodcastCardSize {
    val Large = 240.dp
    val Small = 160.dp
    /** Gap between large cards in a row. */
    val LargeGap = 16.dp
    /** Gap between small cards in a row. */
    val SmallGap = 12.dp
}

@Composable
fun PremiumPodcastCard(
    podcast: Podcast,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isLarge: Boolean = true
) {
    PodcastCard(
        title = podcast.title,
        thumbnailUrl = podcast.thumbnailUrl,
        readingTimeMinutes = podcast.readingTimeMinutes,
        durationSeconds = podcast.durationSeconds,
        whenLabel = podcast.publishedAtEpochMillis.takeIf { it > 0 }?.let { releaseLabel(it) },
        onClick = onClick,
        modifier = modifier,
        isLarge = isLarge
    )
}

@Composable
fun HistoryPremiumPodcastCard(
    podcast: com.summora.core.model.HistoryPodcast,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isLarge: Boolean = true
) {
    PodcastCard(
        title = podcast.title,
        thumbnailUrl = podcast.thumbnailUrl,
        readingTimeMinutes = podcast.readingTimeMinutes,
        durationSeconds = podcast.durationSeconds,
        // History doesn't keep the release date; when you last opened it matters more here.
        whenLabel = podcast.lastVisitedAt.takeIf { it > 0 }?.let { visited ->
            val text = releaseLabel(visited).text
            // "Opened today", "Opened 3d ago", "Opened Nov 3" (month names keep their capital).
            val phrase = if (text == "Today" || text == "Yesterday") text.lowercase() else text
            ReleaseLabel("Opened $phrase", isNew = false)
        },
        onClick = onClick,
        modifier = modifier,
        isLarge = isLarge
    )
}

/**
 * One card layout for every podcast row, so cards in a row always line up: the title always
 * takes two lines, and the reading time sits on the thumbnail. Under the title: when the episode
 * came out ("2d ago") and how long the YouTube episode is ("1h 54m"); the thumbnail already
 * shows whose show it is.
 */
@Composable
private fun PodcastCard(
    title: String,
    thumbnailUrl: String,
    readingTimeMinutes: Int,
    durationSeconds: Long,
    whenLabel: ReleaseLabel?,
    onClick: () -> Unit,
    modifier: Modifier,
    isLarge: Boolean
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(if (isPressed) 0.98f else 1f, label = "press_scale")

    Box(
        modifier = modifier
            .width(if (isLarge) PodcastCardSize.Large else PodcastCardSize.Small)
            .scale(scale)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
    ) {
        Column {
            Box {
                AsyncImage(
                    model = thumbnailUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                )
                if (readingTimeMinutes > 0) {
                    // Reading time sits on the thumbnail (like a video's length on YouTube), so the
                    // line under the title has room for the full creator name.
                    ReadingTimeBadge(
                        minutes = readingTimeMinutes,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp)
                    )
                }
            }
            Column(
                modifier = Modifier.padding(
                    horizontal = if (isLarge) 12.dp else 10.dp,
                    vertical = if (isLarge) 10.dp else 8.dp
                )
            ) {
                Text(
                    text = title,
                    style = if (isLarge) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    minLines = 2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (whenLabel != null) {
                        Text(
                            text = whenLabel.text,
                            style = MaterialTheme.typography.labelMedium,
                            // New episodes stand out in the brand colour.
                            color = if (whenLabel.isNew) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (whenLabel.isNew) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                    if (durationSeconds > 0) {
                        if (whenLabel != null) {
                            Text(
                                text = " • ",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        // Play icon: this is the YouTube episode's length, not the reading time.
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Episode length",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = episodeLengthLabel(durationSeconds),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/** A YouTube episode's length: "45m" under an hour, then "1h 54m". */
fun episodeLengthLabel(durationSeconds: Long): String {
    val minutes = durationSeconds / 60
    return if (minutes < 60) "${minutes}m" else "${minutes / 60}h ${minutes % 60}m"
}

/** When an episode came out, for a card: [isNew] for the last 3 days. */
data class ReleaseLabel(val text: String, val isNew: Boolean)

/**
 * "Today", "Yesterday", "3d ago", "2w ago", then "Mar 5" this year and "Mar 2025" before that.
 */
fun releaseLabel(epochMillis: Long, now: Long = System.currentTimeMillis()): ReleaseLabel {
    val days = ((now - epochMillis).coerceAtLeast(0L) / 86_400_000L).toInt()
    val text = when {
        days == 0 -> "Today"
        days == 1 -> "Yesterday"
        days < 7 -> "${days}d ago"
        days < 28 -> "${days / 7}w ago"
        else -> {
            val published = java.util.Calendar.getInstance().apply { timeInMillis = epochMillis }
            val thisYear = java.util.Calendar.getInstance().apply { timeInMillis = now }.get(java.util.Calendar.YEAR)
            val pattern = if (published.get(java.util.Calendar.YEAR) == thisYear) "MMM d" else "MMM yyyy"
            java.text.SimpleDateFormat(pattern, java.util.Locale.getDefault()).format(java.util.Date(epochMillis))
        }
    }
    return ReleaseLabel(text, isNew = days < 3)
}

/** Book icon + "3 min" chip over a podcast thumbnail: the reading time of the summary. */
@Composable
private fun ReadingTimeBadge(minutes: Int, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color.Black.copy(alpha = 0.75f))
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Default.MenuBook,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(12.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = "$minutes min",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            maxLines = 1
        )
    }
}

@Composable
fun PremiumCreatorAvatar(
    creator: Creator,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(if (isPressed) 0.95f else 1f, label = "press_scale")

    Column(
        modifier = modifier
            .width(100.dp)
            .scale(scale)
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(90.dp)
                    .clip(CircleShape)
                    .background(
                        androidx.compose.ui.graphics.Brush.linearGradient(
                            run {
                                val colors = listOf(
                                    listOf(Color(0xFF673AB7), Color(0xFF512DA8)), // Deep Purple
                                    listOf(Color(0xFF3F51B5), Color(0xFF303F9F)), // Indigo
                                    listOf(Color(0xFF009688), Color(0xFF00796B)), // Teal
                                    listOf(Color(0xFF4CAF50), Color(0xFF388E3C)), // Emerald
                                    listOf(Color(0xFF2196F3), Color(0xFF1976D2)), // Blue
                                    listOf(Color(0xFFFFC107), Color(0xFFFFA000))  // Amber
                                )
                                val hash = Math.abs(creator.name.hashCode())
                                colors[hash % colors.size]
                            }
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                val initials = creator.name.split(" ").take(2).mapNotNull { it.firstOrNull()?.toString()?.uppercase() }.joinToString("")
                Text(
                    text = initials,
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White
                )
            }
            AsyncImage(
                model = creator.imageUrl,
                contentDescription = creator.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(90.dp)
                    .clip(CircleShape)
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = creator.name,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun PremiumChip(
    text: String,
    onClick: () -> Unit = {},
    /** Larger, easier-to-tap chip for navigation rows such as Home's Categories. */
    isLarge: Boolean = false
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(if (isPressed) 0.97f else 1f, label = "press_scale")

    Box(
        modifier = Modifier
            .scale(scale)
            .clip(RoundedCornerShape(32.dp))
            .background(MaterialTheme.colorScheme.secondary)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.tertiary,
                shape = RoundedCornerShape(32.dp)
            )
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .then(if (isLarge) Modifier.heightIn(min = 40.dp) else Modifier)
            .padding(horizontal = 20.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = if (isLarge) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}
