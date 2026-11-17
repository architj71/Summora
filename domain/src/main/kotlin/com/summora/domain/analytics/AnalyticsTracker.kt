package com.summora.domain.analytics

/**
 * Records product analytics events. Implementations must never throw:
 * analytics is best-effort and must not affect app behaviour.
 */
interface AnalyticsTracker {
    fun log(event: AnalyticsEvent)
}
