package com.summora.app.analytics

import com.summora.domain.analytics.AnalyticsEvent
import com.summora.domain.analytics.AnalyticsEvent.AskAiSource
import com.summora.domain.analytics.AnalyticsEvent.LoginMethod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnalyticsEventTest {

    @Test
    fun eventNamesMatchTheTrackingPlan() {
        assertEquals("summary_open", AnalyticsEvent.SummaryOpen("p", "c").name)
        assertEquals("summary_finished", AnalyticsEvent.SummaryFinished("p", "c").name)
        assertEquals("ask_ai", AnalyticsEvent.AskAi(AskAiSource.CHAT, null).name)
        assertEquals("share", AnalyticsEvent.Share("p", "c").name)
        assertEquals("save", AnalyticsEvent.Save("p", "c").name)
        assertEquals("login", AnalyticsEvent.Login(LoginMethod.GOOGLE).name)
    }

    @Test
    fun podcastEventsCarryPodcastAndCreatorIds() {
        val params = AnalyticsEvent.SummaryOpen("vid123", "creator9").params
        assertEquals("vid123", params[AnalyticsEvent.PARAM_PODCAST_ID])
        assertEquals("creator9", params[AnalyticsEvent.PARAM_CREATOR_ID])
    }

    @Test
    fun askAiOmitsPodcastIdWhenThereIsNoContext() {
        val general = AnalyticsEvent.AskAi(AskAiSource.CHAT, null).params
        assertEquals("chat", general[AnalyticsEvent.PARAM_SOURCE])
        assertFalse(general.containsKey(AnalyticsEvent.PARAM_PODCAST_ID))

        val selection = AnalyticsEvent.AskAi(AskAiSource.SELECTION, "vid123").params
        assertEquals("selection", selection[AnalyticsEvent.PARAM_SOURCE])
        assertEquals("vid123", selection[AnalyticsEvent.PARAM_PODCAST_ID])
    }

    @Test
    fun namesAndKeysStayWithinFirebaseLimits() {
        val events = listOf(
            AnalyticsEvent.SummaryOpen("p", "c"),
            AnalyticsEvent.SummaryFinished("p", "c"),
            AnalyticsEvent.AskAi(AskAiSource.SELECTION, "p"),
            AnalyticsEvent.Share("p", "c"),
            AnalyticsEvent.Save("p", "c"),
            AnalyticsEvent.Login(LoginMethod.GUEST),
            AnalyticsEvent.ReviewPromptRequested(2)
        )
        val validName = Regex("^[a-zA-Z][a-zA-Z0-9_]{0,39}$")
        events.forEach { event ->
            assertTrue(event.name, validName.matches(event.name))
            event.params.keys.forEach { key -> assertTrue(key, validName.matches(key)) }
        }
    }
}
