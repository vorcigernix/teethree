package com.example.teethree.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.AlarmOn
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Snooze
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.teethree.data.ConnectionStatus
import com.example.teethree.data.T3Repository
import com.example.teethree.data.T3Thread
import com.example.teethree.data.ThreadStatusTools
import com.example.teethree.data.activityLabel
import com.example.teethree.data.array
import com.example.teethree.data.bool
import com.example.teethree.data.failed
import com.example.teethree.data.hiddenThreadIds
import com.example.teethree.data.isWorking
import com.example.teethree.data.long
import com.example.teethree.data.nullableString
import com.example.teethree.data.obj
import com.example.teethree.data.parsedInstant
import com.example.teethree.data.providerManagedChild
import com.example.teethree.data.snoozeWakeLabel
import com.example.teethree.data.string
import com.example.teethree.data.subagentStopTarget
import com.example.teethree.data.threadCanSnooze
import com.example.teethree.data.threadSnoozeChoices
import com.example.teethree.data.threadSnoozed
import com.example.teethree.data.threadWakeUnseen
import com.example.teethree.data.watchesPullRequest
import com.example.teethree.data.withSubagentRequests
import com.example.teethree.ui.adaptive.AdaptiveAlertDialog as AlertDialog
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

/**
 * Status and agents, as a sheet over the conversation: how it stands, the quick moves (settle,
 * snooze, move to another machine), its family, history and Stop, then its goal, background work
 * and agents when it has them.
 */
@Composable
fun ThreadStatusPanel(
    repository: T3Repository,
    thread: T3Thread,
    onOpenThread: (String) -> Unit,
    open: Boolean,
    onDismiss: () -> Unit,
    /** Opens the conversation's history and checkpoints. */
    onHistory: (() -> Unit)? = null,
) {
    val state by repository.state.collectAsStateWithLifecycle()
    val tools = remember(repository) { ThreadStatusTools(repository) }
    val scope = rememberCoroutineScope()
    var busy by remember(thread.id) { mutableStateOf(false) }
    var error by remember(thread.id) { mutableStateOf<String?>(null) }
    var notice by remember(thread.id) { mutableStateOf<String?>(null) }
    var family by remember(thread.id) { mutableStateOf<List<T3Thread>?>(null) }
    var familyQuery by remember(thread.id) { mutableStateOf("") }
    var document by remember(thread.id) { mutableStateOf<Pair<String, String>?>(null) }
    var nativeWork by remember(thread.id) { mutableStateOf<JsonObject?>(null) }
    var stopping by remember(thread.id) { mutableStateOf<JsonObject?>(null) }
    var forcing by remember(thread.id) { mutableStateOf<T3Thread?>(null) }
    var snoozing by remember(thread.id) { mutableStateOf(false) }
    var moving by remember(thread.id) { mutableStateOf(false) }
    var now by remember(thread.id) { mutableStateOf(Instant.now()) }
    val canRead =
        state.connectionStatus == ConnectionStatus.Connected && "orchestration:read" in state.scopes
    val canOperate =
        state.connectionStatus == ConnectionStatus.Connected &&
            "orchestration:operate" in state.scopes &&
            !busy
    val capabilities = state.serverConfig?.obj("environment")?.obj("capabilities")
    val agents =
        if (state.selectedThreadId == thread.id) state.subagents.filterIsInstance<JsonObject>()
        else emptyList()
    val tasks = thread.pendingBackgroundTasks.filterIsInstance<JsonObject>()
    // As the lists show it: a subagent of its that waits on you wakes it and is what it says.
    val shown = remember(state.threads, thread) {
        state.threads.withSubagentRequests().firstOrNull { it.id == thread.id } ?: thread
    }
    val snoozed = threadSnoozed(shown, now)
    // A watched pull request is not work: the desktop has nothing to stop there.
    val stoppable = thread.activeRunId != null || thread.runningSubagentCount > 0 ||
        tasks.any { !it.watchesPullRequest() }
    val woke = threadWakeUnseen(thread, now)
    val hidden = hiddenThreadIds(state.threads + family.orEmpty(), state.serverConfig)
    val goal = thread.goal
    val history = state.history?.takeIf { it.threadId == thread.id }
    // Moving to a linked machine: the environment offers links, no policy turns them off, and the
    // thread isn't already on its way (a failed move can be tried again).
    val canMove =
        capabilities?.bool("peerLinks") == true &&
            (state.serverConfig?.obj("managedPolicy")?.obj("limits")?.get("linkedEnvironments") as? JsonPrimitive)
                ?.booleanOrNull != false &&
            (thread.handoff == null || thread.handoff.state == "failed") &&
            !thread.archived && !providerManagedChild(thread)
    fun action(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        notice = null
        scope.launch {
            try {
                block()
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                error = failure.message ?: "The request failed."
            } finally {
                busy = false
            }
        }
    }
    fun openThread(id: String) {
        action {
            tools.openThread(id)
            onDismiss()
            onOpenThread(id)
        }
    }
    LaunchedEffect(thread.id, thread.snoozedUntil, thread.updatedAt) {
        now = Instant.now()
        parsedInstant(thread.snoozedUntil)?.let { until ->
            val remaining = Duration.between(now, until).toMillis()
            if (remaining > 0) {
                delay(remaining)
                now = Instant.now()
            }
        }
    }
    LaunchedEffect(open) { if (open) now = Instant.now() }
    if (open)
        KitSheet(onDismiss) {
            val activity = shown.activityLabel()
            val pill = statusPill(shown, snoozed)
            KitSheetTitle(
                "Status & agents",
                // The same words as the chat list and the conversation's header, unless the pill
                // already says them.
                subtitle =
                    listOfNotNull(
                        thread.title.ifBlank { null },
                        activity.takeIf { pill == null || !it.equals(pill.first, ignoreCase = true) },
                    ).joinToString(" · ").ifBlank { null },
                trailing = pill?.let { (label, tint) -> { StatusPill(label, tint) } },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickPill(
                    if (thread.settled) "Un-settle" else "Settle",
                    if (thread.settled) Icons.Outlined.Replay else Icons.Outlined.CheckCircle,
                    enabled = canOperate && !thread.archived,
                ) { action { tools.settle(thread) } }
                if (capabilities?.bool("threadSnooze") == true && !snoozed)
                    QuickPill("Snooze…", Icons.Outlined.Snooze, enabled = canOperate && threadCanSnooze(shown)) {
                        now = Instant.now()
                        snoozing = true
                    }
                if (canMove)
                    QuickPill("Move host", Icons.Outlined.SwapHoriz, enabled = canOperate) { moving = true }
            }
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (providerManagedChild(thread))
                    SheetNote(
                        "This agent is managed by its provider. Its transcript is read only; approvals and Stop remain available."
                    )
                if (busy) BusyLine("Updating…", style = kitText(12.5f))
                error?.let { Text(it, style = kitText(12.5f), color = MaterialTheme.colorScheme.error) }
                notice?.let { SheetNote(it) }
                val parent = thread.lineage.nullableString("parentThreadId")
                val forceStop = thread.latestRunStopRequested && capabilities?.bool("threadForceStop") == true
                val nativeDriver =
                    state.serverConfig
                        ?.array("providers")
                        ?.filterIsInstance<JsonObject>()
                        ?.firstOrNull { it.string("instanceId") == thread.modelSelection.instanceId }
                        ?.string("driver")
                val inspectNative = providerManagedChild(thread) && nativeDriver == "antigravity"
                KitCard {
                    // Rows in order; each knows whether another follows it.
                    val rows = buildList<@Composable (Boolean) -> Unit> {
                        if (snoozed)
                            add { divider ->
                                KitRow(
                                    "Snoozed",
                                    icon = Icons.Outlined.Snooze,
                                    subtitle = snoozeWakeLabel(thread.snoozedUntil, now),
                                    divider = divider,
                                    trailing = {
                                        SmallPill("Wake now", enabled = canOperate) { action { tools.wake(thread) } }
                                    },
                                )
                            }
                        else if (woke)
                            add { divider ->
                                KitRow(
                                    "Woke from snooze",
                                    icon = Icons.Outlined.AlarmOn,
                                    divider = divider,
                                    trailing = {
                                        SmallPill("Dismiss", enabled = canOperate) { action { tools.dismissWake(thread, now) } }
                                    },
                                )
                            }
                        if (parent != null)
                            add { divider ->
                                KitRow(
                                    "Open parent conversation",
                                    icon = Icons.Outlined.ArrowUpward,
                                    divider = divider,
                                    enabled = canRead && !busy && parent !in hidden,
                                    onClick = { openThread(parent) },
                                )
                            }
                        add { divider ->
                            KitRow(
                                if (family == null) "Load conversation family" else "Refresh conversation family",
                                icon = Icons.Outlined.AccountTree,
                                iconTint = accentInk(),
                                subtitle = "Inspect parent thread and subagent tree",
                                divider = divider,
                                enabled = canRead && !busy,
                                onClick = { action { family = tools.family(thread.id) } },
                            )
                        }
                        if (onHistory != null)
                            add { divider ->
                                KitRow(
                                    "History & checkpoints",
                                    icon = Icons.Outlined.History,
                                    subtitle =
                                        history?.let {
                                            "${counted(it.checkpoints.size, "saved turn")} · " +
                                                counted(it.queue.size, "queued message")
                                        } ?: "Saved turns, restore and fork",
                                    divider = divider,
                                    onClick = {
                                        onDismiss()
                                        onHistory()
                                    },
                                )
                            }
                        if (stoppable)
                            add { divider ->
                                KitRow(
                                    if (thread.activeRunId == null) "Stop background work" else "Stop active agent",
                                    icon = Icons.Outlined.StopCircle,
                                    iconTint = dangerInk(),
                                    titleColor = dangerInk(),
                                    subtitle =
                                        if (thread.activeRunId == null) "End the work it handed off"
                                        else "Interrupt this run and keep edits so far",
                                    divider = divider,
                                    enabled = canOperate,
                                    onClick = { action { tools.stop(thread) } },
                                )
                            }
                        if (forceStop)
                            add { divider ->
                                KitRow(
                                    "Force stop…",
                                    icon = Icons.Outlined.WarningAmber,
                                    iconTint = dangerInk(),
                                    titleColor = dangerInk(),
                                    subtitle = "Release a stuck agent process",
                                    divider = divider,
                                    enabled = canOperate,
                                    onClick = { forcing = thread },
                                )
                            }
                        if (inspectNative)
                            add { divider ->
                                KitRow(
                                    "Inspect provider child work",
                                    icon = Icons.Outlined.Code,
                                    divider = divider,
                                    enabled = canRead && !busy,
                                    onClick = { action { nativeWork = tools.nativeWork(thread.id) } },
                                )
                            }
                    }
                    rows.forEachIndexed { index, row -> row(index < rows.lastIndex) }
                }
                goal?.let { value ->
                    val title =
                        when (value.string("status")) {
                            "active" -> if (thread.activeRunId == null) "Goal set" else "Pursuing goal"
                            "paused" -> "Goal paused"
                            "blocked" -> "Goal blocked"
                            "usage_limited" -> "Goal hit a usage limit"
                            "budget_limited" -> "Goal reached its token budget"
                            "complete" -> "Goal complete"
                            else -> "Goal"
                        }
                    Section(title) {
                        KitCard {
                            Column(
                                Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                SelectionContainer {
                                    Text(
                                        value.string("objective"),
                                        style = kitText(14f).copy(lineHeight = 1.4.em),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                val usage =
                                    listOfNotNull(
                                        value.long("tokensUsed").takeIf { it > 0 }?.let { used ->
                                            value.nullableString("tokenBudget")?.let { "$used / $it tokens" } ?: "$used tokens"
                                        },
                                        value.long("timeUsedSeconds").takeIf { it >= 60 }?.let { "${it / 60} minutes" },
                                        value.long("checks").takeIf { it > 0 }?.let { "$it checks" },
                                    )
                                if (usage.isNotEmpty())
                                    Text(
                                        usage.joinToString(" · "),
                                        style = kitText(12f, mono = true),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                            }
                        }
                    }
                }
                if (tasks.isNotEmpty())
                    Section("Background work") {
                        KitCard {
                            tasks.forEachIndexed { index, task ->
                                val child = task.nullableString("childThreadId")?.takeIf { it !in hidden }
                                KitRow(
                                    task.nullableString("description") ?: task.string("taskId"),
                                    icon = Icons.Outlined.WorkOutline,
                                    subtitle =
                                        task.string("kind").replace('_', ' ').replaceFirstChar(Char::uppercase) +
                                            if (task.bool("awaited")) " · waiting" else "",
                                    divider = index < tasks.lastIndex,
                                    enabled = child == null || (canRead && !busy),
                                    onClick = child?.let { id -> { openThread(id) } },
                                )
                            }
                        }
                    }
                if (agents.isNotEmpty())
                    Section("Agents and workflows") {
                        KitCard {
                            agents.forEachIndexed { index, agent ->
                                AgentStatusDetails(
                                    agent,
                                    canRead && !busy,
                                    canOperate,
                                    divider = index < agents.lastIndex,
                                    onOpenThread = ::openThread,
                                    onStop = { stopping = agent },
                                    onReadScript = { path ->
                                        action {
                                            val script = tools.workflowScript(thread.id, path)
                                            document =
                                                script.string("scriptPath") to
                                                    (script.string("contents") +
                                                        if (script.bool("truncated")) "\n[The server truncated this file.]" else "")
                                        }
                                    },
                                )
                            }
                        }
                    }
                nativeWork?.let { work ->
                    Section("Provider child work") {
                        work.array("children").filterIsInstance<JsonObject>().forEach { child ->
                            KitCard {
                                Column(
                                    Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(child.string("role"), style = kitText(14f, FontWeight.SemiBold))
                                    SelectionContainer { Text(child.string("prompt"), style = kitText(13f)) }
                                    child.array("steps").filterIsInstance<JsonObject>().forEach { step ->
                                        SelectionContainer {
                                            Text(
                                                "${step.string("type")} · ${step.nullableString("status").orEmpty()}\n${step.nullableString("text").orEmpty()}" +
                                                    step.array("toolCalls").filterIsInstance<JsonObject>()
                                                        .joinToString("\n", prefix = "\n") { "${it.string("name")}: ${it.string("input")}" },
                                                style = kitText(12f, mono = true),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    if (child.bool("truncated")) SheetNote("Earlier steps were omitted by the provider.")
                                    if (child["steps"] !is kotlinx.serialization.json.JsonArray)
                                        SheetNote("This provider has no readable transcript for this child.")
                                }
                            }
                        }
                    }
                }
                family?.let { relatives ->
                    Section("Conversation family") {
                        KitTextField(
                            familyQuery,
                            { familyQuery = it },
                            "Find a family conversation",
                            icon = Icons.Outlined.Search,
                        )
                        val filtered = relatives.filter {
                            it.id !in hidden &&
                                (familyQuery.isBlank() ||
                                    it.title.contains(familyQuery, true) ||
                                    it.id.contains(familyQuery, true))
                        }
                        if (filtered.isEmpty()) SheetNote("No visible family conversations match.")
                        else
                            KitCard {
                                val listed = filtered.take(100)
                                listed.forEachIndexed { index, child ->
                                    KitRow(
                                        child.title.ifBlank { child.id },
                                        subtitle =
                                            "${child.lineage.nullableString("relationshipToParent") ?: "root"} · ${child.status}",
                                        divider = index < listed.lastIndex,
                                        enabled = canRead && !busy && child.id != thread.id,
                                        onClick = { openThread(child.id) },
                                    )
                                }
                            }
                        if (filtered.size > 100)
                            SheetNote("Showing 100 matches. Narrow the search to find another conversation.")
                    }
                }
            }
            KitButton(
                "Done",
                onDismiss,
                Modifier.fillMaxWidth(),
                height = 48.dp,
                textSize = 15f,
            )
        }
    stopping?.let { agent ->
        AlertDialog(
            onDismissRequest = { stopping = null },
            title = {
                Text(if (agent["workflow"] is JsonObject) "Stop workflow?" else "Stop agent?")
            },
            text = {
                Text(
                    if (agent["workflow"] is JsonObject)
                        "Every running agent in this workflow stops."
                    else "Stop this agent's current work?"
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        stopping = null
                        action { tools.stopAgent(agent) }
                    },
                    enabled = canOperate,
                ) {
                    Text("Stop")
                }
            },
            dismissButton = { TextButton(onClick = { stopping = null }) { Text("Cancel") } },
        )
    }
    forcing?.let { captured ->
        AlertDialog(
            onDismissRequest = { forcing = null },
            title = { Text("Force stop this turn?") },
            text = {
                Text(
                    "The environment will release or kill the stuck agent process. A process shared with other conversations may stay running."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        forcing = null
                        action {
                            val result = tools.forceStop(captured)
                            notice =
                                when (result.string("outcome")) {
                                    "shared" ->
                                        "Turn stopped. The process remains shared with ${result.array("sharedWithThreadIds").size} other conversations."
                                    "releasing" -> "Turn stopped. The agent is still shutting down."
                                    else -> "Turn stopped."
                                }
                        }
                    },
                    enabled = canOperate,
                ) {
                    Text("Force stop")
                }
            },
            dismissButton = { TextButton(onClick = { forcing = null }) { Text("Cancel") } },
        )
    }
    if (snoozing)
        KitSheet({ snoozing = false }) {
            KitSheetTitle("Snooze conversation", subtitle = "It leaves your lists until then, and wakes on its own.")
            val choices = threadSnoozeChoices(state.serverConfig, now)
            KitCard(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                choices.forEachIndexed { index, choice ->
                    KitRow(
                        choice.label,
                        icon = Icons.Outlined.Snooze,
                        divider = index < choices.lastIndex,
                        enabled = canOperate,
                        chevron = false,
                        onClick = {
                            snoozing = false
                            action { tools.snooze(thread, choice.until) }
                        },
                    )
                }
            }
            KitButton("Cancel", { snoozing = false }, Modifier.fillMaxWidth(), height = 48.dp)
        }
    if (moving)
        MoveThreadSheet(
            loadOptions = { repository.handoffOptions(thread.id) },
            onMove = { option, project -> repository.moveThread(thread.id, option.environmentId, project) },
            onDismiss = { moving = false },
        )
    document?.let { content ->
        AlertDialog(
            onDismissRequest = { document = null },
            title = { Text(content.first.substringAfterLast('/')) },
            text = {
                SelectionContainer {
                    Text(
                        content.second,
                        Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                        fontFamily = T3MonoFontFamily,
                    )
                }
            },
            confirmButton = { TextButton(onClick = { document = null }) { Text("Close") } },
        )
    }
}

private fun counted(count: Int, noun: String) = if (count == 1) "1 $noun" else "$count ${noun}s"

/** How the conversation stands, as a pill beside the title; nothing when it is simply idle. */
@Composable
private fun statusPill(thread: T3Thread, snoozed: Boolean): Pair<String, Color>? =
    when {
        thread.needsAttention || thread.childAsks -> "Needs you" to dangerInk()
        thread.latestRunStopRequested && thread.isWorking() -> "Stopping" to runningInk()
        thread.isWorking() -> "Running" to runningInk()
        thread.failed -> "Failed" to dangerInk()
        snoozed -> "Snoozed" to MaterialTheme.colorScheme.outline
        thread.settled -> "Settled" to T3Colors.success
        else -> null
    }

@Composable
private fun StatusPill(label: String, tint: Color) {
    // Running's violet reads lighter on the dark framework, as in the design.
    val ink = if (tint == runningInk() && darkFramework()) Color(0xFFC4B9FF) else tint
    KitStatusPill(label, tint, ink = ink, edge = true)
}

/** One of the sheet's quick moves: an equal share of the row, icon and word. */
@Composable
private fun RowScope.QuickPill(label: String, icon: ImageVector, enabled: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.weight(1f)
            .height(42.dp)
            .clip(shape)
            .background(colors.surfaceContainerHigh)
            .border(1.dp, kitLine(), shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .alpha(if (enabled) 1f else DisabledAlpha)
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(17.dp), tint = colors.onSurface)
        Text(
            label,
            style = kitText(13f, FontWeight.Medium),
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A small action inside a row or a card, such as Wake now. */
@Composable
private fun SmallPill(label: String, enabled: Boolean = true, tint: Color? = null, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Text(
        label,
        Modifier.clip(RoundedCornerShape(12.dp))
            .background(colors.onSurface.copy(alpha = .08f))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .alpha(if (enabled) 1f else DisabledAlpha)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        style = kitText(12f, FontWeight.SemiBold),
        color = tint ?: colors.onSurface,
        maxLines = 1,
    )
}

@Composable
private fun SheetNote(text: String) {
    Text(text, style = kitText(12.5f).copy(lineHeight = 1.4.em), color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Section(label: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        KitSectionLabel(label)
        content()
    }
}

@Composable
private fun AgentStatusDetails(
    agent: JsonObject,
    canRead: Boolean,
    canOperate: Boolean,
    divider: Boolean,
    onOpenThread: (String) -> Unit,
    onStop: () -> Unit,
    onReadScript: (String) -> Unit,
) {
    var detail by remember(agent.string("id")) { mutableStateOf(false) }
    val workflow = agent["workflow"] as? JsonObject
    val colors = MaterialTheme.colorScheme
    val line = kitLine()
    Column(
        Modifier.fillMaxWidth()
            .then(
                if (divider)
                    Modifier.drawHairline(line)
                else Modifier
            )
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            workflow?.nullableString("name")
                ?: agent.nullableString("title")?.takeIf(String::isNotBlank)
                ?: agent.string("prompt").take(160).ifBlank { "Subagent" },
            style = kitText(15f, FontWeight.Medium),
            color = colors.onSurface,
        )
        Text(
            listOfNotNull(
                agent.string("status").replaceFirstChar(Char::uppercase).ifBlank { null },
                agent.nullableString("progress"),
            ).joinToString(" · "),
            style = kitText(12.5f),
            color = colors.onSurfaceVariant,
        )
        agent["remoteChild"]?.let {
            SheetNote("Runs on ${agent.obj("remoteChild").string("label")}. Open that environment to view its conversation.")
        }
        FlowRow(
            Modifier.padding(top = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            agent.nullableString("childThreadId")?.let { id ->
                SmallPill("Open conversation", enabled = canRead) { onOpenThread(id) }
            }
            if (subagentStopTarget(agent) != null)
                SmallPill(if (workflow != null) "Stop workflow" else "Stop agent", enabled = canOperate, tint = dangerInk(), onClick = onStop)
            SmallPill(if (detail) "Hide details" else "Details") { detail = !detail }
        }
        if (detail) {
            SelectionContainer { Text(agent.string("prompt"), style = kitText(12.5f), color = colors.onSurfaceVariant) }
            agent.nullableString("result")?.let {
                SelectionContainer { Text(it, style = kitText(12.5f), color = colors.onSurfaceVariant) }
            }
            workflow?.let { value ->
                val phases =
                    value.array("phases").filterIsInstance<JsonObject>().associate {
                        it.long("index") to it.string("title")
                    }
                value
                    .array("agents")
                    .filterIsInstance<JsonObject>()
                    .sortedWith(
                        compareBy<JsonObject> { it.long("phaseIndex", Long.MAX_VALUE) }.thenBy { it.long("index") }
                    )
                    .forEach { member ->
                        Text(
                            "${phases[member.long("phaseIndex", -1)]?.let { "$it · " }.orEmpty()}${member.string("label")} · ${member.string("state")}",
                            style = kitText(12.5f, FontWeight.Medium),
                            color = colors.onSurface,
                        )
                        member.nullableString("model")?.let {
                            Text(it, style = kitText(11.5f, mono = true), color = colors.outline)
                        }
                        member.nullableString("childThreadId")?.let { id ->
                            SmallPill("Open ${member.string("label")}", enabled = canRead) { onOpenThread(id) }
                        }
                        member.nullableString("prompt")?.let {
                            SelectionContainer { Text(it, style = kitText(12f), color = colors.onSurfaceVariant) }
                        }
                        member.nullableString("result")?.let {
                            SelectionContainer { Text(it, style = kitText(12f), color = colors.onSurfaceVariant) }
                        }
                    }
                val metrics =
                    listOfNotNull(
                        value.long("totalTokens").takeIf { it > 0 }?.let { "$it tokens" },
                        value.long("toolCalls").takeIf { it > 0 }?.let { "$it tool calls" },
                    )
                if (metrics.isNotEmpty())
                    Text(metrics.joinToString(" · "), style = kitText(12f, mono = true), color = colors.onSurfaceVariant)
                value.obj("runHandles").nullableString("scriptPath")?.let { path ->
                    SmallPill("Read workflow script", enabled = canRead) { onReadScript(path) }
                }
            }
        }
    }
}

/** The hairline under a block inside a card, as [KitRow] draws its own. */
private fun Modifier.drawHairline(color: Color): Modifier =
    drawBehind {
        drawLine(
            color,
            androidx.compose.ui.geometry.Offset(0f, size.height - .5f),
            androidx.compose.ui.geometry.Offset(size.width, size.height - .5f),
            1.dp.toPx(),
        )
    }
