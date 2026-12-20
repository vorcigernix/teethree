package com.example.teethree.ui

import com.example.teethree.data.ConnectionStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectionStatusTest {
    private val start = 1_000_000L

    private fun phase(
        status: ConnectionStatus = ConnectionStatus.Reconnecting,
        downFor: Long,
        syncing: Boolean = false,
    ) = linkPhase(status, start, start + downFor, syncing)

    @Test
    fun connectingStaysQuietForThirtySeconds() {
        assertEquals(LinkPhase.Connecting, phase(ConnectionStatus.Connecting, downFor = 0))
        assertEquals(LinkPhase.Connecting, phase(downFor = 29_999))
        assertEquals(LinkPhase.Unreachable, phase(downFor = 30_000))
        // Nothing will retry on its own.
        assertEquals(LinkPhase.Unreachable, phase(ConnectionStatus.Disconnected, downFor = 0))
    }

    @Test
    fun aPhoneWaitingForApprovalAsksForItAtOnceAndKeepsAsking() {
        val waiting = linkPhase(ConnectionStatus.Reconnecting, start, start, awaitingApproval = true)
        assertEquals(LinkPhase.AwaitingApproval, waiting)
        // Not "can't reach" after thirty seconds: the host answered, it is waiting for you.
        assertEquals(
            LinkPhase.AwaitingApproval,
            linkPhase(ConnectionStatus.Reconnecting, start, start + 600_000, awaitingApproval = true),
        )
        assertTrue(waiting.offline)
        assertEquals("Approve this phone on studio", statusLineText(waiting, "studio"))
        // Once approved, the link is simply live.
        assertEquals(
            LinkPhase.Online,
            linkPhase(ConnectionStatus.Connected, null, start, awaitingApproval = true),
        )
    }

    @Test
    fun indicatorsOnlyMoveWhileATryIsInFlight() {
        val retrying = ConnectionStatus.Reconnecting
        // Moving while a try is out, resting once the next one is scheduled: the same in the
        // first thirty seconds as after them.
        assertTrue(linkAttempting(LinkPhase.Connecting, ConnectionStatus.Connecting, nextRetryAt = null))
        assertTrue(linkAttempting(LinkPhase.Connecting, retrying, nextRetryAt = null))
        assertFalse(linkAttempting(LinkPhase.Connecting, retrying, nextRetryAt = start + 16_000))
        assertTrue(linkAttempting(LinkPhase.Unreachable, retrying, nextRetryAt = null))
        assertFalse(linkAttempting(LinkPhase.Unreachable, retrying, nextRetryAt = start + 30_000))
        // Nothing retries on its own, so nothing moves.
        assertFalse(linkAttempting(LinkPhase.Unreachable, ConnectionStatus.Disconnected, nextRetryAt = null))
        // Connected is not an attempt.
        assertFalse(linkAttempting(LinkPhase.Syncing, ConnectionStatus.Connected, nextRetryAt = null))
        assertFalse(linkAttempting(LinkPhase.Online, ConnectionStatus.Connected, nextRetryAt = null))
    }

    @Test
    fun connectedSyncsThenGoesQuiet() {
        assertEquals(LinkPhase.Syncing, phase(ConnectionStatus.Connected, downFor = 0, syncing = true))
        assertEquals(LinkPhase.Online, phase(ConnectionStatus.Connected, downFor = 0))
    }

    @Test
    fun statusLineNamesTheHost() {
        assertEquals("Connecting to devbox…", statusLineText(LinkPhase.Connecting, "devbox"))
        assertEquals("Can't reach devbox", statusLineText(LinkPhase.Unreachable, "devbox"))
        assertNull(statusLineText(LinkPhase.Online, "devbox"))
    }

    @Test
    fun elapsedTimesStayShort() {
        assertEquals("42 s", elapsedShort(42_000))
        assertEquals("1 m 20 s", elapsedShort(80_000))
        assertEquals("12 m", elapsedShort(12 * 60_000 + 5_000))
        assertEquals("3 h", elapsedShort(3 * 3_600_000L))
    }
}
