package com.example.teethree.data

import java.time.Instant
import kotlinx.serialization.json.JsonObject

private val RunningStatuses = setOf("queued", "preparing", "starting", "running", "waiting")

/** The agent's own run is going: there is a step of its own to show and a run to steer. */
internal fun T3Thread.ownRunLive() = activeRunId != null || status in RunningStatuses

/**
 * A task is working while its agent runs, and also while work it handed off is still going: its
 * own run can be over, or parked, with subagents carrying on. A failed run stays failed, as on
 * the desktop, whatever it left behind.
 */
internal fun T3Thread.isWorking() = ownRunLive() || (!failed && backgroundWorkRuns())

/** A watch on a pull request: it holds a task open for days, with nothing running. */
internal fun JsonObject.watchesPullRequest() = string("taskId").startsWith("pull-request-watch:")

/**
 * Background work that is actually going on somewhere. The desktop's rule for what keeps a task
 * from being finished: subagents and background tasks do; a command or a monitor left running
 * does not, unless the agent is waiting for it. A watched pull request holds a task open too,
 * but only waits: nobody is working until the pull request moves.
 */
internal fun T3Thread.backgroundWorkRuns(): Boolean =
    runningSubagentCount > 0 ||
        pendingBackgroundTasks.any { raw ->
            val task = raw as? JsonObject ?: return@any false
            !task.watchesPullRequest() &&
                (task.bool("awaited") || task.string("kind") in setOf("subagent", "background_task"))
        }

/**
 * What a task with nothing running is parked on, in the desktop's words: "Watching pull request
 * #12". Null while it works, and when it waits on nothing.
 */
internal fun T3Thread.waitingOn(): String? =
    if (failed || isWorking()) null
    else
        pendingBackgroundTasks.filterIsInstance<JsonObject>()
            .firstOrNull { it.bool("awaited") && it.watchesPullRequest() }
            ?.let { it.nullableString("description")?.trim()?.takeIf(String::isNotEmpty) ?: "Waiting" }

/** What the background work is, when it is not subagents: the command the agent waits on, say. */
internal fun T3Thread.backgroundWorkLabel(): String? =
    pendingBackgroundTasks.filterIsInstance<JsonObject>()
        .firstOrNull {
            !it.watchesPullRequest() && it.string("kind") != "subagent" &&
                (it.bool("awaited") || it.string("kind") == "background_task")
        }
        ?.nullableString("description")?.trim()?.takeIf(String::isNotEmpty)

/** How many subagents are working for this task right now. */
internal fun T3Thread.subagentsRunning(): Int =
    maxOf(
        runningSubagentCount,
        pendingBackgroundTasks.count { (it as? JsonObject)?.string("kind") == "subagent" },
    )

internal val T3Thread.failed get() = status in setOf("failed", "error")

/** How a parent names a request the user has to settle in a subagent of its, or in a side chat. */
internal const val SubagentRequestKind = "subagent_request"
internal const val SideChatRequestKind = "side_chat_request"

/** A conversation under it waits on you, whatever it asks itself: the answer is given there. */
internal fun T3Thread.asksThroughChild() =
    childAsks ||
        (needsAttention && (pendingRequestKind == SubagentRequestKind || pendingRequestKind == SideChatRequestKind))

internal fun T3Thread.activityLabel(): String = when {
    needsAttention && pendingRequestKind == SubagentRequestKind -> "Subagent needs you"
    needsAttention && pendingRequestKind == SideChatRequestKind -> "Side chat needs you"
    needsAttention && pendingRequestKind == "user_input" -> "Answer a question"
    needsAttention && pendingRequestKind == "command" -> "Review command"
    needsAttention && pendingRequestKind in setOf("file_change", "file_write") -> "Review file changes"
    needsAttention && hasPendingRuntimeRequest -> "Review request"
    needsAttention && interactionMode == "plan" -> "Review plan"
    needsAttention -> "Needs your input"
    latestRunStopRequested && isWorking() -> "Stopping"
    failed -> "Run failed"
    // Its own run is over or parked, but work it handed off is still going.
    !ownRunLive() && backgroundWorkRuns() ->
        when (val agents = subagentsRunning()) {
            0 -> "Working in the background"
            1 -> "1 subagent running"
            else -> "$agents subagents running"
        }
    // Nothing is running, but it is not over either: say what it waits for.
    waitingOn() != null -> waitingOn()!!
    status == "completed" -> "Done"
    status == "idle" && activeRunId != null -> "Running"
    else -> status.replace('_', ' ').replaceFirstChar { it.uppercase() }
}

internal fun T3Thread.completedSinceVisit(): Boolean {
    val completed = parsedInstant(latestRunCompletedAt) ?: return false
    val visited = parsedInstant(lastVisitedAt) ?: return false
    // A task parked on a pull request has not finished: the agent picks it up again.
    return !isWorking() && waitingOn() == null && completed > visited
}

/**
 * Parents of a conversation that has stopped to ask you something and is on no list itself: a
 * subagent, or a side chat. Each parent maps to the conversation to open from it, the next one
 * down on the way to the one that asks, so its tray can point at a row of its own. Every thread
 * above a subagent says so in its place, up to the one that is listed; a side chat speaks only
 * for the conversation it was opened from. Derived from the list as it is now: a stored flag
 * would go stale as threads update one at a time.
 */
internal fun subagentRequests(threads: List<T3Thread>): Map<String, String> {
    val asking = threads.filter { it.childAwaitsUser && !it.archived }
    if (asking.isEmpty()) return emptyMap()
    val byId = threads.associateBy(T3Thread::id)
    val found = linkedMapOf<String, String>()
    for (child in asking) {
        val seen = hashSetOf(child.id)
        var below = child.id
        var parentId = child.lineage.nullableString("parentThreadId")
        while (parentId != null && seen.add(parentId)) {
            found.putIfAbsent(parentId, below)
            if (child.lineage.bool("sideChat")) break
            below = parentId
            parentId = byId[parentId]?.takeIf { !threadIsListed(it) }?.lineage?.nullableString("parentThreadId")
        }
    }
    return found
}

/**
 * The threads as lists show them: a parent whose subagent or side chat waits on you needs you
 * itself. A request of its own comes first, since that one is answered right there.
 */
internal fun List<T3Thread>.withSubagentRequests(): List<T3Thread> {
    val asking = subagentRequests(this)
    if (asking.isEmpty()) return this
    val sideChats = filter { it.lineage.bool("sideChat") }.mapTo(hashSetOf(), T3Thread::id)
    return map { thread ->
        val open = asking[thread.id] ?: return@map thread
        // What it asks itself is what it says; the one below still keeps it awake.
        if (thread.needsAttention && thread.hasPendingRuntimeRequest) thread.copy(childAsks = true)
        else
            thread.copy(
                needsAttention = true,
                childAsks = true,
                pendingRequestKind = if (open in sideChats) SideChatRequestKind else SubagentRequestKind,
            )
    }
}

/**
 * The listed conversation a thread hangs from: itself, or for a subagent or a side chat the one
 * its family starts at. Null when the way up is not loaded.
 */
internal fun listedAncestorId(thread: T3Thread, threads: List<T3Thread>): String? {
    val seen = hashSetOf<String>()
    var at: T3Thread? = thread
    while (at != null && seen.add(at.id)) {
        if (threadIsListed(at)) return at.id
        val parentId = at.lineage.nullableString("parentThreadId") ?: return null
        at = threads.firstOrNull { it.id == parentId }
    }
    return null
}

/**
 * Whether a review in order still waits at the conversation it stands on. One rule for every
 * page of that conversation, the subagents under it included: a request open on the page, or
 * whatever keeps the conversation among those that need you ([shown], the threads as lists
 * show them). Two rules would disagree for a plan or a card to fill in, and walking into a
 * subagent and back would read as an answer. Settled or snoozed, it is off that list, and the
 * review moves on: the question it sleeps on is still open on its page, and the snooze has
 * spoken for that one.
 */
internal fun holdsReview(
    reviewedId: String,
    openRequests: Boolean,
    shown: List<T3Thread>,
    now: Instant = Instant.now(),
): Boolean {
    val listed = shown.firstOrNull { it.id == reviewedId && !it.archived }
    val asleep = listed != null && threadSnoozed(listed, now)
    val sleptOn = asleep && listed?.questionSleptOn() == true
    return (openRequests && !sleptOn) || (listed != null && listed.needsAttention && !asleep)
}

internal fun List<WorkspaceEnvironmentShell>.attentionQueue(
    now: Instant = Instant.now(),
): List<WorkspaceThreadRef> = flatMap { source ->
    val hidden = hiddenThreadIds(source.threads, source.serverConfig)
    source.threads.withSubagentRequests().filter {
        it.needsAttention && !it.archived && threadIsListed(it) &&
            it.id !in hidden && !threadSnoozed(it, now)
    }.sortedBy { it.updatedAt }.map {
        WorkspaceThreadRef(source.connectionId, source.environmentId, it.id)
    }
}
