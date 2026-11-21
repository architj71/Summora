package com.summora.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Vertical arrangement for lists that end with [BrandSignOff]: items are spaced by [space] from
 * the top, but when the whole list fits on screen the last item (the sign-off) is pinned to the
 * bottom instead of floating right under a short list. Lists longer than the screen are
 * unaffected: they scroll normally and the sign-off follows the last item.
 */
fun signOffAtBottom(space: Dp): Arrangement.Vertical = object : Arrangement.Vertical {
    override val spacing: Dp = space

    override fun Density.arrange(totalSize: Int, sizes: IntArray, outPositions: IntArray) {
        val gap = space.roundToPx()
        var y = 0
        sizes.forEachIndexed { i, size ->
            outPositions[i] = y
            y += size + gap
        }
        if (sizes.isNotEmpty()) {
            val last = sizes.lastIndex
            val bottom = totalSize - sizes[last]
            if (bottom > outPositions[last]) outPositions[last] = bottom
        }
    }
}

/** Sign-off lines, one per screen so each ending fits what the reader just did. */
object SignOffText {
    const val HOME = "stay curious."
    const val LIBRARY = "ideas worth keeping."
    const val PROFILE = "thanks for reading."
}

/**
 * Brand sign-off shown at the end of Home, Library and Profile: a bold, faded line ([title])
 * and a small "built with ❤️ in India". The heart is a separate Text so it keeps its full
 * colour instead of fading with the grey around it.
 */
@Composable
fun BrandSignOff(title: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.22f)
        )
        Spacer(modifier = Modifier.height(4.dp))
        val subtle = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.4f)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("built with ", style = MaterialTheme.typography.bodyMedium, color = subtle)
            Text("❤️", style = MaterialTheme.typography.bodyMedium)
            Text(" in India", style = MaterialTheme.typography.bodyMedium, color = subtle)
        }
    }
}
