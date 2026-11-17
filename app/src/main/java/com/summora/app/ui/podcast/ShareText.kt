package com.summora.app.ui.podcast

import com.summora.core.model.Podcast

/**
 * Builds the message sent when a reader shares a summary: one personal-sounding line with
 * the episode, its creator and the real reading time, then the Play Store link. Example:
 *
 *   Read the key ideas from “Are Entrepreneurs Born or Made?” by Nikhil Kamath in 2 minutes on Summora:
 *
 *   https://play.google.com/store/apps/details?id=com.summora.app&referrer=utm_source%3Dshare
 *
 * The title sits in quotation marks so a title ending in "?" can't run into "by <creator>".
 */
object ShareText {

    /** Short referrer so Play Console / Firebase can count installs that came from shares. */
    const val SHARE_LINK =
        "https://play.google.com/store/apps/details?id=com.summora.app&referrer=utm_source%3Dshare"

    private val QUOTE_CHARS = charArrayOf('"', '“', '”', '\'', '‘', '’', ' ')

    fun build(podcast: Podcast): String {
        val title = headline(podcast.title)
        val creator = podcast.creatorName.trim()
        val minutes = podcast.readingTimeMinutes

        return buildString {
            append("Read the key ideas from “").append(title).append("”")
            if (creator.isNotEmpty() && !title.contains(creator, ignoreCase = true)) {
                append(" by ").append(creator)
            }
            if (minutes > 0) {
                append(" in ").append(minutes).append(if (minutes == 1) " minute" else " minutes")
            }
            append(" on Summora:\n\n")
            append(SHARE_LINK)
        }
    }

    /** YouTube titles look like "Headline | Guests | Show"; keep only the headline. */
    internal fun headline(title: String): String =
        title.split("|")
            .map { it.trim().trim(*QUOTE_CHARS).trim() }
            .firstOrNull { it.isNotEmpty() }
            ?: title.trim()
}
