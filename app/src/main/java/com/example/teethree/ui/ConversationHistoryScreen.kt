package com.example.teethree.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Difference
import androidx.compose.material.icons.outlined.ForkRight
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.teethree.data.CheckpointFile
import com.example.teethree.data.ConnectionStatus
import com.example.teethree.data.ConversationCheckpoint
import com.example.teethree.data.ConversationHistory
import com.example.teethree.data.ConversationRun
import com.example.teethree.data.ConversationTools
import com.example.teethree.data.QueuedMessage
import com.example.teethree.data.T3Repository
import com.example.teethree.data.T3Thread
import com.example.teethree.ui.adaptive.AdaptiveAlertDialog as AlertDialog
import com.example.teethree.ui.adaptive.AdaptiveDialog as Dialog
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private data class HistoryPageState(
    val history: ConversationHistory?,
    val connected: Boolean,
    val canOperate: Boolean,
    val canRestore: Boolean,
    val loading: Boolean,
    val hasOlder: Boolean,
    val loadingOlder: Boolean,
    val error: String?,
)

private sealed interface HistoryConfirmation {
    data class Restore(val checkpoint: ConversationCheckpoint) : HistoryConfirmation

    data class Fork(val checkpoint: ConversationCheckpoint?) : HistoryConfirmation

    data class Cancel(val queued: QueuedMessage) : HistoryConfirmation

    data class Steer(val queued: QueuedMessage) : HistoryConfirmation
}

/**
 * When a checkpoint was saved, on this phone's clock: the time alone today, with the date on
 * other days, and the year once it isn't this one. Null when the environment's time can't be
 * read, rather than showing it raw.
 */
internal fun checkpointTime(
    capturedAt: String,
    now: ZonedDateTime = ZonedDateTime.now(),
    locale: Locale = Locale.getDefault(),
): String? {
    if (capturedAt.isBlank()) return null
    val instant =
        runCatching { Instant.parse(capturedAt) }.getOrNull()
            ?: runCatching { OffsetDateTime.parse(capturedAt).toInstant() }.getOrNull()
            ?: return null
    val local = instant.atZone(now.zone)
    val pattern =
        when {
            local.toLocalDate() == now.toLocalDate() -> "HH:mm"
            local.year == now.year -> "MMM d, HH:mm"
            else -> "MMM d yyyy, HH:mm"
        }
    return DateTimeFormatter.ofPattern(pattern, locale).format(local)
}

private fun filesChanged(count: Long) =
    if (count == 1L) "1 file changed" else "$count files changed"

@Composable
fun ConversationHistoryScreen(
    repository: T3Repository,
    thread: T3Thread,
    onBack: () -> Unit,
    onForked: (String) -> Unit,
) {
    val pageFlow =
        remember(repository, thread.id, thread.modelSelection.instanceId) {
            repository.state
                .map { state ->
                    val connected = state.connectionStatus == ConnectionStatus.Connected
                    HistoryPageState(
                        state.history?.takeIf { it.threadId == thread.id },
                        connected,
                        connected && "orchestration:operate" in state.scopes,
                        state.providers
                            .firstOrNull { it.instanceId == thread.modelSelection.instanceId }
                            ?.supportsConversationRollback == true,
                        state.threadLoading,
                        state.hasOlderMessages,
                        state.historyLoading,
                        state.error,
                    )
                }
                .distinctUntilChanged()
        }
    val page by
        pageFlow.collectAsStateWithLifecycle(
            initialValue = HistoryPageState(null, false, false, false, true, false, false, null)
        )
    val tools = remember(repository) { ConversationTools(repository) }
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var confirmation by remember { mutableStateOf<HistoryConfirmation?>(null) }
    var editing by remember { mutableStateOf<QueuedMessage?>(null) }
    var diff by remember { mutableStateOf<String?>(null) }
    val canWrite = page.canOperate && !busy && !thread.archived
    fun perform(write: Boolean = true, operation: suspend () -> Unit) {
        if (busy || !page.connected || (write && !canWrite)) return
        busy = true
        error = null
        notice = null
        scope.launch {
            try {
                operation()
            } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                error = failure.message ?: "The operation could not be completed."
            } finally {
                busy = false
            }
        }
    }
    val queue = page.history?.queue.orEmpty()
    val checkpoints = page.history?.checkpoints.orEmpty()
    val runs = page.history?.runs.orEmpty()
    Scaffold(
        topBar = {
            KitTopBar(
                "History & queue",
                subtitle = thread.title,
                onBack = onBack,
                navigationDescription = "Back to conversation",
            )
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            // Sections stand 16 apart, as the design has them; cards within a section 10.
            LazyColumn(
                Modifier.widthIn(max = 720.dp).fillMaxSize(),
                contentPadding =
                    PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val failure = error ?: page.history?.restoreFailure ?: page.error
                if (!page.connected || busy || page.loading || failure != null || notice != null)
                    item {
                        Column(
                            Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                .semantics { liveRegion = LiveRegionMode.Polite },
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (!page.connected)
                                Text(
                                    "Connect to this environment to make changes.",
                                    style = kitText(12.5f),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            if (busy || page.loading) {
                                val words =
                                    if (page.loading) "Loading saved history…" else "Working…"
                                // Nothing loads while disconnected, so the ring would only pretend.
                                if (page.connected) BusyLine(words, style = kitText(12.5f))
                                else
                                    Text(
                                        words,
                                        style = kitText(12.5f),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                            }
                            failure?.let { Text(it, style = kitText(13f), color = dangerInk()) }
                            notice?.let {
                                Text(
                                    it,
                                    style = kitText(12.5f),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                item {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HistoryQuickAction(
                            "Review saved changes",
                            Icons.Outlined.Difference,
                            enabled = page.connected && !busy && page.history != null,
                        ) {
                            perform(write = false) { diff = tools.fullDiff(thread.id) }
                        }
                        HistoryQuickAction(
                            "Fork latest",
                            Icons.Outlined.ForkRight,
                            enabled = canWrite && page.history != null,
                        ) {
                            confirmation = HistoryConfirmation.Fork(null)
                        }
                    }
                }
                item {
                    QueueCard(
                        queue,
                        loading = page.loading,
                        canWrite = canWrite,
                        agentRunning = page.history?.activeRunId != null,
                        modifier = Modifier.padding(top = 6.dp),
                        onResume = {
                            perform {
                                tools.resumeQueue(thread.id)
                                notice = "Queue resumed."
                            }
                        },
                        onEdit = { editing = it },
                        onRemove = { confirmation = HistoryConfirmation.Cancel(it) },
                        onMoveUp = { index ->
                            val queued = queue[index]
                            val previous = queue.getOrNull(index - 1)
                            if (previous != null)
                                perform {
                                    tools.moveQueued(thread.id, queued.runId, previous.runId)
                                }
                        },
                        onSendNow = { queued ->
                            perform {
                                tools.startQueued(thread.id, queued.runId)
                                notice = "Message released to the agent."
                            }
                        },
                        onSteer = { confirmation = HistoryConfirmation.Steer(it) },
                    )
                }
                item {
                    Column(
                        Modifier.padding(top = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        KitSectionLabel(
                            "Checkpoints",
                            trailing = {
                                // Older checkpoints may still be on the environment, unloaded.
                                val kept = if (page.hasOlder) "loaded" else "saved"
                                if (checkpoints.isNotEmpty())
                                    Text(
                                        "${checkpoints.size} $kept",
                                        style = kitText(12f, FontWeight.Medium),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                            },
                        )
                        if (!page.canRestore)
                            Text(
                                "Conversation restore is not available for this provider.",
                                Modifier.padding(horizontal = 4.dp),
                                style = kitText(12f),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        if (checkpoints.isEmpty() && !page.loading)
                            Text(
                                "No checkpoints in the loaded history.",
                                Modifier.padding(horizontal = 4.dp),
                                style = kitText(13f),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                    }
                }
                itemsIndexed(
                    checkpoints,
                    key = { _, checkpoint -> "checkpoint:${checkpoint.id}" },
                ) { index, checkpoint ->
                    CheckpointCard(
                        checkpoint,
                        latest = index == 0,
                        canWrite = canWrite,
                        canRestore = canWrite && page.canRestore && checkpoint.canRequestRestore,
                        canRead = page.connected && !busy,
                        onRestore = { confirmation = HistoryConfirmation.Restore(checkpoint) },
                        onFork = { confirmation = HistoryConfirmation.Fork(checkpoint) },
                        onDiff = {
                            perform(write = false) {
                                diff = tools.turnDiff(thread.id, checkNotNull(checkpoint.turnCount))
                            }
                        },
                    )
                }
                if (page.hasOlder)
                    item {
                        if (page.loadingOlder)
                            BusyLine(
                                "Loading earlier history…",
                                Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
                                style = kitText(13f),
                            )
                        else
                            KitButton(
                                "Load earlier checkpoints and messages",
                                onClick = { perform(write = false) { repository.loadOlder() } },
                                modifier = Modifier.fillMaxWidth(),
                                height = 42.dp,
                                enabled = page.connected && !busy,
                            )
                    }
                if (runs.isNotEmpty()) {
                    item { KitSectionLabel("Loaded turns", Modifier.padding(top = 6.dp)) }
                    item { LoadedTurnsCard(runs.asReversed()) }
                }
            }
        }
    }
    when (val pending = confirmation) {
        is HistoryConfirmation.Restore ->
            RestoreCheckpointDialog(
                onDismiss = { confirmation = null },
                onConfirm = { files ->
                    confirmation = null
                    perform {
                        tools.restore(thread.id, pending.checkpoint.id, files)
                        notice = "Restore requested. The conversation will update when it finishes."
                    }
                },
            )
        is HistoryConfirmation.Fork ->
            ConfirmHistoryAction(
                "Fork conversation?",
                if (pending.checkpoint == null)
                    "Create a new conversation from the latest stable point?"
                else "Create a new conversation from this checkpoint?",
                "Create fork",
                { confirmation = null },
            ) {
                confirmation = null
                perform { onForked(tools.fork(thread.id, pending.checkpoint?.id)) }
            }
        is HistoryConfirmation.Cancel ->
            ConfirmHistoryAction(
                "Remove queued message?",
                "This message will not be sent to the agent.",
                "Remove",
                { confirmation = null },
            ) {
                confirmation = null
                perform { tools.cancelQueued(thread.id, pending.queued.runId) }
            }
        is HistoryConfirmation.Steer ->
            ConfirmHistoryAction(
                "Steer the running agent?",
                "Send this queued message now. This may redirect or restart the current turn.",
                "Send now",
                { confirmation = null },
            ) {
                confirmation = null
                perform { tools.steerQueued(thread.id, pending.queued.runId) }
            }
        null -> Unit
    }
    editing?.let { queued ->
        EditQueuedMessageDialog(queued, onDismiss = { editing = null }) { text ->
            editing = null
            perform { tools.editQueued(thread.id, queued.runId, text) }
        }
    }
    diff?.let { patch -> SavedDiffDialog(patch, onDismiss = { diff = null }) }
}

/** A quiet pill with a cyan mark, for the screen's actions that cover the whole conversation. */
@Composable
private fun HistoryQuickAction(
    label: String,
    icon: ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.height(34.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, kitLine(), shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .alpha(if (enabled) 1f else DisabledAlpha)
            .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(16.dp), tint = accentInk())
        Text(
            label,
            style = kitText(13f, FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
    }
}

/** A hairline across a card, between its rows. */
@Composable
private fun HistoryHairline() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(kitLine()))
}

/**
 * The queue: one strip saying how many messages wait, which opens into the messages themselves
 * and what can be done with each.
 */
@Composable
private fun QueueCard(
    queue: List<QueuedMessage>,
    loading: Boolean,
    canWrite: Boolean,
    agentRunning: Boolean,
    modifier: Modifier = Modifier,
    onResume: () -> Unit,
    onEdit: (QueuedMessage) -> Unit,
    onRemove: (QueuedMessage) -> Unit,
    onMoveUp: (Int) -> Unit,
    onSendNow: (QueuedMessage) -> Unit,
    onSteer: (QueuedMessage) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    KitCard(modifier, shape = RoundedCornerShape(18.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Schedule, null, Modifier.size(17.dp), tint = colors.outline)
            Text(
                "Queued messages",
                Modifier.weight(1f),
                style = kitText(13.5f, FontWeight.Medium),
                color = colors.onSurface,
            )
            when {
                queue.isEmpty() && !loading ->
                    Text("None", style = kitText(12.5f), color = colors.outline)
                queue.isNotEmpty() ->
                    Text(
                        if (queue.size == 1) "1 message" else "${queue.size} messages",
                        style = kitText(12.5f),
                        color = colors.outline,
                    )
            }
        }
        if (queue.any { it.held }) {
            HistoryHairline()
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "The queue is paused.",
                    Modifier.weight(1f),
                    style = kitText(12.5f),
                    color = colors.onSurfaceVariant,
                )
                KitButton(
                    "Resume queue",
                    onClick = onResume,
                    height = 34.dp,
                    textSize = 12.5f,
                    enabled = canWrite,
                )
            }
        }
        queue.forEachIndexed { index, queued ->
            HistoryHairline()
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "${index + 1} · ${if (queued.held) "Paused" else "Queued"}",
                    style = kitText(11.5f, FontWeight.SemiBold, mono = true),
                    color = if (queued.held) colors.onSurfaceVariant else accentInk(),
                )
                Text(
                    queued.text.ifBlank {
                        if (queued.attachmentCount > 0) "${queued.attachmentCount} attachments"
                        else "Automatic message"
                    },
                    style = kitText(13.5f),
                    color = colors.onSurface,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis,
                )
                if (queued.attachmentCount > 0 && queued.text.isNotBlank())
                    Text(
                        "${queued.attachmentCount} attachments",
                        style = kitText(12f),
                        color = colors.onSurfaceVariant,
                    )
                if (queued.editable)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (!agentRunning)
                            KitButton(
                                "Send now",
                                onClick = { onSendNow(queued) },
                                style = KitButtonStyle.Primary,
                                height = 34.dp,
                                textSize = 12.5f,
                                enabled = canWrite,
                            )
                        else
                            KitButton(
                                "Steer running agent",
                                onClick = { onSteer(queued) },
                                height = 34.dp,
                                textSize = 12.5f,
                                enabled = canWrite,
                            )
                        KitButton(
                            "Edit",
                            onClick = { onEdit(queued) },
                            height = 34.dp,
                            textSize = 12.5f,
                            enabled = canWrite,
                        )
                        KitButton(
                            "Move up",
                            onClick = { onMoveUp(index) },
                            height = 34.dp,
                            textSize = 12.5f,
                            enabled =
                                canWrite &&
                                    index > 0 &&
                                    queue.getOrNull(index - 1)?.editable == true,
                        )
                        KitButton(
                            "Remove",
                            onClick = { onRemove(queued) },
                            height = 34.dp,
                            textSize = 12.5f,
                            enabled = canWrite,
                        )
                    }
                else
                    Text(
                        "This automatic message is managed by the agent.",
                        style = kitText(12f),
                        color = colors.onSurfaceVariant,
                    )
            }
        }
    }
}

/**
 * A saved checkpoint. The newest one leads: its turn in green, its files open, and reviewing its
 * diff as the main action.
 */
@Composable
private fun CheckpointCard(
    checkpoint: ConversationCheckpoint,
    latest: Boolean,
    canWrite: Boolean,
    canRestore: Boolean,
    canRead: Boolean,
    onRestore: () -> Unit,
    onFork: () -> Unit,
    onDiff: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var expanded by remember(checkpoint.id) { mutableStateOf(false) }
    val time = remember(checkpoint.capturedAt) { checkpointTime(checkpoint.capturedAt) }
    KitCard {
        Column(
            Modifier.padding(horizontal = 16.dp, vertical = 15.dp),
            verticalArrangement = Arrangement.spacedBy(if (latest) 12.dp else 10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val tint = if (latest) T3Colors.success else colors.onSurfaceVariant
                Text(
                    checkpoint.turnCount?.let { "Turn $it" } ?: "Saved",
                    Modifier.clip(RoundedCornerShape(10.dp))
                        .background(
                            if (latest) T3Colors.success.copy(alpha = .11f)
                            else colors.surfaceContainerHigh
                        )
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    style = kitText(11.5f, FontWeight.SemiBold, mono = true),
                    color = tint,
                )
                Spacer(Modifier.width(8.dp))
                val status = checkpoint.status ?: "availability checked when restoring"
                Text(
                    "${filesChanged(checkpoint.fileCount)} · $status",
                    Modifier.weight(1f),
                    style = kitText(13f, if (latest) FontWeight.Medium else FontWeight.Normal),
                    color = if (latest) colors.onSurface else colors.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (time != null) {
                    Spacer(Modifier.width(8.dp))
                    Text(time, style = kitText(11.5f, mono = true), color = colors.outline)
                }
            }
            if (checkpoint.files.isNotEmpty())
                CheckpointFiles(checkpoint, expanded) { expanded = !expanded }
            val canDiff = checkpoint.turnCount != null && checkpoint.turnCount > 0
            val height = if (latest) 36.dp else 34.dp
            val textSize = if (latest) 13f else 12.5f
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (canDiff)
                    KitButton(
                        "Review diff",
                        onClick = onDiff,
                        modifier = if (latest) Modifier.weight(1f) else Modifier,
                        style = if (latest) KitButtonStyle.Primary else KitButtonStyle.Secondary,
                        height = height,
                        textSize = textSize,
                        enabled = canRead,
                    )
                KitButton(
                    "Fork",
                    onClick = onFork,
                    height = height,
                    textSize = textSize,
                    enabled = canWrite && checkpoint.canRequestRestore,
                )
                KitButton(
                    "Restore",
                    onClick = onRestore,
                    height = height,
                    textSize = textSize,
                    enabled = canRestore,
                )
            }
        }
    }
}

/** The files a checkpoint saved, in a well inside its card: four at first, the rest on asking. */
@Composable
private fun CheckpointFiles(
    checkpoint: ConversationCheckpoint,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier.fillMaxWidth()
            .clip(shape)
            .background(colors.surface.copy(alpha = .53f))
            .border(1.dp, kitLine(), shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        val files = if (expanded) checkpoint.files else checkpoint.files.take(4)
        files.forEach { file -> CheckpointFileRow(file) }
        if (checkpoint.files.size > 4)
            Text(
                if (expanded) "Show fewer files"
                else "+ ${checkpoint.files.size - 4} more files · show all",
                Modifier.padding(top = 2.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(role = Role.Button, onClick = onToggle),
                style = kitText(12f, FontWeight.Medium),
                color = accentInk(),
            )
        if (checkpoint.fileCount > checkpoint.files.size)
            Text(
                "${checkpoint.files.size} of ${checkpoint.fileCount} files shown. Open the diff for the full saved changes.",
                style = kitText(12f),
                color = colors.outline,
            )
    }
}

@Composable
private fun CheckpointFileRow(file: CheckpointFile) {
    val colors = MaterialTheme.colorScheme
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Description, null, Modifier.size(15.dp), tint = colors.outline)
        Text(
            file.path,
            Modifier.weight(1f),
            style = kitText(12f, mono = true),
            // Between the screen's text and its muted ink, as the design sets paths.
            color = lerp(colors.onSurface, colors.onSurfaceVariant, .4f),
            maxLines = 1,
            overflow = TextOverflow.MiddleEllipsis,
        )
        if (file.additions > 0)
            Text("+${file.additions}", style = kitText(12f, mono = true), color = T3Colors.success)
        if (file.deletions > 0)
            Text("−${file.deletions}", style = kitText(12f, mono = true), color = dangerInk())
    }
}

/** The turns loaded with this page of the conversation, newest first. */
@Composable
private fun LoadedTurnsCard(runs: List<ConversationRun>) {
    val colors = MaterialTheme.colorScheme
    KitCard {
        runs.forEachIndexed { index, run ->
            if (index > 0) HistoryHairline()
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    "Turn ${run.ordinal} · ${run.status.replace('_', ' ')}",
                    style = kitText(11.5f, mono = true),
                    color = colors.onSurfaceVariant,
                )
                if (run.prompt.isNotBlank())
                    Text(
                        run.prompt,
                        style = kitText(13f),
                        color = colors.onSurface,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
            }
        }
    }
}

@Composable
private fun RestoreCheckpointDialog(onDismiss: () -> Unit, onConfirm: (Boolean) -> Unit) {
    var files by remember { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Restore this checkpoint?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Later conversation history will be rolled back. Restoring files replaces workspace contents and may discard uncommitted work."
                )
                Row {
                    Checkbox(checked = files, onCheckedChange = { files = it })
                    Text("Restore workspace files", Modifier.padding(top = 12.dp))
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(files) }) { Text("Restore") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ConfirmHistoryAction(
    title: String,
    body: String,
    confirm: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun EditQueuedMessageDialog(
    queued: QueuedMessage,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var text by remember(queued.runId) { mutableStateOf(queued.text) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit queued message") },
        text = {
            Column {
                OutlinedTextField(
                    text,
                    { text = it },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                    maxLines = 10,
                )
                if (queued.attachmentCount > 0)
                    Text(
                        "${queued.attachmentCount} attachments",
                        style = MaterialTheme.typography.bodySmall,
                    )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(text) },
                enabled =
                    (text.isNotBlank() || queued.attachmentCount > 0) && text.length <= 120_000,
            ) {
                Text("Save")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SavedDiffDialog(patch: String, onDismiss: () -> Unit) {
    val lines = remember(patch) { patch.lines() }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        androidx.compose.material3.Surface(Modifier.fillMaxSize()) {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = { Text("Saved changes") },
                        navigationIcon = {
                            IconButton(onClick = onDismiss) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Close diff")
                            }
                        },
                    )
                }
            ) { padding ->
                SelectionContainer(Modifier.padding(padding)) {
                    LazyColumn(
                        Modifier.fillMaxSize(),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                    ) {
                        if (patch.isBlank()) item { Text("No file changes in this saved range.") }
                        else
                            items(lines) { line ->
                                Text(
                                    line.ifEmpty { " " },
                                    fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.bodySmall,
                                    color =
                                        when {
                                            line.startsWith("+") && !line.startsWith("+++") ->
                                                MaterialTheme.colorScheme.tertiary
                                            line.startsWith("-") && !line.startsWith("---") ->
                                                MaterialTheme.colorScheme.error
                                            else -> MaterialTheme.colorScheme.onSurface
                                        },
                                )
                            }
                    }
                }
            }
        }
    }
}
