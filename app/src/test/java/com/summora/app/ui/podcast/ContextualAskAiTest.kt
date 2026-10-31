package com.summora.app.ui.podcast

import org.junit.Assert.assertEquals
import org.junit.Test

class ContextualAskAiTest {

    @Test
    fun parseContextualExplanation_withStandardFormat_extractsBothSections() {
        val rawAiResponse = """
            **In this podcast**
            Dr. Sahar Yousef uses "biological prime time" to describe the 2-3 hours during the day when a person has the highest mental energy and focus.

            **General meaning**
            Biological prime time is the window of time each day when your body and brain are naturally most alert and productive based on your circadian rhythm.
        """.trimIndent()

        val (inPodcast, general) = parseContextualExplanation(rawAiResponse)

        assertEquals(
            "Dr. Sahar Yousef uses \"biological prime time\" to describe the 2-3 hours during the day when a person has the highest mental energy and focus.",
            inPodcast
        )
        assertEquals(
            "Biological prime time is the window of time each day when your body and brain are naturally most alert and productive based on your circadian rhythm.",
            general
        )
    }

    @Test
    fun parseContextualExplanation_withStreamingPartial_extractsInPodcastSection() {
        val partialAiResponse = """
            **In this podcast**
            The speaker explains that neuroplasticity allows
        """.trimIndent()

        val (inPodcast, general) = parseContextualExplanation(partialAiResponse)

        assertEquals("The speaker explains that neuroplasticity allows", inPodcast)
        assertEquals("", general)
    }

    @Test
    fun parseContextualExplanation_withEmptyString_returnsEmptyStrings() {
        val (inPodcast, general) = parseContextualExplanation("")

        assertEquals("", inPodcast)
        assertEquals("", general)
    }

    @Test
    fun parseContextualExplanation_withAlternativeMarkdownHeaders_extractsSections() {
        val rawAiResponse = """
            ### In this podcast
            Here it refers to deep focus sessions.

            ### General meaning
            A dedicated block of uninterrupted work.
        """.trimIndent()

        val (inPodcast, general) = parseContextualExplanation(rawAiResponse)

        assertEquals("Here it refers to deep focus sessions.", inPodcast)
        assertEquals("A dedicated block of uninterrupted work.", general)
    }
}
