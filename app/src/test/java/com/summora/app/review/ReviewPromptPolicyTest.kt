package com.summora.app.review

import com.summora.domain.review.ReadingProgress
import com.summora.domain.review.ReviewPromptPolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewPromptPolicyTest {

    private val day = ReviewPromptPolicy.DAY_MILLIS
    private val now = 1_800_000_000_000L
    private val engaged = ReadingProgress(finishedSummaries = 3, activeDays = 2)

    private fun shouldPrompt(
        progress: ReadingProgress = engaged,
        lastPromptAt: Long = 0L,
        hadProblem: Boolean = false
    ) = ReviewPromptPolicy.shouldPrompt(progress, lastPromptAt, now, hadProblem)

    @Test
    fun noPromptBeforeThreeDifferentSummariesAreRead() {
        assertFalse(shouldPrompt(ReadingProgress(finishedSummaries = 0, activeDays = 0)))
        assertFalse(shouldPrompt(ReadingProgress(finishedSummaries = 2, activeDays = 2)))
    }

    @Test
    fun noPromptWhenEverythingWasReadOnASingleDay() {
        assertFalse(shouldPrompt(ReadingProgress(finishedSummaries = 10, activeDays = 1)))
    }

    @Test
    fun promptsAReturningReaderWhoWasNeverAsked() {
        assertTrue(shouldPrompt(engaged))
        assertTrue(shouldPrompt(ReadingProgress(finishedSummaries = 12, activeDays = 5)))
    }

    @Test
    fun noPromptAfterAProblemInThisSession() {
        assertFalse(shouldPrompt(engaged, hadProblem = true))
    }

    @Test
    fun waitsNinetyDaysBetweenPrompts() {
        assertFalse(shouldPrompt(lastPromptAt = now - 1 * day))
        assertFalse(shouldPrompt(lastPromptAt = now - 89 * day))
        assertTrue(shouldPrompt(lastPromptAt = now - 90 * day))
    }
}
