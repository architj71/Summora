package com.summora.domain.review

/** How much a reader has actually read on this device, for deciding when to ask for a rating. */
data class ReadingProgress(
    /** Different summaries read to the end (the same summary twice counts once). */
    val finishedSummaries: Int,
    /** Different calendar days on which the reader finished a summary. */
    val activeDays: Int
)

/**
 * Decides when to ask for a Play Store rating. We only ask readers who have clearly got
 * value from the app and come back for more:
 *  - they read [MIN_FINISHED_SUMMARIES] different summaries to the end,
 *  - on at least [MIN_ACTIVE_DAYS] different days,
 *  - nothing went wrong for them in this app session (a failed AI answer or a summary
 *    that didn't load), so we never ask right after a bad moment,
 *  - and at most once every [MIN_DAYS_BETWEEN_PROMPTS] days.
 *
 * This only picks *when* to ask. Google Play policy forbids asking how the reader feels
 * first and only sending happy readers to the rating card, so nothing is shown before it.
 * Play also applies its own quota, so a request is not a guarantee the card appears.
 */
object ReviewPromptPolicy {
    const val MIN_FINISHED_SUMMARIES = 3
    const val MIN_ACTIVE_DAYS = 2
    const val MIN_DAYS_BETWEEN_PROMPTS = 90L

    /** A summary only counts as read if the reader stayed on it at least this long. */
    const val MIN_READ_MILLIS = 20_000L

    const val DAY_MILLIS = 24L * 60 * 60 * 1000

    fun shouldPrompt(
        progress: ReadingProgress,
        lastPromptAtMillis: Long,
        nowMillis: Long,
        hadProblemThisSession: Boolean
    ): Boolean {
        if (hadProblemThisSession) return false
        if (progress.finishedSummaries < MIN_FINISHED_SUMMARIES) return false
        if (progress.activeDays < MIN_ACTIVE_DAYS) return false
        if (lastPromptAtMillis <= 0L) return true
        return nowMillis - lastPromptAtMillis >= MIN_DAYS_BETWEEN_PROMPTS * DAY_MILLIS
    }
}
