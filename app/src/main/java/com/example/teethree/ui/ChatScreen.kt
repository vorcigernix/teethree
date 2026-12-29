package com.example.teethree.ui

import com.example.teethree.data.subagentsRunning
import androidx.compose.ui.zIndex
import androidx.compose.foundation.border
import com.example.teethree.ui.adaptive.AdaptiveAlertDialog as AlertDialog
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import com.example.teethree.data.waitingOn
import com.example.teethree.data.backgroundWorkLabel
import com.example.teethree.data.backgroundWorkRuns
import com.example.teethree.data.ownRunLive
import androidx.compose.runtime.Immutable
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SwapHoriz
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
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
    /** The subagents and workflows this conversation has handed work to. */
    subagents: List<SubagentInfo> = emptyList(),
    /** Opens a subagent's own conversation. */
    onOpenSubagent: ((String) -> Unit)? = null,
    /** Loads what one checkpoint saved, as a diff, for "Review diff" on that run's card. */
    loadDiff: (suspend (checkpointId: String) -> String)? = null,
    /** The checkpoints the desktop can show the changes of. */
    reviewable: Set<String> = emptySet(),
    /**
     * This conversation is a provider's own subagent and it is working. It never has a run of
     * its own, so nothing on the thread says so.
     */
    childWorking: Boolean = false,
    /**
     * The conversation to open for a subagent, or a side chat, of this one that has stopped to
     * ask you something, and how to say so.
     */
    subagentAsking: String? = null,
    askingLabel: String = "Subagent needs you",
    /** The providers the desktop offers, for picking this conversation's model between turns. */
    providers: List<com.example.teethree.data.T3Provider> = emptyList(),
    /** Moves the conversation to another model of its provider; the agent keeps its context. */
    onSetModel: ((com.example.teethree.data.ModelSelection) -> Unit)? = null,
    /** The follow-up setting: a message sent while the agent runs steers that run, not queues. */
    steersFollowUps: Boolean = false,
    /** Says back leads to the conversation that handed this one its work. */
    backToParent: Boolean = false,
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
    /** What the agent guesses you'll ask next, while its run is the latest to have completed. */
    suggestion: com.example.teethree.data.PromptSuggestion? = null,
    /** Follows a thread that moved to another machine there; null when this phone can't reach it. */
    onOpenMoved: (() -> Unit)? = null,
    /** Starts a copy of a moved thread on this machine, and opens it. */
    onForkHere: (suspend () -> Unit)? = null,
    /** Loads the pictures the conversation shows; without one they stay words. */
    messageImages: com.example.teethree.data.MessageImageLoader? = null,
) {
    var menuOpen by remember { mutableStateOf(false) }
    // A message sent while there's a suggestion moves past it: it doesn't come back for that
    // run, even before the host reports the new one.
    var sentOverSuggestion by rememberSaveable(thread.id) { mutableStateOf<String?>(null) }
    val send: () -> Unit = {
        suggestion?.let { sentOverSuggestion = it.runId }
        onSend()
    }
    // "Review diff": what one run's checkpoint saved, loaded when asked for. The one on screen
    // survives a rotation, since turning the phone is how wide lines get read; the patch itself
    // is too large to keep, so it is loaded again.
    val diffView = rememberSaveable(thread.id, saver = DiffView.Saver) { DiffView() }
    var diffError by remember(thread.id) { mutableStateOf<String?>(null) }
    // Asked for by a tap and not on screen yet. Not saved with the screen: a diff you never saw
    // would open by itself when you came back to the conversation.
    var diffPending by remember(thread.id) { mutableStateOf<String?>(null) }
    val diffWanted = diffPending ?: diffView.open
    val diffLoading = diffWanted.takeIf { diffView.patch == null }
    val canLoadDiff = loadDiff != null && connected && !loading
    // Keyed by the conversation through its state: a diff that arrives after you left is dropped.
    LaunchedEffect(diffWanted, canLoadDiff) {
        val checkpoint = diffWanted ?: return@LaunchedEffect
        if (diffView.patch != null) return@LaunchedEffect
        if (!canLoadDiff || loadDiff == null) {
            // One that was on screen before cannot be brought back now: let it go.
            if (diffPending == null) diffView.open = null
            return@LaunchedEffect
        }
        try {
            val patch = loadDiff(checkpoint)
            // Together, so that what is wanted stays the same and this does not start over.
            diffView.patch = patch
            diffView.open = checkpoint
            diffPending = null
        } catch (failure: kotlinx.coroutines.CancellationException) {
            throw failure
        } catch (failure: Exception) {
            // Only a tap just now is worth a dialog, not a diff restored with the screen.
            if (diffPending != null) diffError = failure.message ?: "The changes could not be loaded."
            diffPending = null
            diffView.open = null
        }
    }
    val reviewDiff: (TurnChanges) -> Unit = { changes ->
        val checkpoint = changes.checkpointId
        if (checkpoint != null && diffWanted == null) {
            diffError = null
            diffPending = checkpoint
        }
    }
    diffView.patch?.let { patch ->
        SavedDiffDialog(patch) {
            diffView.patch = null
            diffView.open = null
        }
    }
    diffError?.let { message ->
        AlertDialog(
            onDismissRequest = { diffError = null },
            title = { Text("Couldn't open the diff") },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = { diffError = null }) { Text("OK") } },
        )
    }
    val hosted = LocalDockHost.current != null
    val supervise = LocalSupervision.current
    val inputMode = LocalComposerInputMode.current
    val composerEditable =
        !thread.archived && !com.example.teethree.data.providerManagedChild(thread) &&
            thread.handoff?.readsOnly != true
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
            onSend = send,
            onDraftChange = onDraftChange,
        )
    val voice = conversation.voice
    val handsFree = conversation.handsFree
    val approval = conversation.approval
    val speakingId = conversation.speakingId
    val handleVoice = conversation.handle
    // The header and the composer name the model as the dock's model switch does.
    val modelName = selectedModelName(providers, thread.modelSelection)
    val canvasColor =
        if (embedded) MaterialTheme.colorScheme.surfaceContainerLowest
        else MaterialTheme.colorScheme.surface
    // The live step bar, a waiting request and the talk orb light the conversation from one
    // layer behind the header, the timeline and the dock.
    val ambient = rememberAmbientStage()
    // How tall the conversation's own space is: the subagents tray takes only its share of it.
    val density = LocalDensity.current
    val window = LocalWindowInfo.current.containerSize.height
    var screenHeight by remember { mutableStateOf(with(density) { window.toDp() }) }
    val keyboardUp = WindowInsets.isImeVisible
    androidx.compose.runtime.CompositionLocalProvider(LocalAmbientStage provides ambient) {
    // In a shared dock host the dock itself rises with the keyboard and the timeline pads by it.
    Box((if (hosted) modifier else modifier.imePadding())
        .onSizeChanged { screenHeight = with(density) { it.height.toDp() } }) {
    AmbientBackdrop(ambient, canvasColor, Modifier.matchParentSize())
    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        topBar = {
            TopAppBar(
                colors =
                    androidx.compose.material3.TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = Color.Transparent,
                    ),
                title = {
                    // Its subagent waits on you: the header that says so leads there, whatever
                    // the tray has room for.
                    val openAsking: (() -> Unit)? =
                        subagentAsking?.takeIf { connected && pendingRequests.isEmpty() }
                            ?.let { id -> onOpenSubagent?.let { open -> { open(id) } } }
                    Column(
                        if (openAsking != null)
                            Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp))
                                .clickable(onClickLabel = "Open the conversation that needs you", role = Role.Button, onClick = openAsking)
                                .testTag("open-asking")
                        else Modifier,
                        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                    ) {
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
                            val waitingOnYou = pendingRequests.isNotEmpty() || subagentAsking != null
                            // The same test the chat list uses, so a task that glows there
                            // is live here too.
                            val working = thread.isWorking() || childWorking
                            val activeSubagents =
                                if (working) maxOf(subagents.count { it.state == SubagentState.Active }, thread.subagentsRunning())
                                else 0
                            val model = modelName
                            // It carries on on another machine: nothing runs or asks here now.
                            val moved = thread.handoff?.takeIf { it.state == "departed" }
                            Row(verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (moved != null)
                                    Icon(Icons.Outlined.SwapHoriz, null, Modifier.size(14.dp), tint = accentInk())
                                else if (connected && (waitingOnYou || working))
                                    Box(Modifier.size(8.dp).background(
                                        if (waitingOnYou) Energy.RoseInk else Energy.VioletInk, CircleShape))
                                Text(
                                    when {
                                        moved != null -> "Moved to ${moved.label} · $model"
                                        !connected -> model
                                        // You are asked, and the others carry on meanwhile.
                                        pendingRequests.isNotEmpty() && activeSubagents > 0 ->
                                            "Needs your OK · ${subagentCount(activeSubagents)} running"
                                        pendingRequests.isNotEmpty() -> "Needs your OK · $model"
                                        // A way there is drawn beside it, where it cannot be cut off.
                                        subagentAsking != null ->
                                            if (openAsking != null) askingLabel else "$askingLabel · $model"
                                        working && activeSubagents > 0 ->
                                            "Running · ${subagentCount(activeSubagents)} · $model"
                                        working -> "Running · $model"
                                        // Parked on something that is not work: say what.
                                        else -> thread.waitingOn()?.let { "$it · $model" } ?: model
                                    },
                                    modifier = Modifier.weight(1f, fill = false),
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                // What says the header opens something. Its own size, so a narrow
                                // phone shortens the words and never this.
                                if (openAsking != null)
                                    Icon(
                                        Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                        null,
                                        Modifier.size(16.dp).testTag("open-asking-cue"),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                            }
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            if (backToParent) "Back to the parent conversation" else "Back to conversations",
                        )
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
        // So the model you just left stays one tap away in the dock.
        val previousModels = rememberPreviousModels(thread.id, thread.modelSelection.model)
        val timelineList = rememberLazyListState()
        val compactDock = LocalClientAppearance.current.compactChats || pendingRequests.isNotEmpty()
        // In voice mode the first request takes the composer's place, as one sheet with the mic
        // beside its choices. Typing users keep the keyboard composer and see it in the chat.
        // A card with its own form (a secret, a move) stays in the conversation, not the voice dock.
        val dockRequest =
            pendingRequests.firstOrNull()?.takeIf { it.card == null && inputMode.voice && composerEditable }
        val respondable: (com.example.teethree.data.RuntimeRequest) -> Boolean = { request ->
            (canOperate || canQueue) && !busy && request.canRespond &&
                pendingReplies.none { it.request.id == request.id }
        }
        val dock: @Composable () -> Unit = {
            if (answeringInCard && dockRequest == null) Spacer(Modifier.fillMaxWidth())
            else Column(Modifier.fillMaxWidth()) {
                // Something has to be going for there to be something to stop: the agent's own
                // run, or the work it handed off.
                val canStop = canOperate && (thread.activeRunId != null || thread.backgroundWorkRuns())
                // The agent's own run, as against work it handed off and no longer steers.
                val ownRun = thread.ownRunLive() || childWorking
                val running = (thread.isWorking() || childWorking) && connected
                // The subagents of this run, or just how many when their records have not arrived.
                val known = subagents.takeIf { running }.orEmpty()
                val activeAgents = maxOf(known.count { it.state == SubagentState.Active }, thread.subagentsRunning())
                // The tray never crowds out the conversation; the step line still counts them.
                // Larger type makes every row taller, so it counts as a shorter screen.
                val trayRows = subagentRows(screenHeight / density.fontScale.coerceAtLeast(1f), keyboardUp)
                val agents = known.takeIf { trayRows > 0 }.orEmpty()
                // A provider's own subagent is stopped from its parent: no Stop to offer here.
                val step = LiveStepState(
                    ownRun, activeAgents, thread.backgroundWorkLabel(), canStop,
                    showStop = canStop || !com.example.teethree.data.providerManagedChild(thread),
                )
                // Changes each time the work moves on, so the live surfaces' light surges with it.
                val pulse = if (running) workPulse(timeline) else null
                // What a message sent now does to a run in progress: the words have to match it.
                val steers = steersFollowUps && thread.activeRunId != null
                // The voice sheet leads with the live step itself. Without it (the keyboard
                // composer, or the listening sheet in its place) the step is a bar of its own.
                val stepInSheet = running && pendingRequests.isEmpty() && inputMode.voice &&
                    composerEditable && !voice.listening
                // Between turns the dock offers the provider's other models, so the next message
                // goes to the one you pick. A started conversation keeps its provider, and a
                // provider's own subagent takes its model from the provider.
                val switchProvider = providers.find { it.instanceId == thread.modelSelection.instanceId }
                    ?.takeIf { it.models.isNotEmpty() && !com.example.teethree.data.providerManagedChild(thread) }
                val setModel = onSetModel?.takeIf { switchProvider != null }
                if (running) {
                    // The listening sheet paints its scrim and glow from the dock upwards: the
                    // step and Stop stay above them.
                    val lifted = Modifier.zIndex(if (voice.listening) 1f else 0f)
                    if (pendingRequests.isNotEmpty())
                        RunningPill(canStop, onStop, active = false, subagents = activeAgents, modifier = lifted)
                    else if (!stepInSheet)
                        androidx.compose.runtime.CompositionLocalProvider(LocalLightPulse provides pulse) {
                            LiveStepBar(
                                timeline, step, onStop,
                                // While you dictate there is no room for the tray; its count is in the step line.
                                agents.takeIf { !voice.listening }.orEmpty(), trayRows, subagentAsking, onOpenSubagent, lifted,
                            )
                        }
                }
                val moved = thread.handoff?.takeIf { it.state == "departed" }
                thread.handoff?.takeIf { moved == null }?.let { HandoffBanner(thread.id, it) }
                // Moved: what can still be done from here takes the composer's place.
                if (moved != null)
                    MovedThreadDock(
                        moved,
                        onFork = onForkHere?.takeIf { connected && canOperate && !busy },
                        onOpenThere = onOpenMoved,
                    )
                else androidx.compose.runtime.CompositionLocalProvider(
                    LocalCompactDock provides compactDock,
                    LocalDockScrolling provides timelineList.isScrollInProgress,
                    // The composer sheet leads with the live step, so its light follows the work too.
                    LocalLightPulse provides pulse,
                ) {
                    // The agent's guess at your next message, while nothing else claims the
                    // composer: no run, no request waiting, and a message you could send now.
                    val offered = suggestion?.takeIf {
                        it.runId != sentOverSuggestion && connected && canOperate && composerEditable &&
                            !busy && !running && thread.activeRunId == null && pendingRequests.isEmpty()
                    }
                    TaskComposer(
                        draft = draft,
                        editorKey = thread.id,
                        readDraft = readDraft,
                        onDraftChange = onDraftChange,
                        onSubmit = send,
                        suggestion = offered?.text,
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
                        modelLabel = modelName,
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
                        // Pick the model before you talk. Once the agent works, the sheet keeps to
                        // what it is doing.
                        dockHeader =
                            if (switchProvider != null && setModel != null && !running &&
                                thread.activeRunId == null && !compactDock
                            ) ({
                                ModelSwitchRow(
                                    switchProvider,
                                    thread.modelSelection,
                                    previousModels,
                                    enabled = canOperate && !busy && connected,
                                    onSelect = setModel,
                                    onMoreSettings = onSettings,
                                )
                            })
                            else null,
                        placeholder =
                            if (com.example.teethree.data.providerManagedChild(thread))
                                "Reply in the parent conversation"
                            else if (thread.archived) "Archived conversation"
                            else if (thread.handoff?.state == "departed") "Moved to ${thread.handoff.label}"
                            else if (thread.handoff?.readsOnly == true) "Moving to ${thread.handoff.label}…"
                            // What the field promises is what the message will do.
                            else if (connected && steers) "Reply, or steer the agent…"
                            else if (connected && thread.activeRunId != null) "Reply · heard when this run ends"
                            else "Reply to the agent…",
                        submitDescription =
                            if (!connected) "Queue message"
                            else if (steers) "Steer the agent"
                            else if (thread.activeRunId != null) "Queue message"
                            else "Send message",
                        onAddContext = onAddContext,
                        onRemoveContext = onRemoveContext,
                        enterBehavior = enterBehavior,
                        onCopyContext = onCopyContext,
                        onPasteContext = onPasteContext,
                        voice = voice,
                        onVoiceResult = handleVoice,
                        voiceTarget =
                            when {
                                !connected -> VoiceTarget.Offline
                                approval != null -> VoiceTarget.Approval
                                // Only a run of the agent's own can be steered, and only
                                // when follow-ups are set to steer: otherwise what you say
                                // waits for the run to end, or starts the next turn.
                                steers -> VoiceTarget.Steering
                                else -> VoiceTarget.Reply
                            },
                        compactListening = handsFree,
                        energy =
                            when {
                                !connected -> EnergyMode.Idle
                                pendingRequests.isNotEmpty() -> EnergyMode.NeedsYou
                                thread.isWorking() || childWorking -> EnergyMode.Working
                                else -> EnergyMode.Idle
                            },
                        compactListeningLabel =
                            if (approval != null && connected) "Listening for your answer…"
                            else "Listening…",
                        liveStep =
                            if (stepInSheet) ({
                                LiveStep(timeline, step, onStop, agents, trayRows, subagentAsking, onOpenSubagent, divided = true)
                            })
                            else null,
                        liveHint = run {
                            val tappable = onOpenSubagent != null &&
                                shownSubagents(agents, trayRows, subagentAsking).any { it.childThreadId != null }
                            when {
                                steers && tappable -> "Steer all or tap a subagent to focus"
                                steers -> "Tap Steer · agent keeps working"
                                // Its run is going and follow-ups queue: say when it hears you.
                                thread.activeRunId != null && tappable -> "Heard after this run · tap a subagent"
                                thread.activeRunId != null -> "Heard when this run ends"
                                activeAgents > 0 && tappable -> "Subagents keep working · tap one to focus"
                                activeAgents > 0 -> "Subagents keep working while you talk"
                                else -> "The work carries on while you talk"
                            }
                        },
                        takeover = dockRequest?.let { request ->
                            { startVoice ->
                                key(request.id) {
                                    Box(Modifier.padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 4.dp)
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
                CompositionLocalProvider(LocalMessageImages provides messageImages) {
                    ChatTimeline(
                        timeline,
                        // While you dictate, the listening sheet's scrim is what makes the conversation recede.
                        Modifier.weight(1f).fillMaxWidth(),
                        list = timelineList,
                        speakingItemId = speakingId,
                        onSkipSpeaking = conversation.skipSpeaking,
                        planLive = when {
                            !connected -> PlanLive.None
                            pendingRequests.isNotEmpty() -> PlanLive.WaitingOnYou
                            thread.isWorking() || childWorking -> PlanLive.Working
                            else -> PlanLive.None
                        },
                        onReviewChanges = if (loadDiff != null && connected && !loading) reviewDiff else null,
                        reviewable = reviewable,
                        reviewing = diffLoading,
                        // The agent's own run: once it is over its changes are in, though work it
                        // handed off may still be going.
                        turnRunning = thread.ownRunLive() || childWorking,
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
            }
            // Over the top of the conversation, so it never pushes anything down.
            WaitingProgressLine(Modifier.align(Alignment.TopCenter).padding(horizontal = 16.dp))
        }
    }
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
 * What the live step says beyond the timeline. [ownRun]: the agent's own run is going, so its
 * steps are news; otherwise the work is what it handed off. [subagents] working right now,
 * [background] names other work it waits on, [canStop] says there is something to stop.
 */
@Immutable
private data class LiveStepState(
    val ownRun: Boolean,
    val subagents: Int,
    val background: String?,
    val canStop: Boolean,
    /** False where Stop can never work: it is left out, not shown dead. */
    val showStop: Boolean = true,
)

/**
 * The steps of the current turn, the same ones the thread counts: everything since your last
 * message except replies, the plan (a to-do list) and the changes (a checkpoint).
 */
private fun liveSteps(timeline: List<TimelineItem>): List<TimelineItem> {
    val lastUser = timeline.indexOfLast { it.type == "user" && !it.steer }
    return timeline.drop(lastUser + 1).filter { it.type !in NotSteps }
}

private val NotSteps = setOf("user", "assistant", "todo_list", "checkpoint")

/** Changes each time the agent's work moves on: a new step, or it starts or stops writing a reply. */
private fun workPulse(timeline: List<TimelineItem>): Int {
    val writing = timeline.lastOrNull()?.let { it.type == "assistant" && it.streaming } == true
    return liveSteps(timeline).size * 2 + if (writing) 1 else 0
}

/**
 * The live step above the composer while the task works: violet resin that names what is going
 * on right now, with Stop at hand.
 */
@Composable
private fun LiveStepRow(
    timeline: List<TimelineItem>,
    state: LiveStepState,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val steps = liveSteps(timeline)
    val latest = steps.lastOrNull()?.let { item ->
        val (verb, detail) = stepLabel(item)
        listOfNotNull(verb.takeIf { it.isNotBlank() }, detail).joinToString(" ")
    }?.takeIf { it.isNotBlank() }
    val streaming = timeline.lastOrNull()?.let { it.type == "assistant" && it.streaming } == true
    val title = when {
        streaming -> "Writing a reply"
        // The agent's steps are news only while its own run is going. Once it is over the last
        // of them finished long ago, and the work is somebody else's.
        state.ownRun && latest != null -> latest
        state.subagents > 0 -> "Subagents at work"
        state.ownRun -> "Working"
        else -> "Working in the background"
    }
    val detail = when {
        // With work handed off, the agent's own step can stand still for minutes: say who is busy.
        state.ownRun ->
            listOfNotNull(
                    if (state.subagents > 0) "Coordinating ${subagentCount(state.subagents)}" else "Agent running",
                    "step ${steps.size}".takeIf { steps.isNotEmpty() },
                )
                .joinToString(" · ")
        state.subagents > 0 -> "${subagentCount(state.subagents)} running"
        else -> state.background ?: "The agent is waiting for it to finish"
    }
    Row(
        // As tall with Stop as without it.
        modifier.heightIn(min = 38.dp).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AgentMark(24.dp, tint = Color(0xFF9FE9F5))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = Color.White, fontSize = 16.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, color = Color.White.copy(alpha = .72f), fontSize = 12.5.sp, lineHeight = 15.sp,
                maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
        }
        if (state.showStop) Surface(
            onClick = onStop,
            enabled = state.canStop,
            // A Stop that cannot be pressed has to look it.
            modifier = Modifier.alpha(if (state.canStop) 1f else DisabledAlpha),
            shape = CircleShape,
            color = Color(0x9908071A),
            contentColor = Color.White,
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x2EFFFFFF)),
        ) {
            Row(
                Modifier.height(38.dp).padding(start = 11.dp, end = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(Icons.Outlined.Stop, "Stop agent", Modifier.size(17.dp))
                Text("Stop", fontSize = 13.5.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** How faint a control that cannot be used is drawn; the resin surfaces do not dim by themselves. */
/**
 * The diff a conversation has on screen: the checkpoint it belongs to, and the patch once it has
 * arrived. Saved with the screen only while the patch is showing. One still loading, the first
 * time or again after a rotation, is nothing you have seen: saved, it would open by itself the
 * next time you came to the conversation.
 */
private class DiffView(open: String? = null) {
    var open by mutableStateOf(open)
    var patch by mutableStateOf<String?>(null)

    companion object {
        val Saver = androidx.compose.runtime.saveable.Saver<DiffView, String>(
            save = { view -> view.open.takeIf { view.patch != null } },
            restore = { DiffView(it) },
        )
    }
}

internal const val DisabledAlpha = .38f

/** "1 subagent", "3 subagents". */
internal fun subagentCount(count: Int) = if (count == 1) "1 subagent" else "$count subagents"

/**
 * What the agent is doing right now, with Stop, and under it the subagents it has handed work
 * to. [divided] closes it with a hairline when there is no tray to do so, for the composer sheet.
 */
@Composable
private fun LiveStep(
    timeline: List<TimelineItem>,
    state: LiveStepState,
    onStop: () -> Unit,
    agents: List<SubagentInfo>,
    trayRows: Int,
    asking: String?,
    onOpenSubagent: ((String) -> Unit)?,
    divided: Boolean = false,
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        LiveStepRow(timeline, state, onStop, Modifier.fillMaxWidth())
        if (agents.isNotEmpty()) SubagentsTray(agents, onOpenSubagent, maxRows = trayRows, asking = asking)
        else if (divided) Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = .1f)))
    }
}

/**
 * The live step as a bar of its own, for when the voice sheet is not there to carry it: the
 * keyboard composer, or while the listening sheet has taken the dock.
 */
@Composable
private fun LiveStepBar(
    timeline: List<TimelineItem>,
    state: LiveStepState,
    onStop: () -> Unit,
    agents: List<SubagentInfo>,
    trayRows: Int,
    asking: String?,
    onOpenSubagent: ((String) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier.fillMaxWidth()
            .padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 4.dp)
            .auroFlow(
                Auro.Violet, cornerRadius = 28.dp,
                ambient = AmbientGlow(.86f, spread = .62f),
                shadowBlur = 24.dp, shadowOffset = 10.dp,
            )
            .border(1.dp, Color(0x348A7BFF), RoundedCornerShape(28.dp))
            .padding(start = 18.dp, end = 12.dp, top = 12.dp, bottom = 12.dp)
    ) {
        LiveStep(timeline, state, onStop, agents, trayRows, asking, onOpenSubagent)
    }
}

@Composable
private fun RunningPill(
    canStop: Boolean,
    onStop: () -> Unit,
    active: Boolean,
    modifier: Modifier = Modifier,
    subagents: Int = 0,
) {
    Surface(
        shape = CircleShape,
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier =
            modifier.padding(start = 12.dp, top = 8.dp).quietPill(),
    ) {
        Row(
            Modifier.height(40.dp).padding(start = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            EnergyOrb(if (active) EnergyMode.Working else EnergyMode.NeedsYou, size = 22.dp)
            Text(
                when {
                    active -> "Agent running"
                    // It waits on you; the work it handed off does not.
                    subagents > 0 -> "Waiting · ${subagentCount(subagents)} running"
                    else -> "Agent waiting"
                },
                Modifier.weight(1f, fill = false),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Surface(
                onClick = onStop,
                enabled = canStop,
                modifier = Modifier.alpha(if (canStop) 1f else DisabledAlpha),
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
