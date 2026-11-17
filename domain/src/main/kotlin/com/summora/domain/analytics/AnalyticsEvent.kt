package com.summora.domain.analytics

/**
 * Product analytics events. Names and parameter keys follow Firebase/GA4 limits
 * (event names up to 40 chars, string values up to 100 chars). `share` and `login`
 * use GA4's recommended event names so they show up in the built-in reports.
 */
sealed class AnalyticsEvent(val name: String, val params: Map<String, String>) {

    /** A podcast summary screen loaded (logged once per visit). */
    class SummaryOpen(podcastId: String, creatorId: String) :
        AnalyticsEvent("summary_open", podcastParams(podcastId, creatorId))

    /**
     * The reader scrolled to the end of a summary and stayed on it at least 20 seconds,
     * so quick skims don't count (logged once per visit).
     */
    class SummaryFinished(podcastId: String, creatorId: String) :
        AnalyticsEvent("summary_finished", podcastParams(podcastId, creatorId))

    /** A question was sent to the AI, from the chat or from selected text. */
    class AskAi(source: AskAiSource, podcastId: String?) :
        AnalyticsEvent(
            "ask_ai",
            buildMap {
                put(PARAM_SOURCE, source.value)
                if (!podcastId.isNullOrBlank()) put(PARAM_PODCAST_ID, podcastId)
            }
        )

    /** A summary was shared through the share sheet. */
    class Share(podcastId: String, creatorId: String) :
        AnalyticsEvent(
            "share",
            mapOf(
                PARAM_CONTENT_TYPE to "podcast_summary",
                PARAM_ITEM_ID to podcastId,
                PARAM_CREATOR_ID to creatorId
            )
        )

    /** A podcast was saved to the library (not logged on unsave). */
    class Save(podcastId: String, creatorId: String) :
        AnalyticsEvent("save", podcastParams(podcastId, creatorId))

    /** A sign-in finished successfully. */
    class Login(method: LoginMethod) :
        AnalyticsEvent("login", mapOf(PARAM_METHOD to method.value))

    /** The app asked Play to show the rating sheet (Play may still decide not to show it). */
    class ReviewPromptRequested(finishedSummaries: Int) :
        AnalyticsEvent("review_prompt_requested", mapOf(PARAM_FINISHED_SUMMARIES to finishedSummaries.toString()))

    enum class AskAiSource(val value: String) { CHAT("chat"), SELECTION("selection") }

    enum class LoginMethod(val value: String) { GOOGLE("google"), GUEST("guest") }

    companion object {
        const val PARAM_PODCAST_ID = "podcast_id"
        const val PARAM_CREATOR_ID = "creator_id"
        const val PARAM_SOURCE = "source"
        const val PARAM_CONTENT_TYPE = "content_type"
        const val PARAM_ITEM_ID = "item_id"
        const val PARAM_METHOD = "method"
        const val PARAM_FINISHED_SUMMARIES = "finished_summaries"

        private fun podcastParams(podcastId: String, creatorId: String) =
            mapOf(PARAM_PODCAST_ID to podcastId, PARAM_CREATOR_ID to creatorId)
    }
}
