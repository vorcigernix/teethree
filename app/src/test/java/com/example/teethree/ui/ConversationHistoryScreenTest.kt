package com.example.teethree.ui

import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConversationHistoryScreenTest {
    private val prague = ZoneId.of("Europe/Prague")
    private val now = ZonedDateTime.of(2026, 12, 21, 18, 5, 0, 0, prague)

    @Test
    fun checkpointsTodayShowOnlyTheLocalTime() {
        // The environment sends UTC; Prague is an hour ahead in December.
        assertEquals("15:20", checkpointTime("2026-12-21T14:20:01.419Z", now, Locale.US))
        assertEquals("00:30", checkpointTime("2026-12-20T23:30:00Z", now, Locale.US))
    }

    @Test
    fun earlierDaysAddTheDateAndEarlierYearsTheYear() {
        assertEquals("Dec 20, 22:59", checkpointTime("2026-12-20T21:59:00Z", now, Locale.US))
        assertEquals("Jan 3 2025, 10:00", checkpointTime("2025-01-03T09:00:00Z", now, Locale.US))
        assertEquals("Mar 2, 09:15", checkpointTime("2026-03-02T09:15:00+01:00", now, Locale.US))
    }

    @Test
    fun timesThatCannotBeReadAreLeftOutRatherThanShownRaw() {
        assertNull(checkpointTime("", now, Locale.US))
        assertNull(checkpointTime("yesterday", now, Locale.US))
    }
}
