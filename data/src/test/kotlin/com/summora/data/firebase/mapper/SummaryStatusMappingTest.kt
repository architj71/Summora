package com.summora.data.firebase.mapper

import com.summora.core.model.SummaryStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class SummaryStatusMappingTest {

    @Test
    fun backendCompletedMapsToReady() {
        assertEquals(SummaryStatus.READY, "COMPLETED".toSummaryStatus())
    }

    @Test
    fun appSpellingsMapDirectly() {
        assertEquals(SummaryStatus.READY, "READY".toSummaryStatus())
        assertEquals(SummaryStatus.PROCESSING, "PROCESSING".toSummaryStatus())
        assertEquals(SummaryStatus.FAILED, "FAILED".toSummaryStatus())
        assertEquals(SummaryStatus.PENDING, "PENDING".toSummaryStatus())
    }

    @Test
    fun caseAndWhitespaceAreIgnored() {
        assertEquals(SummaryStatus.READY, " completed ".toSummaryStatus())
    }

    @Test
    fun unknownOrBlankFallsBackToPending() {
        assertEquals(SummaryStatus.PENDING, "".toSummaryStatus())
        assertEquals(SummaryStatus.PENDING, "SOMETHING_ELSE".toSummaryStatus())
    }
}
