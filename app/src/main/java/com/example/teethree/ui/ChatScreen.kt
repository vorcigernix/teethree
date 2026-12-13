package com.example.teethree.ui

import com.example.teethree.ui.adaptive.AdaptiveAlertDialog as AlertDialog
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.background
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.teethree.data.ChatAttachment
import com.example.teethree.data.ComposerDraft
import com.example.teethree.data.RuntimeRequest
import com.example.teethree.data.T3Thread
import com.example.teethree.data.ThreadSearchJump
import com.example.teethree.data.TimelineItem
import com.example.teethree.data.composerEditableText
import com.example.teethree.data.isWorking

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    thread: T3Thread,
    timeline: List<TimelineItem>,
    pendingRequests: List<RuntimeRequest>,
    loading: Boolean,
    hasOlderMessages: Boolean,
    historyLoading: Boolean,
    historyRevision: Long,
    draft: ComposerDraft,
    busy: Boolean,
    busyLabel: String?,
    canOperate: Boolean,
    connected: Boolean,
    error: String?,
    onBack: () -> Unit,
    onDraftChange: (String) -> Unit,
    onCancelTransfer: () -> Unit,
    onAttach: (Uri) -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onOpenAttachment: (ChatAttachment) -> Unit,
    onTools: () -> Unit,
    onSettings: () -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onArchive: () -> Unit,
    onRespond: (String, String) -> Unit,
    onAnswer: (String, Map<String, List<String>>) -> Unit,
    onReconnect: () -> Unit,
    onLoadOlder: () -> Unit,
    modifier: Modifier = Modifier,
    onTerminal: (() -> Unit)? = null,
    onHistory: (() -> Unit)? = null,
    onBrowserPreview: (() -> Unit)? = null,
    onDevicePreview: (() -> Unit)? = null,
    onOpenMcpApp: ((TimelineItem) -> Unit)? = null,
    renderMcpApp: (@Composable (TimelineItem) -> Unit)? = null,
    embedded: Boolean = false,
    onSearchHistory: (() -> Unit)? = null,
    searchJump: ThreadSearchJump? = null,
    onSearchJumpFinished: (String, String?) -> Unit = { _, _ -> },
    onLoadThrough: (String) -> Unit = { onLoadOlder() },
    onAddContext: (() -> Unit)? = null,
    onRemoveContext: (String) -> Unit = {},
    enterBehavior: String = "send",
    onCopyContext: (() -> Unit)? = null,
    onPasteContext: (() -> Unit)? = null,
    /** True while the desktop is away but this connection may send: replies queue up. */
    canQueue: Boolean = false,
    /** Requests already answered here, waiting for the link to send the reply. */
    pendingReplies: List<com.example.teethree.PendingReply> = emptyList(),
    sendingReply: String? = null,
    onCancelReply: (com.example.teethree.PendingReply) -> Unit = {},
    sendingQueued: Boolean = false,
    queueFailed: Boolean = false,
    onRetryDelivery: () -> Unit = {},
    onDropQueued: (Int) -> Unit = {},
    projectLabel: String? = null,
    queued: List<ComposerDraft> = emptyList(),
    onEditQueued: (Int) -> Unit = {},
    /** Opens status, agents, snooze and goal details. */
    onStatus: (() -> Unit)? = null,
    /** Settles a finished chat, or brings a settled one back. */
    onToggleSettled: (() -> Unit)? = null,
    reviewRemaining: Int = 0,
    onEndReview: () -> Unit = {},
    bookmarked: Boolean = false,
    onBookmark: (() -> Unit)? = null,
    readDraft: () -> ComposerDraft = { draft },
) {
    var menuOpen by remember { mutableStateOf(false) }
    val hosted = LocalDockHost.current != null
    val supervise = LocalSupervision.current
    val inputMode = LocalComposerInputMode.current
    val composerEditable =
        !thread.archived && !com.example.teethree.data.providerManagedChild(thread)
    val conversation =
        rememberVoiceConversation(
            thread,
            timeline,
            pendingRequests.filterNot { request -> pendingReplies.any { it.request.id == request.id } },
            draft,
            editable = composerEditable,
            canAnswer = (canOperate || canQueue) && !busy,
            offlineHost = if (connected) null else LocalLink.current?.info?.host ?: "the desktop",
            onRespond = onRespond,
            onSend = onSend,
            onDraftChange = onDraftChange,
        )
    val voice = conversation.voice
    val handsFree = conversation.handsFree
    val approval = conversation.approval
    val speakingId = conversation.speakingId
    val handleVoice = conversation.handle
    val canvasColor =
        if (embedded) MaterialTheme.colorScheme.surfaceContainerLowest
        else MaterialTheme.colorScheme.surface
    Scaffold(
        // In a shared dock host the dock itself rises with the keyboard and the timeline pads by it.
        modifier = if (hosted) modifier else modifier.imePadding(),
        containerColor = canvasColor,
        topBar = {
            TopAppBar(
                colors =
                    androidx.compose.material3.TopAppBarDefaults.topAppBarColors(
                        containerColor = canvasColor
                    ),
                title = {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            thread.title,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Medium,
                            lineHeight = 22.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        // While connecting, the status takes the subtitle's place; no extra height.
                        ConnectionStatusLine {
                            val waitingOnYou = pendingRequests.isNotEmpty()
                            val working = thread.activeRunId != null
                            Row(verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (connected && (waitingOnYou || working))
                                    Box(Modifier.size(8.dp).background(
                                        if (waitingOnYou) Energy.RoseInk else Energy.VioletInk, CircleShape))
                                Text(
                                    when {
                                        connected && waitingOnYou -> "Needs your OK · ${thread.modelSelection.model}"
                                        connected && working -> "Running · ${thread.modelSelection.model}"
                                        else -> thread.modelSelection.model
                                    },
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back to conversations")
                    }
                },
                actions = {
                    if (composerEditable) HandsFreeToggle(handsFree, conversation.setHandsFree)
                    IconButton(onClick = onTools) {
                        Icon(Icons.Default.Code, "Files, Git, and pull requests")
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Default.MoreVert, "More conversation actions")
                        }
                        DropdownMenu(menuOpen, { menuOpen = false }) {
                            onSearchHistory?.let { open ->
                                DropdownMenuItem(
                                    text = { Text("Find in chat") },
                                    onClick = {
                                        menuOpen = false
                                        open()
                                    },
                                )
                            }
                            onBrowserPreview?.let { open ->
                                DropdownMenuItem(
                                    text = { Text("Browser preview") },
                                    onClick = {
                                        menuOpen = false
                                        open()
                                    },
                                )
                            }
                            onDevicePreview?.let { open ->
                                DropdownMenuItem(
                                    text = { Text("Device preview") },
                                    onClick = {
                                        menuOpen = false
                                        open()
                                    },
                                )
                            }
                            if (onTerminal != null)
                                DropdownMenuItem(
                                    text = { Text("Terminal") },
                                    leadingIcon = { Icon(Icons.Default.Terminal, null) },
                                    onClick = {
                                        menuOpen = false
                                        onTerminal()
                                    },
                                )
                            if (onHistory != null)
                                DropdownMenuItem(
                                    text = { Text("History, checkpoints, and queue") },
                                    onClick = {
                                        menuOpen = false
                                        onHistory()
                                    },
                                )
                            DropdownMenuItem(
                                text = { Text("Next request") },
                                onClick = {
                                    menuOpen = false
                                    supervise(SupervisionCommand.Next)
                                },
                            )
                            onBookmark?.let { toggle ->
                                DropdownMenuItem(
                                    text = { Text(if (bookmarked) "Remove bookmark" else "Bookmark chat") },
                                    onClick = { menuOpen = false; toggle() },
                                )
                            }
                            onStatus?.let { open ->
                                DropdownMenuItem(
                                    text = { Text("Status and agents") },
                                    onClick = {
                                        menuOpen = false
                                        open()
                                    },
                                )
                            }
                            onToggleSettled?.let { toggle ->
                                DropdownMenuItem(
                                    text = {
                                        Text(if (thread.settled) "Bring back from Settled" else "Settle")
                                    },
                                    onClick = {
                                        menuOpen = false
                                        toggle()
                                    },
                                    enabled = canOperate && !thread.isWorking() && !thread.needsAttention,
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Conversation settings") },
                                onClick = {
                                    menuOpen = false
                                    onSettings()
                                },
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (thread.archived) "Restore conversation"
                                        else "Archive conversation"
                                    )
                                },
                                onClick = {
                                    menuOpen = false
                                    onArchive()
                                },
                                enabled = canOperate && !busy,
                            )
                        }
                    }
                },
                expandedHeight = 56.dp,
            )
        },
    ) { padding ->
        val link = LocalLink.current
        val host = link?.info?.host ?: "the desktop"
        val canSend = canOperate || canQueue
        // Typing an answer into a question card: the composer and voice controls step aside so
        // the keyboard and the card share the screen. The empty dock still carries the IME inset.
        var answeringInCard by remember { mutableStateOf(false) }
        val timelineList = rememberLazyListState()
        val compactDock = LocalClientAppearance.current.compactChats || pendingRequests.isNotEmpty()
        // In voice mode the first request takes the composer's place, as one sheet with the mic
        // beside its choices. Typing users keep the keyboard composer and see it in the chat.
        val dockRequest = pendingRequests.firstOrNull()?.takeIf { inputMode.voice && composerEditable }
        val respondable: (com.example.teethree.data.RuntimeRequest) -> Boolean = { request ->
            (canOperate || canQueue) && !busy && request.canRespond &&
                pendingReplies.none { it.request.id == request.id }
        }
        val dock: @Composable () -> Unit = {
            if (answeringInCard && dockRequest == null) Spacer(Modifier.fillMaxWidth())
            else Column(Modifier.fillMaxWidth()) {
                if (thread.activeRunId != null && connected) {
                    if (pendingRequests.isEmpty()) LiveStepBar(timeline, canOperate, onStop)
                    else RunningPill(canOperate, onStop, active = false)
                }
                androidx.compose.runtime.CompositionLocalProvider(
                    LocalCompactDock provides (compactDock || timelineList.isScrollInProgress)
                ) {
                    TaskComposer(
                        draft = draft,
                        editorKey = thread.id,
                        readDraft = readDraft,
                        onDraftChange = onDraftChange,
                        onSubmit = onSend,
                        onAttach = onAttach,
                        onRemoveAttachment = onRemoveAttachment,
                        editable = composerEditable,
                        actionsEnabled = canOperate && !busy && composerEditable,
                        voiceEnabled = canSend && !busy && composerEditable,
                        attachmentRemovalEnabled =
                            !busy && !com.example.teethree.data.providerManagedChild(thread),
                        submitEnabled =
                            canSend &&
                                composerEditable &&
                                !busy &&
                                (draft.text.isNotBlank() || draft.attachments.isNotEmpty()),
                        busyLabel = busyLabel,
                        onCancelTransfer = onCancelTransfer,
                        modelLabel = thread.modelSelection.model,
                        // Same chips as the new-task dock, so the dock reads as one control.
                        projectLabel = projectLabel,
                        modeLabel =
                            when (thread.runtimeMode) {
                                "approval-required" -> "Ask first"
                                "auto-accept-edits" -> "Auto-edit"
                                "auto" -> "Automatic"
                                "full-access" -> "Full access"
                                else -> thread.runtimeMode
                            },
                        onModelOptions = onSettings,
                        onModeOptions = onSettings,
                        placeholder =
                            if (com.example.teethree.data.providerManagedChild(thread))
                                "Reply in the parent conversation"
                            else if (thread.archived) "Archived conversation"
                            else "Reply, or steer the agent…",
                        submitDescription =
                            if (!connected) "Queue message"
                            else if (thread.activeRunId != null) "Queue message"
                            else "Send message",
                        onAddContext = onAddContext,
                        onRemoveContext = onRemoveContext,
                        enterBehavior = enterBehavior,
                        onCopyContext = onCopyContext,
                        onPasteContext = onPasteContext,
                        voice = voice,
                        onVoiceResult = handleVoice,
                        voiceHint =
                            when {
                                approval?.options?.any { it.decision == "accept" && it.warning == null } == true ->
                                    "Tap to reply  ·  hold to talk  ·  or just say “allow”"
                                else -> "Tap to talk  ·  hold for push-to-talk"
                            },
                        voiceTarget =
                            when {
                                !connected -> VoiceTarget.Offline
                                approval != null -> VoiceTarget.Approval
                                thread.activeRunId != null -> VoiceTarget.Steering
                                else -> VoiceTarget.Reply
                            },
                        compactListening = handsFree,
                        energy =
                            when {
                                !connected -> EnergyMode.Idle
                                pendingRequests.isNotEmpty() -> EnergyMode.NeedsYou
                                thread.activeRunId != null -> EnergyMode.Working
                                else -> EnergyMode.Idle
                            },
                        compactListeningLabel =
                            if (approval != null && connected) "Listening for your answer…"
                            else "Listening…",
                        takeover = dockRequest?.let { request ->
                            { startVoice ->
                                key(request.id) {
                                    Box(Modifier.padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 4.dp)
                                        .testTag("request-dock")) {
                                        RequestCard(
                                            request,
                                            respondable(request),
                                            onRespond,
                                            onAnswer,
                                            voiceHints = false,
                                            spokenLabels = handsFree,
                                            onAnswerFocus = { answeringInCard = it },
                                            onVoiceReply = startVoice,
                                        )
                                    }
                                }
                            }
                        },
                    )
                }
                if (!canOperate && connected)
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 4.dp),
                    ) {
                        Text(
                            "This connection has read-only access.",
                            Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
            }
        }
        FloatingDockLayout(
            com.example.teethree.ui.adaptive.DockSlots.Detail,
            Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()),
            dock = dock,
        ) { dockPadding ->
            Column(Modifier.fillMaxSize()) {
                if (error != null && (link == null || (connected && link.phase == LinkPhase.Online)) ||
                    (link == null && !connected)
                ) {
                    Surface(color = MaterialTheme.colorScheme.errorContainer) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                error ?: "Disconnected. Your draft is saved.",
                                Modifier.weight(1f),
                                style = MaterialTheme.typography.bodySmall,
                            )
                            TextButton(onClick = onReconnect) { Text("Reconnect") }
                        }
                    }
                }
                if (reviewRemaining > 0) Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Inbox · $reviewRemaining left", Modifier.weight(1f))
                    if (reviewRemaining > 1)
                        TextButton(onClick = { supervise(SupervisionCommand.Next) }) { Text("Skip") }
                    TextButton(onClick = onEndReview) { Text("End review") }
                }
                ChatTimeline(
                    timeline,
                    // While a capture runs the conversation recedes so the transcript leads.
                    Modifier.weight(1f)
                        .fillMaxWidth()
                        .alpha(if (voice.listening && !handsFree) 0.45f else 1f),
                    list = timelineList,
                    speakingItemId = speakingId,
                    onSkipSpeaking = conversation.skipSpeaking,
                    collapseFinishedSteps = handsFree,
                    loading = loading,
                    hasOlderMessages = hasOlderMessages,
                    historyLoading = historyLoading,
                    historyRevision = historyRevision,
                    historyFailed = error != null && connected,
                    onLoadOlder = onLoadOlder,
                    onOpenAttachment = onOpenAttachment,
                    onOpenMcpApp = onOpenMcpApp,
                    renderMcpApp = renderMcpApp,
                    searchJump = searchJump?.takeIf { it.threadId == thread.id },
                    onSearchJumpFinished = onSearchJumpFinished,
                    onLoadThrough = onLoadThrough,
                    bottomPadding = dockPadding + 12.dp,
                    footer =
                        if (pendingRequests.any { it != dockRequest } || queued.isNotEmpty() || pendingReplies.isNotEmpty())
                            ({
                                Column(
                                    Modifier.fillMaxWidth()
                                        .padding(
                                            top = if (pendingRequests.none { it != dockRequest }) 0.dp else TimelineBlockGap
                                        ),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    pendingRequests.filter { it != dockRequest }.forEach { request ->
                                        key(request.id) {
                                            // Usable while connecting too; the reply waits for the link.
                                            RequestCard(
                                                request,
                                                (canOperate || canQueue) &&
                                                    !busy &&
                                                    request.canRespond &&
                                                    pendingReplies.none { it.request.id == request.id },
                                                onRespond,
                                                onAnswer,
                                                voiceHints = inputMode.voice && composerEditable,
                                                spokenLabels = handsFree,
                                                onAnswerFocus = { answeringInCard = it },
                                            )
                                        }
                                    }
                                    pendingReplies.forEach { reply ->
                                        val sending = sendingReply == reply.commandId
                                        Text(reply.request.prompt, maxLines = 2)
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                when {
                                                    sending -> "Sending reply…"
                                                    connected -> "Reply pending"
                                                    else -> "Sends when connected"
                                                },
                                                Modifier.weight(1f),
                                            )
                                            if (!sending) {
                                                if (connected) TextButton(onClick = onRetryDelivery) { Text("Retry") }
                                                TextButton(onClick = { onCancelReply(reply) }) { Text("Cancel") }
                                            }
                                        }
                                    }
                                    queued.forEachIndexed { index, message ->
                                        QueuedBubble(message, sendingQueued && index == 0,
                                            queueFailed && index == 0, connected, onRetryDelivery,
                                            { onDropQueued(index) }, { onEditQueued(index) })
                                    }
                                }
                            })
                        else null,
                )
            }
            // Over the top of the conversation, so it never pushes anything down.
            WaitingProgressLine(Modifier.align(Alignment.TopCenter).padding(horizontal = 16.dp))
        }
    }
}

/** Messages written while connecting; they go out on their own once connected. */
@Composable
private fun QueuedBubble(
    message: ComposerDraft,
    sending: Boolean,
    failed: Boolean,
    connected: Boolean,
    onRetry: () -> Unit,
    onDrop: () -> Unit,
    onEdit: () -> Unit,
) {
    var confirmDrop by remember(message) { mutableStateOf(false) }
    if (confirmDrop) AlertDialog(
        onDismissRequest = { confirmDrop = false },
        title = { Text("Remove queued message?") },
        text = { Text("This stops future attempts. A previous attempt may already have reached the desktop.") },
        confirmButton = { TextButton(enabled = !sending, onClick = {
            confirmDrop = false
            onDrop()
        }) { Text("Remove") } },
        dismissButton = { TextButton(onClick = { confirmDrop = false }) { Text("Keep") } },
    )
    val text = composerEditableText(message.text, message.context)
    val spokenMs = remember(message.text) { SpokenMessages.key(message.text) }.let(SpokenMessages::duration)
    Column(
        Modifier.fillMaxWidth().padding(top = 12.dp).testTag("queued-message"),
        horizontalAlignment = Alignment.End,
    ) {
        Surface(
            onClick = onEdit,
            enabled = !sending,
            color = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shape =
                if (spokenMs != null) RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp)
                else RoundedCornerShape(20.dp),
            modifier = Modifier.padding(start = 32.dp).widthIn(max = 840.dp),
        ) {
            Column {
                if (spokenMs != null) SpokenMeta(spokenMs)
                Text(
                    text.ifBlank { message.attachments.joinToString { it.name } },
                    Modifier.padding(
                        start = 12.dp,
                        end = 12.dp,
                        top = if (spokenMs != null) 4.dp else 12.dp,
                        bottom = 12.dp,
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
        Row(
            Modifier.padding(top = 6.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                Icons.Outlined.Schedule,
                null,
                Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                when {
                    sending -> "Sending…"
                    failed -> "Send failed"
                    connected -> "Queued"
                    else -> "Sends when connected"
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!sending) {
                if (failed && connected) TextButton(onClick = onRetry) { Text("Retry") }
                TextButton(onClick = { confirmDrop = true }) { Text("Remove") }
            }
        }
    }
}

/**
 * The live step bar above the composer while the agent works: violet resin that names what the
 * agent is doing right now, with Stop at hand.
 */
@Composable
private fun LiveStepBar(timeline: List<TimelineItem>, canStop: Boolean, onStop: () -> Unit) {
    val lastUser = timeline.indexOfLast { it.type == "user" }
    val steps = timeline.drop(lastUser + 1).filter { it.type != "user" && it.type != "assistant" }
    val latest = steps.lastOrNull()?.let { item ->
        val (verb, detail) = stepLabel(item)
        listOfNotNull(verb.takeIf { it.isNotBlank() }, detail).joinToString(" ")
    }?.takeIf { it.isNotBlank() }
    val streaming = timeline.lastOrNull()?.let { it.type == "assistant" && it.streaming } == true
    val title = when {
        streaming -> "Writing a reply"
        latest != null -> latest
        else -> "Working"
    }
    val detail = if (steps.isEmpty()) "Agent running" else "Agent running · step ${steps.size}"
    Row(
        Modifier.fillMaxWidth()
            .padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 2.dp)
            .auroFlow(Auro.Violet, cornerRadius = 28.dp, bevel = 14.dp, glowAlpha = .25f, glowBlur = 28.dp, glowOffset = 6.dp)
            .semantics(mergeDescendants = true) {}
            .padding(start = 18.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AgentMark(22.dp, tint = Color(0xFF9FE9F5))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, color = Color.White.copy(alpha = .75f), fontSize = 12.sp, maxLines = 1)
        }
        Surface(
            onClick = onStop,
            enabled = canStop,
            shape = CircleShape,
            color = Color(0xD008071A),
            contentColor = Color.White,
        ) {
            Row(
                Modifier.height(40.dp).padding(start = 12.dp, end = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Default.Stop, "Stop agent", Modifier.size(18.dp))
                Text("Stop", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun RunningPill(canStop: Boolean, onStop: () -> Unit, active: Boolean) {
    Surface(
        shape = CircleShape,
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier =
            Modifier.padding(start = 12.dp, top = 8.dp).quietPill(),
    ) {
        Row(
            Modifier.height(40.dp).padding(start = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            EnergyOrb(if (active) EnergyMode.Working else EnergyMode.NeedsYou, size = 22.dp)
            Text(
                if (active) "Agent running" else "Agent waiting",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Surface(
                onClick = onStop,
                enabled = canStop,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                Row(
                    Modifier.height(32.dp).padding(start = 8.dp, end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(Icons.Default.Stop, "Stop agent", Modifier.size(18.dp))
                    Text(
                        "Stop",
                        style =
                            MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    )
                }
            }
        }
    }
}

/** Off: a headphones icon. On: the labeled "Hands-free" pill from the design. */
@Composable
internal fun HandsFreeToggle(on: Boolean, onChange: (Boolean) -> Unit) {
    if (!on)
        IconButton(onClick = { onChange(true) }) {
            Icon(Icons.Outlined.Headphones, "Turn on hands-free")
        }
    else
        Surface(
            onClick = { onChange(false) },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier =
                Modifier.padding(horizontal = 4.dp).semantics {
                    contentDescription = "Hands-free on. Tap to turn off"
                },
        ) {
            Row(
                Modifier.height(36.dp).padding(start = 10.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Outlined.Headphones, null, Modifier.size(18.dp))
                Text(
                    "Hands-free",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
}

/** "Voice · 0:06" at the top of a message you spoke. */
@Composable
internal fun SpokenMeta(durationMs: Long) {
    val seconds = durationMs / 1000
    Row(
        Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(Icons.Default.Mic, null, Modifier.size(14.dp))
        Text(
            if (durationMs > 0) "Voice · %d:%02d".format(seconds / 60, seconds % 60) else "Voice",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
