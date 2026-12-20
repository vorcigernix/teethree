package com.example.teethree.data

import java.time.Instant

/** What the chat list can do to several chats at once. */
enum class BulkThreadAction {
    Settle,
    Unsettle,
    Snooze,
    Wake,
    Pin,
    Unpin,
    MarkUnread,
    Archive,
    Unarchive,
    Delete,
}

/**
 * Which of the selected chats each action applies to, as the desktop's mobile app works it out.
 * One difference: a chat that needs you or is working stays in Current whatever it says, so, as
 * it can't be swiped, it isn't settled or brought back from here either.
 */
internal class BulkThreadPlan(
    val selected: List<T3Thread>,
    private val targets: Map<BulkThreadAction, List<T3Thread>>,
) {
    fun targets(action: BulkThreadAction): List<T3Thread> = targets[action].orEmpty()

    /** The bar's lead action: settle what can be, else bring settled chats back, else unarchive. */
    val primary: BulkThreadAction? =
        listOf(BulkThreadAction.Settle, BulkThreadAction.Unsettle, BulkThreadAction.Unarchive)
            .firstOrNull { targets(it).isNotEmpty() }

    /** Snooze, or Wake once every selected chat is asleep. */
    val snoozeAction: BulkThreadAction =
        if (selected.isNotEmpty() && targets(BulkThreadAction.Wake).size == selected.size)
            BulkThreadAction.Wake
        else BulkThreadAction.Snooze
}

internal fun bulkThreadPlan(threads: List<T3Thread>, now: Instant, snoozing: Boolean): BulkThreadPlan {
    val targets = BulkThreadAction.entries.associateWith { mutableListOf<T3Thread>() }
    fun add(action: BulkThreadAction, thread: T3Thread) = targets.getValue(action).add(thread)
    for (thread in threads) {
        if (thread.archived) add(BulkThreadAction.Unarchive, thread)
        else {
            if (!thread.needsAttention && !thread.isWorking())
                add(if (thread.settled) BulkThreadAction.Unsettle else BulkThreadAction.Settle, thread)
            if (snoozing) {
                if (threadSnoozed(thread, now)) add(BulkThreadAction.Wake, thread)
                else if (threadCanSnooze(thread)) add(BulkThreadAction.Snooze, thread)
            }
            add(if (thread.pinned) BulkThreadAction.Unpin else BulkThreadAction.Pin, thread)
            if (canMarkUnread(thread)) add(BulkThreadAction.MarkUnread, thread)
            if (!thread.isWorking()) add(BulkThreadAction.Archive, thread)
        }
        add(BulkThreadAction.Delete, thread)
    }
    return BulkThreadPlan(threads, targets)
}

/**
 * Marking unread rewinds the visit to just before the latest run ended. A run that was stopped,
 * one still going and one already unread have nothing to rewind to.
 */
internal fun canMarkUnread(thread: T3Thread): Boolean =
    thread.latestRunCompletedAt != null &&
        !thread.latestRunStopRequested &&
        thread.status !in setOf("interrupted", "cancelled") &&
        !thread.isWorking() &&
        !thread.completedSinceVisit()

/** What to say when some of the chats did not take the action. */
internal fun bulkFailure(action: BulkThreadAction, failed: Int, total: Int): String {
    val chats = if (total == 1) "the chat" else "$failed of $total chats"
    return when (action) {
        BulkThreadAction.Settle -> "Couldn't settle $chats."
        BulkThreadAction.Unsettle -> "Couldn't move $chats back to Current."
        BulkThreadAction.Snooze -> "Couldn't snooze $chats."
        BulkThreadAction.Wake -> "Couldn't wake $chats."
        BulkThreadAction.Pin -> "Couldn't pin $chats."
        BulkThreadAction.Unpin -> "Couldn't unpin $chats."
        BulkThreadAction.MarkUnread -> "Couldn't mark $chats unread."
        BulkThreadAction.Archive -> "Couldn't archive $chats."
        BulkThreadAction.Unarchive -> "Couldn't unarchive $chats."
        BulkThreadAction.Delete -> "Couldn't delete $chats."
    }
}
