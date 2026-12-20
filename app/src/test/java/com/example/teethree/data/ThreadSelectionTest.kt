package com.example.teethree.data

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThreadSelectionTest {
    private val now = Instant.parse("2026-11-05T12:00:00Z")

    private fun thread(id: String) =
        T3Thread(
            id,
            "project",
            "Chat $id",
            "idle",
            ModelSelection("provider", "model"),
            null,
            false,
            "",
            "2026-11-05T08:00:00Z",
        )

    private fun BulkThreadPlan.ids(action: BulkThreadAction) = targets(action).map(T3Thread::id)

    @Test
    fun chatsThatNeedYouOrWorkStayInCurrentButCanStillBePinnedOrDeleted() {
        val idle = thread("idle")
        val settled = thread("settled").copy(settled = true)
        val asks = thread("asks").copy(needsAttention = true)
        val working = thread("working").copy(status = "running")

        val plan = bulkThreadPlan(listOf(idle, settled, asks, working), now, snoozing = false)

        assertEquals(listOf("idle"), plan.ids(BulkThreadAction.Settle))
        assertEquals(listOf("settled"), plan.ids(BulkThreadAction.Unsettle))
        assertEquals(listOf("idle", "settled", "asks", "working"), plan.ids(BulkThreadAction.Pin))
        assertEquals(listOf("idle", "settled", "asks", "working"), plan.ids(BulkThreadAction.Delete))
        // A working chat can't be archived out from under its agent.
        assertEquals(listOf("idle", "settled", "asks"), plan.ids(BulkThreadAction.Archive))
        assertEquals(BulkThreadAction.Settle, plan.primary)
    }

    @Test
    fun settledChatsComeBackWhenNothingElseCanBeSettled() {
        val plan =
            bulkThreadPlan(
                listOf(thread("a").copy(settled = true), thread("b").copy(needsAttention = true)),
                now,
                snoozing = false,
            )

        assertEquals(emptyList<String>(), plan.ids(BulkThreadAction.Settle))
        assertEquals(BulkThreadAction.Unsettle, plan.primary)
    }

    @Test
    fun archivedChatsCanOnlyBeUnarchivedOrDeleted() {
        val archived = thread("old").copy(archived = true, settled = true, pinned = true)

        val plan = bulkThreadPlan(listOf(archived), now, snoozing = true)

        BulkThreadAction.entries
            .filter { it != BulkThreadAction.Unarchive && it != BulkThreadAction.Delete }
            .forEach { assertEquals("$it", emptyList<String>(), plan.ids(it)) }
        assertEquals(listOf("old"), plan.ids(BulkThreadAction.Unarchive))
        assertEquals(BulkThreadAction.Unarchive, plan.primary)
    }

    @Test
    fun nothingIsSnoozedWhereTheDesktopCantSnooze() {
        val plan = bulkThreadPlan(listOf(thread("a")), now, snoozing = false)

        assertEquals(emptyList<String>(), plan.ids(BulkThreadAction.Snooze))
        assertEquals(emptyList<String>(), plan.ids(BulkThreadAction.Wake))
    }

    @Test
    fun theBarOffersWakeOnlyOnceEveryPickedChatIsAsleep() {
        val asleep = thread("asleep").copy(snoozedUntil = "2026-11-06T09:00:00Z")
        val awake = thread("awake")
        val approval =
            thread("approval").copy(hasPendingRuntimeRequest = true, pendingRequestKind = "approval")

        val mixed = bulkThreadPlan(listOf(asleep, awake, approval), now, snoozing = true)
        assertEquals(listOf("asleep"), mixed.ids(BulkThreadAction.Wake))
        // An approval keeps a chat awake, so it isn't offered a snooze.
        assertEquals(listOf("awake"), mixed.ids(BulkThreadAction.Snooze))
        assertEquals(BulkThreadAction.Snooze, mixed.snoozeAction)

        val sleeping = bulkThreadPlan(listOf(asleep), now, snoozing = true)
        assertEquals(BulkThreadAction.Wake, sleeping.snoozeAction)

        // A snooze that ran out has nothing left to wake.
        val lapsed = asleep.copy(snoozedUntil = "2026-11-05T11:00:00Z")
        assertEquals(BulkThreadAction.Snooze, bulkThreadPlan(listOf(lapsed), now, snoozing = true).snoozeAction)
    }

    @Test
    fun pinnedChatsAreUnpinnedAndTheRestPinned() {
        val plan = bulkThreadPlan(listOf(thread("a").copy(pinned = true), thread("b")), now, snoozing = false)

        assertEquals(listOf("a"), plan.ids(BulkThreadAction.Unpin))
        assertEquals(listOf("b"), plan.ids(BulkThreadAction.Pin))
    }

    @Test
    fun anEmptyPickHasNoLeadActionAndOffersASnooze() {
        val plan = bulkThreadPlan(emptyList(), now, snoozing = true)

        assertNull(plan.primary)
        assertEquals(BulkThreadAction.Snooze, plan.snoozeAction)
    }

    @Test
    fun onlyAFinishedRunThatWasReadCanBeMarkedUnread() {
        val read =
            thread("read")
                .copy(latestRunCompletedAt = "2026-11-05T10:00:00Z", lastVisitedAt = "2026-11-05T11:00:00Z")

        assertTrue(canMarkUnread(read))
        assertFalse("never ran", canMarkUnread(read.copy(latestRunCompletedAt = null)))
        assertFalse("already unread", canMarkUnread(read.copy(lastVisitedAt = "2026-11-05T09:00:00Z")))
        assertFalse("stopped", canMarkUnread(read.copy(latestRunStopRequested = true)))
        assertFalse("interrupted", canMarkUnread(read.copy(status = "interrupted")))
        assertFalse("still running", canMarkUnread(read.copy(status = "running")))
        assertEquals(
            listOf("read"),
            bulkThreadPlan(listOf(read, thread("fresh")), now, snoozing = false).ids(BulkThreadAction.MarkUnread),
        )
    }

    @Test
    fun aFailureSaysHowManyChatsDidNotTakeTheAction() {
        assertEquals("Couldn't settle 2 of 5 chats.", bulkFailure(BulkThreadAction.Settle, 2, 5))
        assertEquals("Couldn't move the chat back to Current.", bulkFailure(BulkThreadAction.Unsettle, 1, 1))
        assertEquals("Couldn't mark 1 of 3 chats unread.", bulkFailure(BulkThreadAction.MarkUnread, 1, 3))
        assertEquals("Couldn't delete the chat.", bulkFailure(BulkThreadAction.Delete, 1, 1))
    }
}
