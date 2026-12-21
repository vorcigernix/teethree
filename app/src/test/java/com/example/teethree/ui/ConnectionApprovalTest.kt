package com.example.teethree.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ConnectionApprovalTest {
    @Test
    fun theCodeShowsItsTwoHalvesSpacedApart() {
        assertEquals("FMVD - ER3W", approvalCodeDisplay("FMVD-ER3W"))
        // A code without halves shows as it came.
        assertEquals("FMVDER3W", approvalCodeDisplay("FMVDER3W"))
    }

    @Test
    fun theWaitNamesTheNextCheckRoundedUp() {
        val now = 1_000_000L
        assertEquals("Checking approval · next in 21 s", approvalCheckText(now + 20_500, now))
        // Never "0 s" while the next check is still ahead.
        assertEquals("Checking approval · next in 1 s", approvalCheckText(now + 10, now))
        // No check scheduled: one is out right now.
        assertEquals("Checking approval now…", approvalCheckText(null, now))
    }
}
