package com.example.teethree.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.teethree.data.activeSubagent
import com.example.teethree.data.nullableString
import com.example.teethree.data.parsedInstant
import com.example.teethree.data.string
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonObject

/*
 * Subagents: the work an agent hands off. While they run the agent's own run can be parked or
 * over, so without them on screen the task looks finished when it is busiest. The composer sheet
 * lists them under the live step: who is working, on what, for how long, and who is done.
 */

/** Idle: a subagent that finished its turn and can be picked up again. It holds nothing open. */
enum class SubagentState { Active, Done, Idle, Failed, Stopped }

@Immutable
data class SubagentInfo(
    val id: String,
    val title: String,
    /** What it is doing now, or how it ended. */
    val detail: String?,
    val state: SubagentState,
    val startedAt: String?,
    /** Its own conversation, when it has one to open. */
    val childThreadId: String?,
)

/**
 * The subagent and workflow records of a conversation as the tray shows them: the ones working
 * first, then how the rest of the run on screen ended. What earlier runs handed off is history,
 * and the list keeps a workflow from any run. [currentRunId] is the run on screen; without it,
 * the run of the newest record.
 */
internal fun subagentInfos(agents: List<JsonObject>, currentRunId: String? = null): List<SubagentInfo> {
    val run =
        currentRunId
            ?: agents.maxByOrNull { it.nullableString("startedAt") ?: it.string("updatedAt") }?.nullableString("runId")
    return agents
        .filter { activeSubagent(it.string("status")) || it.nullableString("runId") == run }
        .map { agent ->
            val status = agent.string("status")
            val state =
                when {
                    activeSubagent(status) -> SubagentState.Active
                    status == "completed" -> SubagentState.Done
                    status == "idle" -> SubagentState.Idle
                    status == "failed" -> SubagentState.Failed
                    else -> SubagentState.Stopped
                }
            val workflow = agent["workflow"] as? JsonObject
            val progress = agent.nullableString("progress")?.let(::plainFirstLine)
            SubagentInfo(
                id = agent.string("id"),
                title =
                    workflow?.nullableString("name")?.takeIf(String::isNotBlank)
                        ?: agent.nullableString("title")?.let(::subagentTitle)?.takeIf(String::isNotBlank)
                        ?: plainFirstLine(agent.string("prompt"))?.take(60)
                        ?: "Subagent",
                detail =
                    when (state) {
                        SubagentState.Active ->
                            progress ?: if (status == "running") "Working" else status.replaceFirstChar(Char::uppercase)
                        SubagentState.Done, SubagentState.Idle -> agent.nullableString("result")?.let(::plainFirstLine)
                        SubagentState.Failed, SubagentState.Stopped -> progress
                    },
                state = state,
                startedAt = agent.nullableString("startedAt"),
                childThreadId = agent.nullableString("childThreadId"),
            )
        }
        // Stable within each group, so rows keep their places as others finish.
        .sortedBy { it.state != SubagentState.Active }
}

private val SubagentPrefix = Regex("^Subagent:\\s*", RegexOption.IGNORE_CASE)
private val SubagentPath = Regex("^/root/(?:[^/]+/)*([^/]+)/?$")

/** A subagent's title as the desktop shows it: no "Subagent:" label, a path down to its name. */
internal fun subagentTitle(title: String): String {
    val shown = title.replace(SubagentPrefix, "").trim()
    val name = SubagentPath.find(shown)?.groupValues?.get(1) ?: return shown
    return name.replace(Regex("[_\\s]+"), " ").trim()
        .split(' ').joinToString(" ") { it.replaceFirstChar(Char::uppercase) }
        .ifBlank { shown }
}

/** "42s", "3m", "1h 5m": how long something has been going. */
internal fun elapsedCompact(ms: Long): String {
    val seconds = (ms / 1000).coerceAtLeast(0)
    return when {
        seconds < 60 -> "${seconds}s"
        seconds < 3600 -> "${seconds / 60}m"
        else -> "${seconds / 3600}h" + (seconds % 3600 / 60).let { if (it == 0L) "" else " ${it}m" }
    }
}

/** "Subagents · 2 active · 1 done": the tray's own summary. */
internal fun subagentCounts(agents: List<SubagentInfo>): String {
    fun count(state: SubagentState, word: String) =
        agents.count { it.state == state }.takeIf { it > 0 }?.let { "$it $word" }
    return listOfNotNull(
            "Subagents",
            count(SubagentState.Active, "active"),
            count(SubagentState.Done, "done"),
            count(SubagentState.Failed, "failed"),
            count(SubagentState.Stopped, "stopped"),
            count(SubagentState.Idle, "idle"),
        )
        .joinToString(" · ")
}

private const val MaxSubagentRows = 4

/**
 * How many subagents the tray lists on a screen this tall: the conversation keeps most of a
 * short window, and all of what the keyboard leaves. The live step counts them either way.
 */
internal fun subagentRows(screenHeight: Dp, keyboardUp: Boolean): Int =
    when {
        keyboardUp || screenHeight < 560.dp -> 0
        screenHeight < 660.dp -> 1
        screenHeight < 760.dp -> 2
        screenHeight < 880.dp -> 3
        else -> MaxSubagentRows
    }

/**
 * The rows the tray shows out of [agents]. The one that waits on you is always among them: when
 * it would fall under "and N more" it takes the last row, and the others keep their places.
 */
internal fun shownSubagents(agents: List<SubagentInfo>, maxRows: Int, asking: String?): List<SubagentInfo> {
    val head = agents.take(maxRows)
    val waiting = asking?.let { id -> agents.firstOrNull { it.childThreadId == id } }
    return if (waiting == null || maxRows <= 0 || waiting in head) head else head.dropLast(1) + waiting
}

private val ActiveDots = listOf(Color(0xFF6FE3F0), Color(0xFFA88BFF))
private val TrayAccent = Color(0xC89FE9F5)
private val TrayDone = Color(0xFF6FD6A8)
private val TrayRose = Color(0xFFFF9DB8)

/**
 * The subagents of a running task, on the resin of the composer sheet. [onOpen] opens a
 * subagent's own conversation; rows without one are not tappable.
 */
@Composable
internal fun SubagentsTray(
    agents: List<SubagentInfo>,
    onOpen: ((String) -> Unit)?,
    modifier: Modifier = Modifier,
    maxRows: Int = MaxSubagentRows,
    /** The conversation of a subagent that has stopped to ask you something. */
    asking: String? = null,
) {
    val shape = RoundedCornerShape(22.dp)
    val active = agents.count { it.state == SubagentState.Active }
    // Elapsed times tick while anything is still going.
    val now by produceState(System.currentTimeMillis(), active > 0) {
        while (active > 0) {
            value = System.currentTimeMillis()
            delay(1_000)
        }
    }
    Column(
        modifier.fillMaxWidth()
            .clip(shape)
            .background(Color(0x8F08071A))
            .border(1.dp, Color(0x1CFFFFFF), shape)
            .testTag("subagents-tray")
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                subagentCounts(agents),
                Modifier.weight(1f),
                fontSize = 11.5.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = .62f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            // Several at once is the point of handing work off; say so.
            if (active > 1)
                Text("Parallel", fontSize = 11.sp, lineHeight = 14.sp, fontFamily = T3MonoFontFamily, color = TrayAccent, maxLines = 1)
        }
        shownSubagents(agents, maxRows, asking).forEachIndexed { index, agent ->
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x12FFFFFF)))
            SubagentRow(agent, ActiveDots[index % ActiveDots.size], now, onOpen, asking != null && agent.childThreadId == asking)
        }
        if (agents.size > maxRows) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x12FFFFFF)))
            Text(
                "and ${agents.size - maxRows} more",
                Modifier.padding(start = 28.dp, top = 8.dp, bottom = 2.dp),
                fontSize = 12.sp,
                lineHeight = 14.sp,
                color = Color.White.copy(alpha = .62f),
            )
        }
    }
}

@Composable
private fun SubagentRow(agent: SubagentInfo, dot: Color, now: Long, onOpen: ((String) -> Unit)?, asking: Boolean) {
    val done = agent.state != SubagentState.Active
    val open = agent.childThreadId?.let { id -> onOpen?.let { { it(id) } } }
    Row(
        Modifier.fillMaxWidth()
            .then(
                if (open != null) Modifier.clickable(onClickLabel = "Open ${agent.title}", role = Role.Button, onClick = open)
                else Modifier
            )
            // Tall enough to tap even when there is nothing to say under the title.
            .heightIn(min = 48.dp)
            .padding(horizontal = 2.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(16.dp), contentAlignment = Alignment.Center) {
            when {
                asking -> Box(Modifier.size(8.dp).background(TrayRose, CircleShape))
                agent.state == SubagentState.Active ->
                    Box(
                        Modifier.size(8.dp)
                            .dropShadow(CircleShape, Shadow(8.dp, dot.copy(alpha = .67f)))
                            .background(dot, CircleShape)
                    )
                // The words at the end of the row say how it ended; the marks only repeat them.
                agent.state == SubagentState.Done -> Icon(Icons.Outlined.CheckCircle, null, Modifier.size(14.dp), tint = TrayDone)
                agent.state == SubagentState.Idle -> Box(Modifier.size(8.dp).border(1.5.dp, Color.White.copy(alpha = .44f), CircleShape))
                else -> Icon(Icons.Outlined.ErrorOutline, null, Modifier.size(14.dp), tint = TrayRose)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                agent.title,
                fontSize = 13.5.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White.copy(alpha = if (done) .62f else 1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val detail = if (asking) "Waiting for your answer" else agent.detail
            if (!detail.isNullOrBlank())
                Text(
                    detail,
                    fontSize = 12.sp,
                    lineHeight = 14.sp,
                    color = Color.White.copy(alpha = if (done) .44f else .69f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
        }
        val quiet = Color.White.copy(alpha = .56f)
        when {
            asking -> RowMeta("Needs you", TrayRose)
            agent.state == SubagentState.Active ->
                parsedInstant(agent.startedAt)?.let { started ->
                    Text(
                        elapsedCompact(now - started.toEpochMilli()),
                        fontSize = 11.5.sp,
                        lineHeight = 14.sp,
                        fontFamily = T3MonoFontFamily,
                        color = quiet,
                        maxLines = 1,
                    )
                }
            agent.state == SubagentState.Done -> RowMeta("Done", TrayDone)
            agent.state == SubagentState.Idle -> RowMeta("Idle", quiet)
            agent.state == SubagentState.Failed -> RowMeta("Failed", TrayRose)
            else -> RowMeta("Stopped", TrayRose)
        }
    }
}

@Composable
private fun RowMeta(text: String, color: Color) =
    Text(text, fontSize = 11.5.sp, lineHeight = 14.sp, color = color, maxLines = 1)
