package com.example.teethree.ui

import com.example.teethree.data.ChangedFile
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Pending
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.teethree.data.TimelineItem

/*
 * What a turn of the conversation carries besides its messages: the agent's plan, shown under the
 * request that started the turn, and the files it changed, shown under its last reply. Both are
 * read out of ordinary timeline items (the to-do list the agent keeps, its file changes), so the
 * thread shows the outcome at a glance and the steps that led there stay folded away.
 */

internal enum class PlanState { Done, Current, Pending }

@Immutable internal data class PlanStep(val text: String, val state: PlanState)

/** Whether the plan's current step is happening right now, and on whose side. */
internal enum class PlanLive { None, Working, WaitingOnYou }

/** The steps of a `todo_list` item, whose text is one "status: step" line per step. */
internal fun planSteps(item: TimelineItem): List<PlanStep> =
    item.text.lineSequence()
        .mapNotNull { line ->
            val separator = line.indexOf(": ")
            val status = if (separator < 0) "" else line.substring(0, separator).trim().lowercase()
            val text = (if (separator < 0) line else line.substring(separator + 2)).trim()
            if (text.isEmpty()) null
            else
                PlanStep(
                    text,
                    when (status) {
                        "completed", "complete", "done", "success", "succeeded" -> PlanState.Done
                        "in_progress", "inprogress", "in-progress", "running", "started", "active" -> PlanState.Current
                        else -> PlanState.Pending
                    },
                )
        }
        .toList()

/** One file a turn touched. The line counts are null when the desktop has not said. */
@Immutable internal data class FileDelta(val path: String, val added: Int?, val removed: Int?)

/**
 * What a run changed. [count] can exceed [files] when the desktop lists only the first of many;
 * [added] and [removed] are null unless they are known for every file. [checkpointId] is the
 * checkpoint that says so, when there is one: its diff is exactly these changes.
 */
@Immutable
internal data class TurnChanges(
    val files: List<FileDelta>,
    val count: Int,
    val added: Int?,
    val removed: Int?,
    val checkpointId: String? = null,
)

/**
 * The files a turn changed. A finished turn has a checkpoint that says exactly which, with line
 * counts. Until then it is the edits that were applied: one still running, awaiting approval,
 * failed or declined changed nothing. The desktop never sends the diff itself, so there is
 * nothing to count from; an unknown count stays unknown rather than reading as zero.
 */
internal fun turnChanges(turn: List<TimelineItem>): TurnChanges? {
    val checkpoint = turn.lastOrNull { it.type == "checkpoint" && it.files.isNotEmpty() }
    if (checkpoint != null) {
        val files = checkpoint.files.map { FileDelta(it.path, it.additions, it.deletions) }
        val total = checkpoint.filesTotal
        return TurnChanges(
            files,
            total?.count ?: files.size,
            total?.additions ?: files.sumOf { it.added ?: 0 },
            total?.deletions ?: files.sumOf { it.removed ?: 0 },
            checkpoint.checkpointId,
        )
    }
    val byPath = linkedMapOf<String, FileDelta>()
    turn.forEach { item ->
        if (item.type != "file_change" || item.stepState() != StepState.Succeeded) return@forEach
        // One patch can touch several files. Failing that, the item's text leads with the file
        // name; its title is whatever the provider called the tool.
        val touched =
            item.files.ifEmpty {
                val path =
                    item.text.lineSequence().firstOrNull()?.trim()?.takeIf(String::isNotEmpty)
                        ?: item.title?.trim().orEmpty()
                if (path.isEmpty()) emptyList() else listOf(ChangedFile(path))
            }
        touched.forEach { known ->
            val before = byPath[known.path]
            byPath[known.path] =
                if (before == null) FileDelta(known.path, known.additions, known.deletions)
                else
                    FileDelta(
                        known.path,
                        before.added?.let { sum -> known.additions?.let { sum + it } },
                        before.removed?.let { sum -> known.deletions?.let { sum + it } },
                    )
        }
    }
    if (byPath.isEmpty()) return null
    val files = byPath.values.toList()
    val counted = files.all { it.added != null && it.removed != null }
    return TurnChanges(
        files,
        files.size,
        if (counted) files.sumOf { it.added ?: 0 } else null,
        if (counted) files.sumOf { it.removed ?: 0 } else null,
    )
}

/**
 * Where the plan and the changes of each turn are drawn.
 *
 * [plans] maps the id of the item a plan hangs under (the user message that opened the turn, or
 * the to-do item itself when the turn's opening is not loaded) to the turn's latest to-do list.
 * [changes] maps the id of the item a run's changes stand under to what that run changed: its
 * last reply, or where it ended when it never wrote one (its checkpoint, else its last step).
 * [lastPlanAnchor] is the anchor of the newest plan in the thread: only that one can be live.
 * [replies] holds each finished run's last reply: the answer you can copy or share.
 */
@Immutable
internal class TurnExtras(
    val plans: Map<String, TimelineItem>,
    val changes: Map<String, TurnChanges>,
    val lastPlanAnchor: String?,
    val replies: Set<String> = emptySet(),
)

/** A message you sent into a turn that was already running steers it; it does not open a new one. */
private fun TimelineItem.opensTurn() = type == "user" && !steer

/**
 * [running] says the agent's newest run is still going. Its changes and its reply are then left
 * out: they are a run's outcome, and until it ends its latest reply is an interim comment the
 * card would hop between.
 */
internal fun turnExtras(timeline: List<TimelineItem>, running: Boolean = false): TurnExtras {
    val plans = linkedMapOf<String, TimelineItem>()
    val changes = linkedMapOf<String, TurnChanges>()
    val replies = linkedSetOf<String>()
    var lastPlanAnchor: String? = null
    var start = 0
    while (start < timeline.size) {
        var end = start + 1
        while (end < timeline.size && !timeline[end].opensTurn()) end++
        val turn = timeline.subList(start, end)
        val opener = turn.first().takeIf { it.opensTurn() }
        val plan = turn.lastOrNull { it.type == "todo_list" }?.takeIf { planSteps(it).isNotEmpty() }
        if (plan != null) {
            // The agent keeps one plan going across replies and steering, so the newest plan in
            // the thread is the live one, whichever turn it was made in.
            val anchor = opener?.id ?: plan.id
            plans[anchor] = plan
            lastPlanAnchor = anchor
        }
        // A turn can hold several runs: one woken by finished background work opens with a
        // notice, not a message of yours. A run's checkpoint covers what changed since the run
        // before it, so each run's changes stand under that run's own reply.
        val runs = turn.groupBy { it.runId }.values.toList()
        runs.forEachIndexed { index, run ->
            val newest = end == timeline.size && index == runs.lastIndex
            // The desktop saves the checkpoint as it ends the run: a run that has one is over.
            val settled = !newest || !running || run.any { it.type == "checkpoint" }
            if (!settled) return@forEachIndexed
            run.lastOrNull { it.type == "assistant" }
                ?.takeIf { !it.streaming && it.text.isNotBlank() }
                ?.let { replies += it.id }
            val found = turnChanges(run) ?: return@forEachIndexed
            // Stopped or failed before the agent wrote anything: the card stands where it ended.
            val anchor =
                run.lastOrNull { it.type == "assistant" }
                    ?: run.lastOrNull { it.type == "checkpoint" }
                    ?: run.lastOrNull { it.type != "user" && it.type != "todo_list" }
            if (anchor != null) changes[anchor.id] = found
        }
        start = end
    }
    return TurnExtras(plans, changes, lastPlanAnchor, replies)
}

private val CardShape = RoundedCornerShape(20.dp)

@Composable
private fun Modifier.threadCard(): Modifier {
    val colors = MaterialTheme.colorScheme
    return widthIn(max = 840.dp)
        .fillMaxWidth()
        .clip(CardShape)
        .background(colors.surfaceContainer.copy(alpha = .88f))
        .border(1.dp, colors.outlineVariant, CardShape)
}

/** The agent's plan: what is done, what it is on now, what is still to come. */
@Composable
internal fun PlanCard(steps: List<PlanStep>, live: PlanLive, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val workingInk = workingInk()
    val waitingInk = attentionInk()
    val done = steps.count { it.state == PlanState.Done }
    Column(
        modifier.threadCard().testTag("plan-card").padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Plan", Modifier.weight(1f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text("$done of ${steps.size}", fontSize = 13.sp, color = colors.onSurfaceVariant)
        }
        steps.forEach { step ->
            val current = step.state == PlanState.Current
            // Only the newest plan's current step is happening now; in an older turn it is
            // simply where that turn stopped.
            val ink = when {
                !current -> colors.outline
                live == PlanLive.WaitingOnYou -> waitingInk
                live == PlanLive.Working -> workingInk
                else -> colors.onSurfaceVariant
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(
                    when (step.state) {
                        PlanState.Done -> Icons.Outlined.CheckCircle
                        PlanState.Current -> Icons.Outlined.Pending
                        PlanState.Pending -> Icons.Outlined.RadioButtonUnchecked
                    },
                    when (step.state) {
                        PlanState.Done -> "Done"
                        PlanState.Current -> "In progress"
                        PlanState.Pending -> "To do"
                    },
                    Modifier.size(18.dp),
                    tint = if (step.state == PlanState.Done) T3Colors.success else ink,
                )
                Text(
                    step.text,
                    Modifier.weight(1f),
                    fontSize = 14.sp,
                    fontWeight = if (current) FontWeight.Medium else FontWeight.Normal,
                    color = if (current) colors.onSurface else colors.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                if (current && live != PlanLive.None)
                    Text(
                        if (live == PlanLive.WaitingOnYou) "Waiting for you" else "Now",
                        fontSize = 12.sp,
                        color = ink,
                        maxLines = 1,
                    )
            }
        }
    }
}

/**
 * The files a run changed, with a way straight into their diff. [opening] says the diff has been
 * asked for and is on its way.
 */
@Composable
internal fun ChangesCard(
    changes: TurnChanges,
    onReview: (() -> Unit)?,
    modifier: Modifier = Modifier,
    opening: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier.threadCard().testTag("changes-card").padding(start = 16.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                if (changes.count == 1) "1 file changed" else "${changes.count} files changed",
                Modifier.weight(1f),
                fontSize = 14.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.SemiBold,
            )
            LineCounts(changes.added, changes.removed)
            if (onReview != null)
                Text(
                    if (opening) "Opening…" else "Review diff",
                    Modifier.clip(RoundedCornerShape(16.dp))
                        .background(colors.surfaceContainerHigh)
                        .clickable(enabled = !opening, role = Role.Button, onClick = onReview)
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    fontSize = 13.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (opening) colors.onSurfaceVariant else Color.Unspecified,
                )
        }
        // A long turn can touch many files; the diff has them all.
        val listed = changes.files.take(MaxListedFiles)
        listed.forEach { file ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Outlined.Description, null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
                Text(
                    file.path,
                    Modifier.weight(1f),
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontFamily = T3MonoFontFamily,
                    color = colors.onSurface.copy(alpha = .82f),
                    maxLines = 1,
                    overflow = TextOverflow.StartEllipsis,
                )
                LineCounts(file.added, file.removed)
            }
        }
        if (changes.count > listed.size)
            Text("and ${changes.count - listed.size} more", fontSize = 13.sp, lineHeight = 18.sp, color = colors.onSurfaceVariant)
    }
}

private const val MaxListedFiles = 6

/** Lines added and removed. Draws nothing for a count the desktop has not given. */
@Composable
private fun LineCounts(added: Int?, removed: Int?) {
    if (added == null && removed == null) return
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (added != null && (added > 0 || (removed ?: 0) == 0))
            Text("+$added", fontSize = 13.sp, lineHeight = 18.sp, fontFamily = T3MonoFontFamily, color = T3Colors.success, maxLines = 1)
        if (removed != null && removed > 0)
            Text("\u2212$removed", fontSize = 13.sp, lineHeight = 18.sp, fontFamily = T3MonoFontFamily, color = MaterialTheme.colorScheme.error, maxLines = 1)
    }
}
