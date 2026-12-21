package com.example.teethree.ui

import com.example.teethree.data.NativeLimitPool
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class UsageCaptionTest {
    // A Monday.
    private val now = Instant.parse("2026-12-21T12:00:00Z")
    private val utc = ZoneId.of("UTC")

    private fun pool(remaining: Int, accounts: Int = 1, resetsAt: String? = null) =
        NativeLimitPool("codex", "Weekly", remaining, accounts, "weekly", resetsAt)

    @Test
    fun aResetWithinTheWeekReadsAsItsDay() {
        val sunday = DayOfWeek.SUNDAY.getDisplayName(TextStyle.SHORT, Locale.getDefault())
        assertEquals(
            "1 account · resets $sunday",
            limitPoolCaption(pool(96, resetsAt = "2026-12-27T00:00:00Z"), now, utc),
        )
    }

    @Test
    fun aResetLaterTodayReadsAsItsTime() {
        assertEquals(
            "2 accounts · pooled average · resets 18:00",
            limitPoolCaption(pool(40, accounts = 2, resetsAt = "2026-12-21T18:00:00Z"), now, utc),
        )
    }

    @Test
    fun aResetAWeekOrMoreAwayReadsAsItsDate() {
        assertEquals(
            "1 account · resets Dec 28",
            limitPoolCaption(pool(10, resetsAt = "2026-12-28T09:00:00Z"), now, utc).replace(
                java.time.format.DateTimeFormatter.ofPattern("MMM d").format(java.time.LocalDate.of(2026, 12, 28)),
                "Dec 28",
            ),
        )
    }

    @Test
    fun aFullWindowWithNoResetSaysSo() {
        assertEquals("1 account · full quota", limitPoolCaption(pool(100), now, utc))
    }

    @Test
    fun aResetThatHasPassedIsLeftOut() {
        assertEquals("1 account", limitPoolCaption(pool(50, resetsAt = "2026-12-20T00:00:00Z"), now, utc))
    }
}
