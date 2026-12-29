package com.example.teethree.awareness

import com.example.teethree.data.WorkspaceEnvironmentPhase
import com.example.teethree.data.WorkspaceEnvironmentShell
import com.example.teethree.data.activityLabel
import com.example.teethree.data.failed
import com.example.teethree.data.hiddenThreadIds
import com.example.teethree.data.isWorking
import com.example.teethree.data.threadIsListed
import com.example.teethree.data.threadSnoozed
import com.example.teethree.data.withSubagentRequests
import java.net.URLEncoder
import java.time.Instant

/**
 * One conversation as the watcher sees it: enough to tell when it starts asking for you, finishes
 * or fails, and to name it in a notification.
 */
internal data class WatchedThread(
    val id: String,
    val title: String,
    val project: String = "",
    /** Where its notification opens: /threads/<environment>/<thread>. Null when the host has no id. */
    val path: String? = null,
    val working: Boolean = false,
    /** Set while it needs you; a new request reads differently from the one before. */
    val attention: String? = null,
    /** What it needs, as the lists say it: "Review command", "Answer a question". */
    val attentionLabel: String = "",
    /** The request is a question to answer rather than something to approve. */
    val asksQuestion: Boolean = false,
    val failed: Boolean = false,
    /** Someone asked the run to stop: its end is no news to them. */
    val stopping: Boolean = false,
    /** The latest run and when it ended, which tell one ending from the next. */
    val run: String? = null,
    val completedAt: String? = null,
    /** The latest message it shows: after a run, usually the agent's last words. */
    val preview: String = "",
)

/**
 * A machine's conversations. [live] while its shell is current. [stays] when its connection stays
 * open after the app leaves the screen, so a watch can follow it there.
 */
internal data class WatchedEnvironment(
    val key: String,
    val live: Boolean,
    val stays: Boolean,
    val threads: List<WatchedThread>,
)

internal enum class WatchChange {
    NeedsYou,
    Finished,
    Failed,
}

internal data class WatchEvent(
    val change: WatchChange,
    val environment: String,
    val thread: WatchedThread,
) {
    /** The same change reads the same each time, so a repeat is never posted twice. */
    val alertId: String
        get() =
            "local:$environment:${thread.id}:" +
                when (change) {
                    WatchChange.NeedsYou -> "asks:${thread.attention}"
                    WatchChange.Finished -> "done:${thread.run}:${thread.completedAt}"
                    WatchChange.Failed -> "failed:${thread.run}:${thread.completedAt}"
                }

    val title: String
        get() = thread.title.ifBlank { "Untitled task" }.take(120)

    val body: String
        get() =
            when (change) {
                WatchChange.NeedsYou ->
                    listOf(thread.attentionLabel.ifBlank { "Needs your input" }, thread.project)
                WatchChange.Failed -> listOf("Run failed", thread.project)
                WatchChange.Finished ->
                    listOf("Finished", plainPreview(thread.preview).ifBlank { thread.project })
            }
                .filter(String::isNotBlank)
                .joinToString(" · ")
}

/** A message as one plain line for a notification: no Markdown marks, no line breaks. */
internal fun plainPreview(text: String, limit: Int = 280): String {
    val flat =
        text
            .lineSequence()
            .map { line ->
                line
                    .trim()
                    .replace(Regex("^#{1,6}\\s+"), "")
                    .replace(Regex("^>\\s?"), "")
                    .replace(Regex("^[-*+]\\s+"), "")
            }
            .joinToString(" ")
            .replace(Regex("\\[([^\\]]+)]\\([^)]*\\)"), "$1")
            .replace("**", "")
            .replace("__", "")
            .replace("`", "")
            .replace(Regex("\\s+"), " ")
            .trim()
    return if (flat.length <= limit) flat else flat.take(limit - 1).trimEnd() + "…"
}

/**
 * Tells what changed between looks at the machines. A machine seen for the first time only sets
 * the baseline, and so does one back after a gap longer than [gapMs]: what happened while nobody
 * looked isn't news. While the app watches for you, though, a link that drops mid-run must not
 * lose its ending, so [update] bridges any gap.
 */
internal class AgentWatchTracker(
    private val gapMs: Long = 2 * 60_000L,
    /** How long a machine that dropped mid-run still counts as working. */
    private val offlineWorkMs: Long = 10 * 60_000L,
) {
    private class Seen(
        var threads: Map<String, WatchedThread>,
        var stays: Boolean,
        var offlineSince: Long? = null,
    )

    private val seen = linkedMapOf<String, Seen>()

    fun update(
        environments: List<WatchedEnvironment>,
        now: Long,
        bridgeGaps: Boolean,
    ): List<WatchEvent> {
        val events = mutableListOf<WatchEvent>()
        seen.keys.retainAll(environments.mapTo(hashSetOf(), WatchedEnvironment::key))
        for (environment in environments) {
            val prior = seen[environment.key]
            prior?.stays = environment.stays
            if (!environment.live) {
                if (prior != null && prior.offlineSince == null) prior.offlineSince = now
                continue
            }
            val current = environment.threads.associateBy(WatchedThread::id)
            val away = prior?.offlineSince?.let { now - it } ?: 0L
            if (prior == null || (away > gapMs && !bridgeGaps)) {
                seen[environment.key] = Seen(current, environment.stays)
                continue
            }
            for (thread in environment.threads) {
                val change = change(prior.threads[thread.id], thread) ?: continue
                events += WatchEvent(change, environment.key, thread)
            }
            prior.threads = current
            prior.offlineSince = null
        }
        return events
    }

    /**
     * The conversations a watch follows: those on machines that stay connected, as last seen. A
     * machine that dropped mid-run counts for [offlineWorkMs], then no longer.
     */
    fun followed(now: Long): List<WatchedThread> =
        seen.values.filter { it.stays && reachable(it, now) }.flatMap { it.threads.values }

    /** Some agent on a machine that stays connected is working, or was when its link dropped. */
    fun working(now: Long): Boolean = followed(now).any(WatchedThread::working)

    /** A followed machine dropped mid-run: what the card shows may be out of date. */
    fun reconnecting(now: Long): Boolean =
        seen.values.any { seen ->
            seen.stays &&
                seen.offlineSince != null &&
                reachable(seen, now) &&
                seen.threads.values.any(WatchedThread::working)
        }

    private fun reachable(seen: Seen, now: Long) =
        seen.offlineSince.let { it == null || now - it <= offlineWorkMs }

    private fun change(before: WatchedThread?, after: WatchedThread): WatchChange? {
        if (after.attention != null)
            return if (after.attention != before?.attention) WatchChange.NeedsYou else null
        before ?: return null
        if (after.failed)
            return if (!before.failed || after.run != before.run) WatchChange.Failed else null
        if (after.working || before.stopping || after.stopping) return null
        // A run can start and end between two looks, while the link was down.
        val ended =
            before.working ||
                (after.run != null && after.run != before.run && after.completedAt != null)
        return if (ended) WatchChange.Finished else null
    }
}

/**
 * The live card in the relay's own terms, so a card the app makes reads like one the relay
 * pushes: who needs you first, then who works, then runs that ended while the watch was on.
 */
internal fun watchCardData(
    followed: List<WatchedThread>,
    ended: List<WatchEvent>,
    reconnecting: Boolean,
): Map<String, String> {
    val asking = followed.filter { it.attention != null }
    val working = followed.filter { it.attention == null && it.working }
    val busy = (asking + working).mapTo(hashSetOf(), WatchedThread::id)
    val done =
        ended
            .asReversed()
            .filter { it.change != WatchChange.NeedsYou && it.thread.id !in busy }
            .distinctBy { it.thread.id }
    val rows =
        asking.map { (if (it.asksQuestion) ActivityPhase.INPUT else ActivityPhase.APPROVAL) to it } +
            working.map { ActivityPhase.RUNNING to it } +
            done.map {
                (if (it.change == WatchChange.Failed) ActivityPhase.FAILED
                else ActivityPhase.COMPLETED) to it.thread
            }
    val data = linkedMapOf<String, String>()
    data["activity_phase"] =
        when {
            asking.isNotEmpty() ->
                if (asking.first().asksQuestion) "waiting_for_input" else "waiting_for_approval"
            reconnecting -> "stale"
            working.isNotEmpty() -> "running"
            done.any { it.change == WatchChange.Failed } -> "failed"
            done.isNotEmpty() -> "completed"
            // Sent, and the host hasn't said the run started yet.
            else -> "starting"
        }
    if (rows.isEmpty()) data["activity_title"] = "Starting"
    rows.take(5).forEachIndexed { index, (phase, thread) ->
        data["activity_line_$index"] =
            listOf(phase.status, thread.title.ifBlank { "Untitled task" }, thread.project)
                .joinToString("\t") { it.replace('\t', ' ').replace('\n', ' ') }
    }
    data["activity_active_count"] = (asking.size + working.size).toString()
    data["activity_attention_count"] = asking.size.toString()
    (asking.firstOrNull() ?: rows.singleOrNull()?.second)?.path?.let {
        data["activity_path"] = it
    }
    return data
}

/**
 * The machines as the watcher follows them: each listed conversation as the lists show it, with
 * a subagent's request on its parent. Hidden and snoozed conversations stay quiet. The machine
 * the app is connected to is the one whose link stays open off screen.
 */
internal fun watchedEnvironments(
    shells: List<WorkspaceEnvironmentShell>,
    selectedConnectionId: String?,
    now: Instant,
): List<WatchedEnvironment> =
    shells.map { shell ->
        val hidden = hiddenThreadIds(shell.threads, shell.serverConfig)
        val projects = shell.projects.associate { it.id to it.title }
        fun encode(part: String) = URLEncoder.encode(part, Charsets.UTF_8.name()).replace("+", "%20")
        WatchedEnvironment(
            key = shell.environmentId ?: "connection:${shell.connectionId}",
            live = shell.phase == WorkspaceEnvironmentPhase.Live,
            stays = selectedConnectionId != null && selectedConnectionId in shell.aliasConnectionIds,
            threads =
                shell.threads
                    .withSubagentRequests()
                    .filter {
                        !it.archived &&
                            threadIsListed(it) &&
                            it.id !in hidden &&
                            !threadSnoozed(it, now)
                    }
                    .map { thread ->
                        WatchedThread(
                            id = thread.id,
                            title = thread.title,
                            project = projects[thread.projectId].orEmpty(),
                            path =
                                shell.environmentId?.let {
                                    "/threads/${encode(it)}/${encode(thread.id)}"
                                },
                            working = thread.isWorking(),
                            attention =
                                if (thread.needsAttention)
                                    "${thread.pendingRequestKind}:" +
                                        (thread.pendingRequestAt ?: thread.latestRunId)
                                else null,
                            attentionLabel =
                                if (thread.needsAttention) thread.activityLabel() else "",
                            asksQuestion = thread.pendingRequestKind == "user_input",
                            failed = thread.failed,
                            stopping = thread.latestRunStopRequested,
                            run = thread.latestRunId ?: thread.activeRunId,
                            completedAt = thread.latestRunCompletedAt,
                            preview = thread.preview,
                        )
                    },
        )
    }
