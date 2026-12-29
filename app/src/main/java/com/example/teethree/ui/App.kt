package com.example.teethree.ui

import kotlinx.serialization.json.JsonObject
import com.example.teethree.data.ConversationTools
import com.example.teethree.data.bool
import com.example.teethree.data.holdsReview
import com.example.teethree.data.listedAncestorId
import com.example.teethree.data.subagentRequests
import com.example.teethree.data.withSubagentRequests
import com.example.teethree.data.providerManagedChild
import com.example.teethree.data.nullableString
import com.example.teethree.data.threadIsListed
import com.example.teethree.data.threadSnoozed
import com.example.teethree.data.ThreadStatusTools
import com.example.teethree.data.isWorking
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldLayout
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.teethree.AppAction
import com.example.teethree.AppViewModel
import com.example.teethree.awareness.AgentNotifications
import com.example.teethree.awareness.AwarenessRoute
import com.example.teethree.awareness.HostedAppHost
import com.example.teethree.awareness.parseAwarenessRoute
import com.example.teethree.data.ChatAttachment
import com.example.teethree.data.MessageImageLoader
import com.example.teethree.data.ComposerContextSelection
import com.example.teethree.data.ComposerDraft
import com.example.teethree.data.ConnectionStatus
import com.example.teethree.data.NativeMcpApp
import com.example.teethree.data.SavedConnection
import com.example.teethree.data.ThreadSearchJump
import com.example.teethree.data.WorkspaceThreadRef
import com.example.teethree.data.attentionQueue
import com.example.teethree.data.linkedPromptNotice
import com.example.teethree.data.offeredPromptSuggestion
import com.example.teethree.ui.adaptive.AdaptiveAlertDialog as AlertDialog
import com.example.teethree.ui.adaptive.ConversationPaneScaffold
import com.example.teethree.ui.adaptive.FoldSafeContent
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
private data class ComposerContextTarget(
    val connectionId: String,
    val threadId: String?,
    val projectId: String?,
)

@Composable
fun T3App(model: AppViewModel, incomingLink: String?, onLinkConsumed: () -> Unit) {
    val app by model.state.collectAsStateWithLifecycle()
    val repository by model.repository.state.collectAsStateWithLifecycle()
    val usage by model.usage.collectAsStateWithLifecycle()
    val notificationStatus by model.awareness.status.collectAsStateWithLifecycle()
    val cloudAccount by model.cloud.account.state.collectAsStateWithLifecycle()
    val allWorkspaceSources by model.workspaces.environments.collectAsStateWithLifecycle()
    val workspaceSources = allWorkspaceSources.filter { source ->
        app.connections.any {
            it.id == source.connectionId &&
                (it.cloudAccountId == null || it.cloudAccountId == cloudAccount.identity?.accountId)
        }
    }
    var screen by rememberSaveable { mutableStateOf(AppRoute.Workspace) }
    var openedMcpApp by rememberSaveable { mutableStateOf<String?>(null) }
    var openedAttachment by rememberSaveable { mutableStateOf<String?>(null) }
    var attachmentConnectionId by rememberSaveable { mutableStateOf<String?>(null) }
    var terminalId by rememberSaveable { mutableStateOf("term-1") }
    var pendingSearchJump by rememberSaveable { mutableStateOf<String?>(null) }
    var contextTargetJson by rememberSaveable { mutableStateOf<String?>(null) }
    var commandsVisible by remember { mutableStateOf(false) }
    var settingsPage by rememberSaveable {
        mutableStateOf(com.example.teethree.data.SettingsPage.General)
    }
    var pairingLink by rememberSaveable { mutableStateOf("") }
    var pairingSession by rememberSaveable { mutableLongStateOf(0L) }
    var showArchived by rememberSaveable { mutableStateOf(false) }
    var toolsProjectId by rememberSaveable { mutableStateOf<String?>(null) }
    var newTaskProjectId by rememberSaveable { mutableStateOf<String?>(null) }
    var newTaskSession by rememberSaveable { mutableLongStateOf(0L) }
    val snackbar = remember { SnackbarHostState() }
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val threadState = rememberSaveableStateHolder()
    val destinationState = rememberSaveableStateHolder()
    val connection = app.connections.find { it.id == app.activeConnectionId }
    val authBlocked =
        connection?.cloudAccountId != null &&
            connection.cloudAccountId != cloudAccount.identity?.accountId
    val connected = repository.connectionStatus == ConnectionStatus.Connected && !authBlocked
    val canOperate = connected && "orchestration:operate" in repository.scopes
    val selectedThread = repository.threads.find { it.id == repository.selectedThreadId }
    val searchJump =
        pendingSearchJump
            ?.let { Json.decodeFromString<ThreadSearchJump>(it) }
            ?.takeIf {
                it.connectionId == app.activeConnectionId && it.threadId == selectedThread?.id
            }
    val contextTarget =
        contextTargetJson
            ?.let { Json.decodeFromString<ComposerContextTarget>(it) }
            ?.takeIf { it.connectionId == app.activeConnectionId && !authBlocked }
    val incomingShare = app.incomingShares.find { it.id == app.selectedIncomingShareId }
    val pairingVisible =
        app.initialized &&
            (screen == AppRoute.Pair ||
                (app.connections.isEmpty() &&
                    screen !in setOf(AppRoute.Cloud, AppRoute.Notifications, AppRoute.Usage, AppRoute.Share, AppRoute.Shares)))

    fun startPairing(link: String) {
        destinationState.removeState("pair:$pairingSession")
        pairingSession += 1
        pairingLink = link
        screen = AppRoute.Pair
    }

    fun startNewTask(projectId: String? = null) {
        destinationState.removeState("${app.activeConnectionId}:new:$newTaskSession")
        newTaskSession += 1
        newTaskProjectId = projectId
        screen = AppRoute.New
    }

    var spokenGroup by rememberSaveable { mutableStateOf<String?>(null) }
    var workspaceCommand by rememberSaveable { mutableStateOf<SupervisionCommand?>(null) }
    // Review only the explicit selection, never an unsolicited request that arrived later.
    var reviewQueue by remember { mutableStateOf(emptyList<WorkspaceThreadRef>()) }
    var reviewStarted by remember { mutableStateOf(false) }
    fun review(refs: List<WorkspaceThreadRef>) {
        reviewStarted = false
        reviewQueue = refs
        refs.firstOrNull()?.let(model::openWorkspaceThread)
    }
    // Conversations that need you through a subagent or a side chat of theirs, each with the
    // one to open from it.
    val childRequests = remember(repository.threads) { subagentRequests(repository.threads) }
    // The tasks as the chat list shows them, not every subagent's thread under them.
    val listedThreads = remember(repository.threads) {
        repository.threads.withSubagentRequests().filter { threadIsListed(it) && !it.archived }
    }
    fun childRequestLabel(childId: String) =
        if (repository.threads.any { it.id == childId && it.lineage.bool("sideChat") }) "Side chat needs you"
        else "Subagent needs you"
    // A conversation that is on no list leads back to the one that handed it its work.
    fun parentOf(thread: com.example.teethree.data.T3Thread): String? =
        thread.lineage.nullableString("parentThreadId")?.takeIf { id ->
            !threadIsListed(thread) && repository.threads.any { it.id == id }
        }
    fun openSubagent(parent: String, childId: String) {
        scope.launch {
            // A child that is not on the list yet comes with its family.
            val failure =
                try {
                    ThreadStatusTools(model.repository).openThread(childId)
                    null
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (failed: Exception) {
                    failed
                }
            val now = model.repository.state.value
            when {
                // You moved on while it loaded: stay where you are.
                now.selectedThreadId != parent -> Unit
                now.threads.any { it.id == childId } -> model.selectThread(childId)
                else -> snackbar.showSnackbar(failure?.message ?: "That conversation is not available.")
            }
        }
    }
    val reviewing = reviewQueue.firstOrNull()
    // A subagent opened from the conversation under review is part of reviewing it.
    val reviewedId = selectedThread?.let { listedAncestorId(it, repository.threads) }
    val onReviewThread = reviewing != null && reviewing.connectionId == app.activeConnectionId &&
        reviewing.threadId == reviewedId && screen == AppRoute.Workspace
    // The review stays while the conversation still needs you, whichever of its pages is open.
    val reviewWaits = reviewing != null && onReviewThread &&
        holdsReview(reviewing.threadId, repository.pendingRequests.isNotEmpty(), listedThreads)
    LaunchedEffect(reviewing, onReviewThread, reviewWaits, repository.threadLoading,
        repository.shellReady, connected, app.busy) {
        if (reviewing == null) return@LaunchedEffect
        if (!onReviewThread) {
            if (reviewStarted) review(emptyList())
            return@LaunchedEffect
        }
        if (!connected || !repository.shellReady || repository.threadLoading || app.busy)
            return@LaunchedEffect
        if (reviewWaits) reviewStarted = true
        else if (reviewStarted) {
            val waiting = workspaceSources.attentionQueue().toSet()
            val remaining = reviewQueue.drop(1).filter { it in waiting }
            review(remaining)
            if (remaining.isEmpty()) scope.launch { snackbar.showSnackbar("Review complete") }
        }
    }
    fun supervise(command: SupervisionCommand) {
        when (command) {
            SupervisionCommand.Inbox, SupervisionCommand.CatchUp -> {
                review(emptyList())
                spokenGroup = null
                showArchived = false
                workspaceCommand = command
                model.selectThread(null)
                screen = AppRoute.Workspace
            }
            SupervisionCommand.Next -> {
                if (onReviewThread && reviewQueue.size > 1) {
                    review(reviewQueue.drop(1))
                    return
                }
                review(emptyList())
                val queue = workspaceSources.attentionQueue()
                val index = queue.indexOfFirst {
                    it.connectionId == app.activeConnectionId && it.threadId == reviewedId
                }
                val next = queue.getOrNull(index + 1) ?: queue.firstOrNull()?.takeIf { index > 0 }
                if (next != null) model.openWorkspaceThread(next)
                else scope.launch { snackbar.showSnackbar("No other requests waiting") }
            }
            SupervisionCommand.NewTask -> startNewTask()
            SupervisionCommand.Read -> scope.launch { snackbar.showSnackbar("Open a chat to read a response") }
        }
    }

    fun openComposerContext(threadId: String?, projectId: String?) {
        val owner = app.activeConnectionId ?: return
        contextTargetJson = Json.encodeToString(ComposerContextTarget(owner, threadId, projectId))
    }

    LaunchedEffect(incomingLink, app.initialized) {
        if (incomingLink != null && app.initialized) {
            val route = parseAwarenessRoute(incomingLink)
            when {
                incomingLink == "teethree://inbox" -> supervise(SupervisionCommand.Inbox)
                incomingLink == "teethree://new-task" -> startNewTask()
                route is AwarenessRoute.Thread -> {
                    if (incomingLink.startsWith("https:")) model.openThreadLink(route)
                    else model.openNotification(route)
                    screen = AppRoute.Workspace
                }
                route is AwarenessRoute.Usage -> screen = AppRoute.Usage
                // A T3 Code link that names no thread isn't a pairing link either.
                incomingLink.startsWith("https://$HostedAppHost/") -> model.reportUnreadableLink()
                model.handleSignInLink(incomingLink) -> screen = AppRoute.Cloud
                else -> startPairing(incomingLink)
            }
            onLinkConsumed()
        }
    }
    LaunchedEffect(screen, repository.selectedThreadId, connection?.environmentId) {
        val environmentId = connection?.environmentId
        val threadId = repository.selectedThreadId
        fun encode(value: String) =
            java.net.URLEncoder.encode(value, Charsets.UTF_8.name()).replace("+", "%20")
        AgentNotifications.setThreadOnScreen(
            if (screen == AppRoute.Workspace && environmentId != null && threadId != null)
                "/threads/${encode(environmentId)}/${encode(threadId)}"
            else null
        )
    }
    LaunchedEffect(screen, repository.pendingRequests) {
        if (screen == AppRoute.Mcp && repository.pendingRequests.isNotEmpty()) screen = AppRoute.Workspace
    }
    LaunchedEffect(app.selectedIncomingShareId) {
        if (app.selectedIncomingShareId != null) screen = AppRoute.Share
    }
    LaunchedEffect(app.error) {
        app.error?.let {
            snackbar.showSnackbar(it)
            model.clearError()
        }
    }
    app.linkedPrompt?.let { offer ->
        AlertDialog(
            onDismissRequest = { model.settleLinkedPrompt(replace = false) },
            title = { Text(if (offer.ask) "Linked prompt ready. Replace draft?" else "Prompt from a link") },
            text = { Text(linkedPromptNotice(offer.prompt)) },
            confirmButton = {
                TextButton(onClick = { model.settleLinkedPrompt(replace = offer.ask) }) {
                    Text(if (offer.ask) "Replace" else "OK")
                }
            },
            dismissButton =
                if (offer.ask) ({ TextButton(onClick = { model.settleLinkedPrompt(replace = false) }) { Text("Keep mine") } })
                else null,
            modifier = Modifier.testTag("linked-prompt"),
        )
    }
    LaunchedEffect(app.actionCompletion) {
        val completion = app.actionCompletion ?: return@LaunchedEffect
        if (completion.connectionId == app.activeConnectionId) {
            val source =
                when (completion.action) {
                    AppAction.Pair -> AppRoute.Pair
                    AppAction.LaunchConversation -> AppRoute.New
                    AppAction.CreateProject -> AppRoute.Project
                    AppAction.ImportShare -> AppRoute.Share
                    AppAction.OpenWorkspaceTask -> AppRoute.Workspace
                }
            if (screen == source || (completion.action == AppAction.Pair && screen == AppRoute.Cloud)) {
                if (completion.action in setOf(AppAction.ImportShare, AppAction.OpenWorkspaceTask))
                    startNewTask(completion.projectId)
                else screen = AppRoute.Workspace
                if (completion.action == AppAction.Pair) pairingLink = ""
            }
        }
        model.consumeActionCompletion(completion.id)
    }
    fun navigateBack() {
        if (screen == AppRoute.Share) model.selectIncomingShare(null)
        screen = screen.parent
    }
    BackHandler(enabled = screen != AppRoute.Workspace) { navigateBack() }
    LaunchedEffect(showArchived) { model.setWorkspaceArchived(showArchived) }

    var handsFree by rememberSaveable { mutableStateOf(false) }
    val composerInputMode =
        remember(app.preferences.composerInput, handsFree) {
            ComposerInputMode(
                voice = app.preferences.composerInput != "keyboard",
                onChange = { voice -> model.setComposerInput(if (voice) "voice" else "keyboard") },
                handsFree = handsFree,
                onHandsFreeChange = { handsFree = it },
            )
        }
    var connectionHelp by rememberSaveable { mutableStateOf(false) }
    val link =
        rememberLinkUi(
            LinkInfo(
                status = repository.connectionStatus,
                host = connection?.let(::hostLabel) ?: "desktop",
                address = connection?.let(::hostAddress),
                attempts = repository.reconnectAttempts,
                offlineSince = repository.offlineSince,
                lastLiveAt = repository.lastLiveAt,
                nextRetryAt = repository.nextRetryAt,
                approvalCode = repository.approvalCode,
                syncing = repository.connectionStatus == ConnectionStatus.Connected &&
                    !repository.shellReady,
                queued =
                    app.outbox
                        .filterKeys { it.startsWith("${app.activeConnectionId}:") }
                        .values
                        .sumOf { it.size } + app.pendingReplies.count { it.connectionId == app.activeConnectionId },
                running = listedThreads.count { !it.needsAttention && it.isWorking() },
                // As the list counts them: one you snoozed waits for its wake time, not for you.
                waiting = java.time.Instant.now().let { now ->
                    listedThreads.count { it.needsAttention && !threadSnoozed(it, now) }
                },
                error = repository.error,
            ),
            retry = model::retryNow,
            help = { connectionHelp = true },
        )
    // Replies written while the desktop is away wait in the outbox instead of failing.
    val canQueue =
        !connected &&
            connection != null &&
            !authBlocked &&
            "orchestration:operate" in repository.scopes
    val appContext = LocalContext.current
    LaunchedEffect(Unit) { SpokenMessages.load(appContext) }
    // Half-folded and resting flat: the open chat becomes the tabletop voice console.
    val windowPosture = currentWindowAdaptiveInfoV2().windowPosture
    val tabletopHinge =
        windowPosture.takeIf { it.isTabletop }?.hingeList?.firstOrNull { !it.isVertical }?.bounds
    var tabletopDismissed by
        remember(tabletopHinge != null, selectedThread?.id, app.preferences.composerInput) {
            mutableStateOf(false)
        }
    val tabletopThread =
        selectedThread.takeIf {
            tabletopHinge != null &&
                !tabletopDismissed &&
                screen == AppRoute.Workspace &&
                app.preferences.composerInput != "keyboard"
        }
    val agentCardActions = remember(model) { RepositoryAgentCardActions(model.repository) }
    T3Theme(app.theme, appearance = app.preferences.appearance) {
      CompositionLocalProvider(
          LocalAgentCardActions provides agentCardActions,
          LocalComposerInputMode provides composerInputMode,
          LocalSupervision provides ::supervise,
          LocalProjectCommand provides { name ->
              val group = com.example.teethree.data.groupWorkspaceProjects(
                  workspaceSources, app.preferences.projectGrouping
              ).singleOrNull { !it.archived && it.label.equals(name, ignoreCase = true) }
              if (group == null) scope.launch { snackbar.showSnackbar("Choose a project from Chats") }
              else {
                  review(emptyList())
                  showArchived = false
                  workspaceCommand = null
                  spokenGroup = group.key
                  model.selectThread(null)
                  screen = AppRoute.Workspace
              }
          },
          LocalLink provides link.takeIf { connection != null && !authBlocked },
          LocalGlassBlur provides rememberGlassBlurAllowed(),
      ) {
        if (connectionHelp && connection != null)
            ConnectionHelpSheet(
                onDismiss = { connectionHelp = false },
                onSwitchHost = {
                    connectionHelp = false
                    screen = AppRoute.Settings
                },
                onRePair = {
                    connectionHelp = false
                    startPairing("")
                },
            )
        Surface(
            Modifier.fillMaxSize().onPreviewKeyEvent { event ->
                if (
                    event.type != KeyEventType.KeyDown ||
                        (!event.isCtrlPressed && !event.isMetaPressed)
                )
                    false
                else
                    when (event.key) {
                        Key.K -> {
                            commandsVisible = true
                            true
                        }
                        Key.N -> {
                            if (canOperate) startNewTask()
                            true
                        }
                        Key.Comma -> {
                            screen = AppRoute.Settings
                            true
                        }
                        else -> false
                    }
            }
        ) {
            if (tabletopThread != null && tabletopHinge != null)
                TabletopChat(
                    hingeTop = tabletopHinge.top,
                    hingeBottom = tabletopHinge.bottom,
                    thread = tabletopThread,
                    projectLabel =
                        repository.projects.find { it.id == tabletopThread.projectId }?.title,
                    modelLabel = selectedModelName(repository.providers, tabletopThread.modelSelection),
                    modeLabel =
                        when (tabletopThread.runtimeMode) {
                            "approval-required" -> "Ask first"
                            "auto-accept-edits" -> "Auto-edit"
                            "auto" -> "Automatic"
                            "full-access" -> "Full access"
                            else -> tabletopThread.runtimeMode
                        },
                    timeline = repository.timeline,
                    pendingRequests = repository.pendingRequests.filterNot { request ->
                        app.pendingReplies.any {
                            it.connectionId == app.activeConnectionId && it.threadId == tabletopThread.id &&
                                it.request.id == request.id
                        }
                    },
                    draft = app.drafts[model.draftKey(tabletopThread.id)] ?: ComposerDraft(),
                    busy = app.busy,
                    canOperate = canOperate,
                    onBack = { model.selectThread(parentOf(tabletopThread)) },
                    backToParent = parentOf(tabletopThread) != null,
                    steersFollowUps = app.preferences.followUpBehavior == "steer",
                    asking = childRequests[tabletopThread.id]?.let(::childRequestLabel),
                    onOpenAsking = childRequests[tabletopThread.id]?.let { child ->
                        { openSubagent(tabletopThread.id, child) }
                    },
                    onKeyboard = {
                        tabletopDismissed = true
                        composerInputMode.onChange(false)
                    },
                    onDraftChange = { model.updateDraft(tabletopThread.id, it) },
                    onSend = { model.sendMessage(tabletopThread.id) },
                    onStop = { model.stopThread(tabletopThread.id) },
                    onRespond = { request, decision ->
                        model.respond(tabletopThread.id, request, decision)
                    },
                    onAttach = { model.attach(tabletopThread.id, it) },
                )
            else
            FoldSafeContent(
                avoidVerticalHinges =
                    screen != AppRoute.Workspace || app.connections.isEmpty() || !app.initialized
            ) { windowAdaptiveInfo ->
                val globalRoutes = listOf(AppRoute.Workspace, AppRoute.Tools, AppRoute.Environment, AppRoute.Settings)
                val navigationVisible =
                    app.initialized && app.connections.isNotEmpty() && screen in globalRoutes
                val recommendedType =
                    NavigationSuiteScaffoldDefaults.navigationSuiteType(windowAdaptiveInfo)
                val compactNavigation =
                    recommendedType != NavigationSuiteType.WideNavigationRailCollapsed
                val destinations =
                    listOf(
                        Triple(AppRoute.Workspace, "Chats", Icons.Outlined.ChatBubbleOutline),
                        Triple(AppRoute.Tools, "Tools", Icons.Outlined.Code),
                        Triple(AppRoute.Environment, "Environment", Icons.Outlined.Tune),
                        Triple(AppRoute.Settings, "Settings", Icons.Outlined.Settings),
                    )
                LaunchedEffect(compactNavigation) { if (!compactNavigation) drawer.close() }
                ModalNavigationDrawer(
                    drawerState = drawer,
                    gesturesEnabled = compactNavigation && drawer.isOpen,
                    drawerContent = {
                        if (compactNavigation)
                            ModalDrawerSheet(Modifier.widthIn(max = 320.dp)) {
                                Text(
                                    "Chats",
                                    Modifier.padding(24.dp),
                                    style = MaterialTheme.typography.headlineSmall,
                                )
                                FilledTonalButton(
                                    onClick = {
                                        scope.launch { drawer.close() }
                                        startNewTask()
                                    },
                                    enabled = canOperate,
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                ) {
                                    Icon(Icons.Outlined.Add, null)
                                    Text("New task", Modifier.padding(start = 8.dp))
                                }
                                destinations.forEach { (route, label, icon) ->
                                    if (route == AppRoute.Settings) Spacer(Modifier.weight(1f))
                                    val enabled =
                                        route == AppRoute.Settings ||
                                            route == AppRoute.Workspace ||
                                            app.activeConnectionId != null
                                    NavigationDrawerItem(
                                        label = { Text(label) },
                                        icon = { Icon(icon, null) },
                                        selected = screen == route,
                                        onClick = {
                                            if (enabled) {
                                                screen = route
                                                scope.launch { drawer.close() }
                                            }
                                        },
                                        modifier =
                                            Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                                .semantics { if (!enabled) disabled() },
                                    )
                                }
                                Text(
                                    connection?.baseUrl ?: "No environment selected",
                                    Modifier.padding(24.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                    },
                ) {
                    NavigationSuiteScaffoldLayout(
                        navigationSuiteType =
                            if (navigationVisible && !compactNavigation)
                                NavigationSuiteType.WideNavigationRailCollapsed
                            else NavigationSuiteType.None,
                        navigationSuite = {
                            if (navigationVisible && !compactNavigation)
                                Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
                                    Column(
                                        Modifier.width(64.dp)
                                            .fillMaxHeight()
                                            .statusBarsPadding()
                                            .navigationBarsPadding(),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        IconButton(
                                            onClick = { startNewTask() },
                                            enabled = canOperate,
                                            modifier = Modifier.padding(top = 8.dp, bottom = 16.dp),
                                        ) {
                                            Icon(Icons.Outlined.Add, "New task")
                                        }
                                        destinations.forEach { (route, label, icon) ->
                                            if (route == AppRoute.Settings) Spacer(Modifier.weight(1f))
                                            val enabled =
                                                route == AppRoute.Settings ||
                                                    route == AppRoute.Workspace ||
                                                    app.activeConnectionId != null
                                            Surface(
                                                onClick = { screen = route },
                                                enabled = enabled,
                                                color =
                                                    if (screen == route)
                                                        MaterialTheme.colorScheme.secondaryContainer
                                                    else Color.Transparent,
                                                shape = RoundedCornerShape(16.dp),
                                                modifier =
                                                    Modifier.width(60.dp)
                                                        .padding(vertical = 4.dp)
                                                        .semantics { selected = screen == route },
                                            ) {
                                                Column(
                                                    Modifier.height(60.dp),
                                                    horizontalAlignment =
                                                        Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.Center,
                                                ) {
                                                    Icon(icon, null)
                                                    Text(label, fontSize = 10.sp, maxLines = 1)
                                                }
                                            }
                                        }
                                        if (connection != null && !authBlocked)
                                            HostIndicator(
                                                onClick = {
                                                    if (link.phase.offline) connectionHelp = true
                                                    else screen = AppRoute.Settings
                                                },
                                                label = link.info.host,
                                                modifier = Modifier.padding(vertical = 8.dp),
                                            )
                                    }
                                }
                        },
                    ) {
                        Box {
                            destinationState.SaveableStateProvider(
                                when {
                                    pairingVisible -> "pair:$pairingSession"
                                    screen == AppRoute.New ->
                                        "${app.activeConnectionId}:new:$newTaskSession"
                                    else -> "${app.activeConnectionId}:$screen"
                                }
                            ) {
                                when {
                                    !app.initialized ->
                                        Box(
                                            Modifier.fillMaxSize(),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            BusyLine(
                                                "Opening your workspace…",
                                                style = MaterialTheme.typography.bodyLarge,
                                            )
                                        }
                                    screen == AppRoute.Cloud ||
                                        (authBlocked &&
                                            screen !in
                                                setOf(
                                                    AppRoute.Pair,
                                                    AppRoute.Settings,
                                                    AppRoute.Notifications,
                                                    AppRoute.Usage,
                                                    AppRoute.Share,
                                                    AppRoute.Shares,
                                                )) ->
                                        T3ConnectScreen(
                                            model.cloud,
                                            app.connections,
                                            onConnect = { model.saveCloudConnection(it) },
                                            onBack = ::navigateBack,
                                            onRemoved = { model.forgetCloudEnvironment(it) },
                                        )
                                    screen == AppRoute.Share && incomingShare != null ->
                                        IncomingShareScreen(
                                            draft = incomingShare,
                                            connections =
                                                app.connections.filter {
                                                    it.cloudAccountId == null ||
                                                        it.cloudAccountId ==
                                                            cloudAccount.identity?.accountId
                                                },
                                            activeConnectionId = app.activeConnectionId,
                                            projects =
                                                repository.projects.filterNot { it.archived },
                                            canImport = canOperate,
                                            busy = app.busy,
                                            error = app.error,
                                            onDraftChange = model::updateIncomingShare,
                                            onConnectionChange = { model.connect(it) },
                                            onImport = { model.importIncomingShare(it) },
                                            onClose = {
                                                model.selectIncomingShare(null)
                                                screen = AppRoute.Shares
                                            },
                                            onDiscard = {
                                                model.discardIncomingShare(incomingShare.id)
                                            },
                                        )
                                    screen == AppRoute.Shares || screen == AppRoute.Share ->
                                        IncomingShareListScreen(
                                            app.incomingShares,
                                            app.stagingShare,
                                            onOpen = model::selectIncomingShare,
                                            onBack = ::navigateBack,
                                        )
                                    screen == AppRoute.UsageDetails ->
                                        RichUsageScreen(
                                            model.repository,
                                            onBack = ::navigateBack,
                                            onManageAccounts = { screen = AppRoute.Environment },
                                            configs = model.usageConfigurations,
                                            environmentLabel =
                                                connection?.label ?: "Current environment",
                                        )
                                    screen == AppRoute.Notifications ->
                                        AwarenessSettingsScreen(
                                            onBack = ::navigateBack,
                                            onPreferencesChanged = model.awareness::refresh,
                                            registrationStatus = notificationStatus,
                                            usage = usage,
                                        )
                                    screen == AppRoute.Usage ->
                                        SubscriptionUsageScreen(
                                            usage,
                                            onBack = ::navigateBack,
                                            onRefresh = { model.refreshUsage() },
                                            onDetails = { screen = AppRoute.UsageDetails },
                                        )
                                    screen == AppRoute.Attachment &&
                                        openedAttachment != null &&
                                        attachmentConnectionId != null &&
                                        attachmentConnectionId == app.activeConnectionId ->
                                        AttachmentViewerScreen(
                                            model.repository,
                                            Json.decodeFromString<ChatAttachment>(
                                                openedAttachment!!
                                            ),
                                            onBack = ::navigateBack,
                                        )
                                    screen == AppRoute.Mcp &&
                                        openedMcpApp != null &&
                                        selectedThread != null ->
                                        McpAppScreen(
                                            model.repository,
                                            selectedThread.id,
                                            Json.decodeFromString<NativeMcpApp>(openedMcpApp!!),
                                            onBack = ::navigateBack,
                                        )
                                    screen == AppRoute.Browser && selectedThread != null -> {
                                        val captureGeneration =
                                            remember(app.activeConnectionId, selectedThread.id) {
                                                model.repository.connectionGeneration
                                            }
                                        BrowserPreviewScreen(
                                            model.repository,
                                            selectedThread.id,
                                            onBack = ::navigateBack,
                                            onAddContext = { record ->
                                                app.activeConnectionId?.let { owner ->
                                                    model.insertComposerContext(
                                                        ComposerContextSelection(
                                                            owner,
                                                            captureGeneration,
                                                            selectedThread.id,
                                                            listOf(record),
                                                        )
                                                    )
                                                }
                                                screen = AppRoute.Workspace
                                            },
                                        )
                                    }
                                    screen == AppRoute.Device && selectedThread != null ->
                                        DevicePreviewScreen(
                                            model.repository,
                                            selectedThread.id,
                                            onBack = ::navigateBack,
                                        )
                                    screen == AppRoute.Pair || app.connections.isEmpty() ->
                                        ConnectionScreen(
                                            loading = app.busy,
                                            error = app.error,
                                            onConnect = { url, code ->
                                                model.pair(url, code)
                                            },
                                            onBack =
                                                if (app.connections.isEmpty()) null
                                                else ({ screen = AppRoute.Settings }),
                                            initialUrl = pairingLink,
                                            onT3Connect = { screen = AppRoute.Cloud },
                                        )
                                    screen == AppRoute.Settings ->
                                        SettingsScreen(
                                            theme = app.theme,
                                            onThemeChange = model::setTheme,
                                            connections =
                                                app.connections.filter {
                                                    it.cloudAccountId == null ||
                                                        it.cloudAccountId ==
                                                            cloudAccount.identity?.accountId
                                                },
                                            activeConnectionId = app.activeConnectionId,
                                            onConnectionSelect = {
                                                model.connect(it)
                                                screen = AppRoute.Workspace
                                            },
                                            onDisconnect = model::disconnect,
                                            onConnectionDelete = model::removeConnection,
                                            onAddConnection = {
                                                startPairing("")
                                            },
                                            onEnvironmentSettings = { screen = AppRoute.Environment },
                                            onNotifications = { screen = AppRoute.Notifications },
                                            onUsage = { screen = AppRoute.UsageDetails },
                                            onCommands = { commandsVisible = true },
                                            onIncomingShares = { screen = AppRoute.Shares },
                                            onT3Connect = { screen = AppRoute.Cloud },
                                            onBack = ::navigateBack,
                                            t3ConnectSignedIn = cloudAccount.identity != null,
                                            usage = usage,
                                            sharedDraftCount = app.incomingShares.size,
                                        )
                                    screen == AppRoute.New ->
                                        NewConversationScreen(
                                            service = model.repository,
                                            connectionKey = app.activeConnectionId,
                                            repository = repository,
                                            initialProjectId = newTaskProjectId,
                                            draft =
                                                app.drafts[model.draftKey(null)] ?: ComposerDraft(),
                                            busy = app.busy,
                                            busyLabel = app.busyLabel,
                                            canOperate = canOperate,
                                            readDraft = { model.state.value.drafts[model.draftKey(null)] ?: ComposerDraft() },
                                            onDraftChange = { model.updateDraft(null, it) },
                                            onCancelTransfer = model::cancelTransfer,
                                            onAttach = { model.attach(null, it) },
                                            onRemoveAttachment = {
                                                model.removeAttachment(null, it)
                                            },
                                            onAddContext = { project ->
                                                openComposerContext(null, project)
                                            },
                                            onRemoveContext = {
                                                model.removeComposerContext(null, it)
                                            },
                                            enterBehavior = app.preferences.composerEnterBehavior,
                                            onCopyContext = { model.copyComposerContext(null) },
                                            onPasteContext = { model.pasteComposerContext(null) },
                                            onCreate = {
                                                project,
                                                selection,
                                                runtime,
                                                interaction,
                                                workspace ->
                                                model.launchThread(
                                                    project,
                                                    selection,
                                                    runtime,
                                                    interaction,
                                                    workspace,
                                                )
                                            },
                                            onBack = ::navigateBack,
                                        )
                                    screen == AppRoute.Project ->
                                        AddProjectScreen(
                                            busy = app.busy,
                                            canOperate = canOperate,
                                            error = app.error,
                                            onCreate = { title, path ->
                                                model.createProject(title, path)
                                            },
                                            onBack = ::navigateBack,
                                            onOpenOnboarding = { screen = AppRoute.ProjectOnboarding },
                                        )
                                    screen == AppRoute.ProjectOnboarding ->
                                        ProjectOnboardingScreen(
                                            model.repository,
                                            app.activeConnectionId.orEmpty(),
                                            onBack = ::navigateBack,
                                            onProjectReady = { startNewTask(it) },
                                        )
                                    screen == AppRoute.Tools ->
                                        key(app.activeConnectionId) {
                                            ToolsScreen(
                                                model.repository,
                                                repository.projects,
                                                onBack = ::navigateBack,
                                                initialProjectId = toolsProjectId,
                                                environmentLabel = connection?.let(::hostLabel),
                                            )
                                        }
                                    screen == AppRoute.Environment ->
                                        key(app.activeConnectionId) {
                                            EnvironmentScreen(
                                                model.repository,
                                                repository.projects,
                                                repository.providers,
                                                onBack = ::navigateBack,
                                                onAdvancedSettings = {
                                                    settingsPage = it
                                                    screen = AppRoute.AdvancedSettings
                                                },
                                            )
                                        }
                                    screen == AppRoute.AdvancedSettings ->
                                        AdvancedSettingsScreen(
                                            model.repository,
                                            onBack = ::navigateBack,
                                            initialPage = settingsPage,
                                            client =
                                                ClientSettingsControls(
                                                    app.preferences.followUpBehavior,
                                                    app.preferences.projectGrouping,
                                                    app.cacheBytes,
                                                    model::setFollowUpBehavior,
                                                    model::setProjectGrouping,
                                                    { model.clearClientCache() },
                                                    composerEnterBehavior =
                                                        app.preferences.composerEnterBehavior,
                                                    onComposerEnterBehavior =
                                                        model::setComposerEnterBehavior,
                                                    appearance = app.preferences.appearance,
                                                    onAppearanceChange = model::setAppearance,
                                                ),
                                            onProjectRemoved = {
                                                if (selectedThread?.projectId == it)
                                                    model.selectThread(null)
                                            },
                                        )
                                    screen == AppRoute.History && selectedThread != null ->
                                        ConversationHistoryScreen(
                                            repository = model.repository,
                                            thread = selectedThread,
                                            onBack = ::navigateBack,
                                            onForked = {
                                                model.selectThread(it)
                                                screen = AppRoute.Workspace
                                            },
                                        )
                                    screen == AppRoute.ThreadSettings && selectedThread != null ->
                                        ThreadSettingsScreen(
                                            repository = model.repository,
                                            thread = selectedThread,
                                            providers = repository.providers,
                                            onBack = ::navigateBack,
                                        )
                                    screen == AppRoute.HistorySearch && selectedThread != null ->
                                        ThreadSearchScreen(
                                            model.repository,
                                            selectedThread,
                                            onBack = ::navigateBack,
                                            onJump = { jump ->
                                                if (
                                                    jump.connectionId == app.activeConnectionId &&
                                                        jump.threadId == selectedThread.id
                                                ) {
                                                    pendingSearchJump = Json.encodeToString(jump)
                                                    screen = AppRoute.Workspace
                                                }
                                            },
                                        )
                                    screen == AppRoute.Terminal && selectedThread != null -> {
                                        val project =
                                            repository.projects.find {
                                                it.id == selectedThread.projectId
                                            }
                                        if (project != null) {
                                            val captureGeneration =
                                                remember(
                                                    app.activeConnectionId,
                                                    selectedThread.id,
                                                    terminalId,
                                                ) {
                                                    model.repository.connectionGeneration
                                                }
                                            val session =
                                                remember(
                                                    app.activeConnectionId,
                                                    selectedThread.id,
                                                    selectedThread.worktreePath,
                                                    terminalId,
                                                ) {
                                                    model.repository.terminalSession(
                                                        selectedThread.id,
                                                        terminalId = terminalId,
                                                        cwd = project.workspaceRoot,
                                                        worktreePath = selectedThread.worktreePath,
                                                    )
                                                }
                                            TerminalScreen(
                                                session,
                                                onBack = ::navigateBack,
                                                onAddContext = { record ->
                                                    app.activeConnectionId?.let { owner ->
                                                        model.insertComposerContext(
                                                            ComposerContextSelection(
                                                                owner,
                                                                captureGeneration,
                                                                selectedThread.id,
                                                                listOf(record),
                                                            )
                                                        )
                                                    }
                                                    screen = AppRoute.Workspace
                                                },
                                            )
                                        }
                                    }
                                    else ->
                                        ConversationPaneScaffold(
                                            selectedThreadId = repository.selectedThreadId,
                                            selectionReady = !app.restoringSelection,
                                            adaptiveInfo = windowAdaptiveInfo,
                                            listPane = { showDetail ->
                                                WorkspaceScreen(
                                                    onReviewRequests = { refs ->
                                                        review(refs)
                                                        refs.firstOrNull()?.takeIf {
                                                            it.connectionId == app.activeConnectionId
                                                        }?.let { showDetail(it.threadId) }
                                                    },
                                                    openProjectGroup = spokenGroup,
                                                    openInbox = workspaceCommand == SupervisionCommand.Inbox,
                                                    openCatchUp = workspaceCommand == SupervisionCommand.CatchUp,
                                                    onCommandHandled = {
                                                        workspaceCommand = null
                                                        spokenGroup = null
                                                    },
                                                    bookmarks = app.bookmarks,
                                                    environments =
                                                        workspaceSources.takeIf { it.isNotEmpty() },
                                                    selectedConnectionId = app.activeConnectionId,
                                                    onEnvironmentNewThread = { target ->
                                                        if (target == null) startNewTask()
                                                        else if (
                                                            target.connectionId ==
                                                                app.activeConnectionId
                                                        )
                                                            startNewTask(target.projectId)
                                                        else model.prepareWorkspaceTask(target)
                                                    },
                                                    canSettle = { ref ->
                                                        canOperate &&
                                                            ref.connectionId ==
                                                                app.activeConnectionId
                                                    },
                                                    onSetSettled = { _, thread, settled ->
                                                        model.setSettled(thread, settled)
                                                    },
                                                    listRequests = app.listRequests
                                                        .filterValues { it.connectionId == app.activeConnectionId }
                                                        .mapValues { it.value.request },
                                                    answeringThreadIds = app.pendingReplies
                                                        .filter { it.connectionId == app.activeConnectionId }
                                                        .mapTo(mutableSetOf()) { it.threadId },
                                                    onListRespond =
                                                        if (canOperate) ({ ref, request, decision ->
                                                            if (ref.connectionId == app.activeConnectionId)
                                                                model.respondFromList(ref.threadId, request, decision)
                                                        }) else null,
                                                    onBulk =
                                                        if (canOperate) ({ action, refs, until ->
                                                            model.bulkThreads(
                                                                action,
                                                                refs.filter { it.connectionId == app.activeConnectionId }
                                                                    .map { it.threadId },
                                                                until,
                                                            )
                                                        }) else null,
                                                    onGroup =
                                                        if (canOperate) ({ refs, group ->
                                                            model.groupThreads(
                                                                refs.filter { it.connectionId == app.activeConnectionId }
                                                                    .map { it.threadId },
                                                                group,
                                                            )
                                                        }) else null,
                                                    onEditGroup =
                                                        if (canOperate) ({ group, name -> model.editThreadGroup(group, name) })
                                                        else null,
                                                    onEnvironmentThreadOpen = { ref ->
                                                        review(emptyList())
                                                        if (
                                                            ref.connectionId ==
                                                                app.activeConnectionId
                                                        ) {
                                                            model.selectThread(ref.threadId)
                                                            showDetail(ref.threadId)
                                                        } else model.openWorkspaceThread(ref)
                                                    },
                                                    serverConfig = repository.serverConfig,
                                                    projects = repository.projects,
                                                    threads = repository.threads,
                                                    connectionLabel =
                                                        connection?.baseUrl
                                                            ?: "Choose an environment",
                                                    isConnected = connected,
                                                    loading =
                                                        repository.connectionStatus ==
                                                            ConnectionStatus.Connecting ||
                                                            repository.connectionStatus ==
                                                                ConnectionStatus.Reconnecting,
                                                    error = repository.error,
                                                    showArchived = showArchived,
                                                    onShowArchivedChange = { showArchived = it },
                                                    onThreadOpen = {
                                                        screen = AppRoute.Workspace
                                                        model.selectThread(it.id)
                                                        showDetail(it.id)
                                                    },
                                                    onNewThread = { startNewTask() },
                                                    onSettings = { screen = AppRoute.Settings },
                                                    onConnect = { screen = AppRoute.Settings },
                                                    onRefresh = model::reconnect,
                                                    onAddProject = { screen = AppRoute.Project },
                                                    onTools = {
                                                        toolsProjectId = null
                                                        screen = AppRoute.Tools
                                                    },
                                                    canCreateThread = canOperate,
                                                    selectedThreadId = selectedThread?.id,
                                                    showNavigationActions = false,
                                                    compactLayout = compactNavigation,
                                                    projectGrouping =
                                                        app.preferences.projectGrouping,
                                                    onOpenNavigation =
                                                        if (compactNavigation)
                                                            ({ scope.launch { drawer.open() } })
                                                        else null,
                                                    bottomEnvironmentComposer = { target ->
                                                        WorkspaceTaskComposer(
                                                            model,
                                                            target,
                                                            workspaceSources.size > 1,
                                                            workspaceSources.find {
                                                                it.connectionId ==
                                                                    target?.connectionId
                                                            },
                                                            app.activeConnectionId,
                                                            onConfigure = {
                                                                if (target == null) startNewTask()
                                                                else if (
                                                                    target.connectionId ==
                                                                        app.activeConnectionId
                                                                )
                                                                    startNewTask(target.projectId)
                                                                else
                                                                    model.prepareWorkspaceTask(
                                                                        target
                                                                    )
                                                            },
                                                            onAddContext = {
                                                                openComposerContext(
                                                                    null,
                                                                    target?.projectId,
                                                                )
                                                            },
                                                        )
                                                    },
                                                    modifier = Modifier.fillMaxSize(),
                                                )
                                            },
                                            detailPane = { showList ->
                                                if (selectedThread != null) {
                                                    // A subagent's conversation is on no list: back
                                                    // leads to the one that handed it its work.
                                                    val parentId = parentOf(selectedThread)
                                                    BackHandler(enabled = parentId != null) {
                                                        parentId?.let(model::selectThread)
                                                    }
                                                    threadState.SaveableStateProvider(
                                                        "${app.activeConnectionId}:${selectedThread.id}"
                                                    ) {
                                                        Column(
                                                            Modifier.fillMaxSize().statusBarsPadding()
                                                        ) {
                                                            var statusOpen by
                                                                remember(selectedThread.id) {
                                                                    mutableStateOf(false)
                                                                }
                                                            ThreadStatusPanel(
                                                                model.repository,
                                                                selectedThread,
                                                                onOpenThread = model::selectThread,
                                                                open = statusOpen,
                                                                onDismiss = { statusOpen = false },
                                                                onHistory = { screen = AppRoute.History },
                                                            )
                                                            Row(
                                                                Modifier.fillMaxWidth(),
                                                                horizontalArrangement =
                                                                    Arrangement.End,
                                                                verticalAlignment =
                                                                    Alignment.CenterVertically,
                                                            ) {
                                                                Box(
                                                                    Modifier.widthIn(max = 160.dp)
                                                                ) {
                                                                    ProjectActionsMenu(
                                                                        model.repository,
                                                                        selectedThread,
                                                                        onOpenTerminal = {
                                                                            if (
                                                                                model.repository
                                                                                    .connectionId ==
                                                                                    app
                                                                                        .activeConnectionId &&
                                                                                    model.repository
                                                                                        .state
                                                                                        .value
                                                                                        .selectedThreadId ==
                                                                                        selectedThread
                                                                                            .id
                                                                            ) {
                                                                                terminalId = it
                                                                                screen = AppRoute.Terminal
                                                                            }
                                                                        },
                                                                    )
                                                                }
                                                            }
                                                            Box(Modifier.heightIn(max = 240.dp)) {
                                                                WorktreeSetupPanel(
                                                                    model.repository,
                                                                    selectedThread.id,
                                                                    onOpenTerminal = {
                                                                        terminalId = it
                                                                        screen = AppRoute.Terminal
                                                                    },
                                                                    onWorkLocally =
                                                                        if (canOperate && !app.busy)
                                                                            ({
                                                                                model.workLocally(
                                                                                    selectedThread
                                                                                        .id
                                                                                )
                                                                            })
                                                                        else null,
                                                                )
                                                            }
                                                            ChatScreen(
                                                                renderMcpApp = { item ->
                                                                    item.mcpApp?.let { descriptor ->
                                                                        InlineMcpApp(
                                                                            model.repository,
                                                                            selectedThread.id,
                                                                            descriptor,
                                                                            onFullscreen =
                                                                                if (
                                                                                    repository
                                                                                        .pendingRequests
                                                                                        .isEmpty()
                                                                                )
                                                                                    ({
                                                                                        openedMcpApp =
                                                                                            Json
                                                                                                .encodeToString(
                                                                                                    descriptor
                                                                                                )
                                                                                        screen =
                                                                                            AppRoute.Mcp
                                                                                    })
                                                                                else null,
                                                                        )
                                                                    }
                                                                },
                                                                onOpenMcpApp = { item ->
                                                                    item.mcpApp?.let {
                                                                        openedMcpApp =
                                                                            Json.encodeToString(it)
                                                                        screen = AppRoute.Mcp
                                                                    }
                                                                },
                                                                onBrowserPreview = {
                                                                    screen = AppRoute.Browser
                                                                },
                                                                onDevicePreview = {
                                                                    screen = AppRoute.Device
                                                                },
                                                                embedded = !compactNavigation,
                                                                onStatus = { statusOpen = true },
                                                                reviewRemaining = if (onReviewThread) reviewQueue.size else 0,
                                                                onEndReview = { review(emptyList()) },
                                                                bookmarked = model.draftKey(selectedThread.id) in app.bookmarks,
                                                                onBookmark = { model.toggleBookmark(selectedThread.id) },
                                                                onToggleSettled = {
                                                                    model.toggleSettled(
                                                                        selectedThread
                                                                    )
                                                                },
                                                                thread = selectedThread,
                                                                // Moved: follow it there when this phone reaches
                                                                // that machine, or fork a copy here.
                                                                onOpenMoved =
                                                                    selectedThread.handoff
                                                                        ?.takeIf { it.state == "departed" }
                                                                        ?.let { moved ->
                                                                            val target = moved.threadId
                                                                            val via = target?.let { model.connectionReaching(moved.environmentId) }
                                                                            if (target != null && via != null)
                                                                                ({
                                                                                    model.openWorkspaceThread(
                                                                                        WorkspaceThreadRef(via, moved.environmentId, target)
                                                                                    )
                                                                                })
                                                                            else null
                                                                        },
                                                                onForkHere = {
                                                                    model.selectThread(
                                                                        ConversationTools(model.repository).fork(selectedThread.id)
                                                                    )
                                                                },
                                                                suggestion =
                                                                    offeredPromptSuggestion(
                                                                        repository.promptSuggestion,
                                                                        selectedThread,
                                                                        repository.history?.runs.orEmpty(),
                                                                    ),
                                                                timeline = repository.timeline,
                                                                pendingRequests =
                                                                    repository.pendingRequests,
                                                                loading = repository.threadLoading,
                                                                hasOlderMessages =
                                                                    repository.hasOlderMessages,
                                                                historyLoading =
                                                                    repository.historyLoading,
                                                                historyRevision =
                                                                    repository.historyRevision,
                                                                draft =
                                                                    app.drafts[
                                                                            model.draftKey(
                                                                                selectedThread.id
                                                                            )] ?: ComposerDraft(),
                                                                busy = app.busy,
                                                                busyLabel = app.busyLabel,
                                                                canOperate = canOperate,
                                                                connected = connected,
                                                                messageImages =
                                                                    remember(model.repository, selectedThread.id, connected) {
                                                                        MessageImageLoader(model.repository, selectedThread.id)
                                                                    },
                                                                error = repository.error,
                                                                onBack = {
                                                                    if (parentId != null) model.selectThread(parentId) else showList()
                                                                },
                                                                backToParent = parentId != null,
                                                                readDraft = {
                                                                    model.state.value.drafts[model.draftKey(selectedThread.id)]
                                                                        ?: ComposerDraft()
                                                                },
                                                                onDraftChange = {
                                                                    model.updateDraft(
                                                                        selectedThread.id,
                                                                        it,
                                                                    )
                                                                },
                                                                onCancelTransfer =
                                                                    model::cancelTransfer,
                                                                onAttach = {
                                                                    model.attach(
                                                                        selectedThread.id,
                                                                        it,
                                                                    )
                                                                },
                                                                onRemoveAttachment = {
                                                                    model.removeAttachment(
                                                                        selectedThread.id,
                                                                        it,
                                                                    )
                                                                },
                                                                onOpenAttachment = { attachment ->
                                                                    attachmentConnectionId =
                                                                        app.activeConnectionId
                                                                    openedAttachment =
                                                                        Json.encodeToString(
                                                                            attachment
                                                                        )
                                                                    screen = AppRoute.Attachment
                                                                },
                                                                onHistory = { screen = AppRoute.History },
                                                                onTools = {
                                                                    toolsProjectId =
                                                                        selectedThread.projectId
                                                                    screen = AppRoute.Tools
                                                                },
                                                                onSettings = {
                                                                    screen = AppRoute.ThreadSettings
                                                                },
                                                                providers = repository.providers,
                                                                onSetModel = { selection ->
                                                                    model.setThreadModel(selectedThread.id, selection)
                                                                },
                                                                onTerminal =
                                                                    if (
                                                                        repository.projects.any {
                                                                            it.id ==
                                                                                selectedThread
                                                                                    .projectId
                                                                        } &&
                                                                            "terminal:read" in
                                                                                repository.scopes
                                                                    )
                                                                        ({
                                                                            terminalId = "term-1"
                                                                            screen = AppRoute.Terminal
                                                                        })
                                                                    else null,
                                                                onSend = {
                                                                    if (connected)
                                                                        model.sendMessage(
                                                                            selectedThread.id
                                                                        )
                                                                    else if (canQueue)
                                                                        model.queueMessage(
                                                                            selectedThread.id
                                                                        )
                                                                },
                                                                canQueue = canQueue,
                                                                pendingReplies = app.pendingReplies.filter {
                                                                    it.connectionId == app.activeConnectionId &&
                                                                        it.threadId == selectedThread.id
                                                                },
                                                                sendingReply = app.sendingReply,
                                                                onCancelReply = model::cancelReply,
                                                                sendingQueued = app.sendingQueue == model.draftKey(selectedThread.id),
                                                                queueFailed = model.draftKey(selectedThread.id) in app.failedQueues,
                                                                onRetryDelivery = model::retryDelivery,
                                                                onDropQueued = { model.unqueueMessage(selectedThread.id, it, edit = false) },
                                                                subagents = run {
                                                                    // The run on screen: what earlier runs handed off is history.
                                                                    val shownRun = selectedThread.activeRunId ?: selectedThread.latestRunId
                                                                    remember(repository.subagents, repository.selectedThreadId, shownRun) {
                                                                        if (repository.selectedThreadId == selectedThread.id)
                                                                            subagentInfos(
                                                                                repository.subagents.filterIsInstance<JsonObject>(),
                                                                                shownRun,
                                                                            )
                                                                        else emptyList()
                                                                    }
                                                                },
                                                                onOpenSubagent = { openSubagent(selectedThread.id, it) },
                                                                loadDiff = { checkpointId ->
                                                                    ConversationTools(model.repository)
                                                                        .checkpointDiff(selectedThread.id, checkpointId)
                                                                },
                                                                reviewable =
                                                                    remember(repository.history, selectedThread.id) {
                                                                        repository.history
                                                                            ?.takeIf { it.threadId == selectedThread.id }
                                                                            ?.reviewable
                                                                            ?.mapTo(hashSetOf()) { it.id }
                                                                            .orEmpty()
                                                                    },
                                                                childWorking =
                                                                    repository.runlessWork &&
                                                                        repository.selectedThreadId == selectedThread.id &&
                                                                        providerManagedChild(selectedThread),
                                                                subagentAsking = childRequests[selectedThread.id],
                                                                askingLabel =
                                                                    childRequests[selectedThread.id]?.let(::childRequestLabel)
                                                                        ?: "Subagent needs you",
                                                                steersFollowUps = app.preferences.followUpBehavior == "steer",
                                                                projectLabel =
                                                                    repository.projects
                                                                        .find {
                                                                            it.id ==
                                                                                selectedThread
                                                                                    .projectId
                                                                        }
                                                                        ?.title,
                                                                queued =
                                                                    app.outbox[
                                                                            model.draftKey(
                                                                                selectedThread.id
                                                                            )]
                                                                        .orEmpty(),
                                                                onEditQueued = {
                                                                    model.unqueueMessage(
                                                                        selectedThread.id,
                                                                        it,
                                                                    )
                                                                },
                                                                onStop = {
                                                                    model.stopThread(
                                                                        selectedThread.id
                                                                    )
                                                                },
                                                                onArchive = {
                                                                    model.archive(
                                                                        selectedThread.id,
                                                                        !selectedThread.archived,
                                                                    )
                                                                },
                                                                onRespond = { request, decision ->
                                                                    model.respond(
                                                                        selectedThread.id,
                                                                        request,
                                                                        decision,
                                                                    )
                                                                },
                                                                onAnswer = { request, answers ->
                                                                    model.answer(
                                                                        selectedThread.id,
                                                                        request,
                                                                        answers,
                                                                    )
                                                                },
                                                                onReconnect = model::reconnect,
                                                                onLoadOlder = model::loadOlder,
                                                                onSearchHistory =
                                                                    if (
                                                                        connected &&
                                                                            "orchestration:read" in
                                                                                repository.scopes
                                                                    )
                                                                        ({
                                                                            screen =
                                                                                AppRoute.HistorySearch
                                                                        })
                                                                    else null,
                                                                searchJump = searchJump,
                                                                onSearchJumpFinished = { id, error
                                                                    ->
                                                                    if (searchJump?.id == id)
                                                                        pendingSearchJump = null
                                                                    error?.let {
                                                                        scope.launch {
                                                                            snackbar.showSnackbar(
                                                                                it
                                                                            )
                                                                        }
                                                                    }
                                                                },
                                                                onLoadThrough =
                                                                    model::loadHistoryThrough,
                                                                enterBehavior =
                                                                    app.preferences
                                                                        .composerEnterBehavior,
                                                                onAddContext = {
                                                                    openComposerContext(
                                                                        selectedThread.id,
                                                                        selectedThread.projectId,
                                                                    )
                                                                },
                                                                onRemoveContext = {
                                                                    model.removeComposerContext(
                                                                        selectedThread.id,
                                                                        it,
                                                                    )
                                                                },
                                                                onCopyContext = {
                                                                    model.copyComposerContext(
                                                                        selectedThread.id
                                                                    )
                                                                },
                                                                onPasteContext = {
                                                                    model.pasteComposerContext(
                                                                        selectedThread.id
                                                                    )
                                                                },
                                                                modifier = Modifier.weight(1f),
                                                            )
                                                        }
                                                    }
                                                } else {
                                                    Box(
                                                        Modifier.fillMaxSize(),
                                                        contentAlignment = Alignment.Center,
                                                    ) {
                                                        Column(
                                                            horizontalAlignment =
                                                                Alignment.CenterHorizontally,
                                                            verticalArrangement =
                                                                Arrangement.spacedBy(12.dp),
                                                        ) {
                                                            Text(
                                                                "Your workspace, wherever you are.",
                                                                style =
                                                                    MaterialTheme.typography
                                                                        .headlineSmall,
                                                            )
                                                            Text(
                                                                "Open a conversation or start something new.",
                                                                color =
                                                                    MaterialTheme.colorScheme
                                                                        .onSurfaceVariant,
                                                            )
                                                            Button(
                                                                onClick = { startNewTask() },
                                                                enabled = canOperate,
                                                            ) {
                                                                Text("New task")
                                                            }
                                                        }
                                                    }
                                                }
                                            },
                                        )
                                }
                            }
                            SnackbarHost(
                                snackbar,
                                Modifier.align(Alignment.BottomCenter).padding(16.dp),
                            )
                        }
                    }
                }
            }
        }
        contextTarget?.let { target ->
            ComposerContextPicker(
                model.repository,
                repository.projects.find { it.id == target.projectId },
                repository.threads.find { it.id == target.threadId },
                onAdd = { selection ->
                    if (
                        selection.connectionId == target.connectionId &&
                            selection.ownerThreadId == target.threadId
                    )
                        model.insertComposerContext(selection)
                    contextTargetJson = null
                },
                onDismiss = { contextTargetJson = null },
            )
        }
        if (commandsVisible)
            CommandPalette(
                listOf(
                    AppCommand("new", "New task", "Ctrl/Cmd+N", canOperate) { startNewTask() },
                    AppCommand("chats", "Open chats") { screen = AppRoute.Workspace },
                    AppCommand("tools", "Files, Git and pull requests", enabled = connected) {
                        screen = AppRoute.Tools
                    },
                    AppCommand(
                        "terminal",
                        "Open terminal",
                        enabled = selectedThread != null && "terminal:read" in repository.scopes,
                    ) {
                        terminalId = "term-1"
                        screen = AppRoute.Terminal
                    },
                    AppCommand(
                        "browser",
                        "Open browser preview",
                        enabled = selectedThread != null && connected,
                    ) {
                        screen = AppRoute.Browser
                    },
                    AppCommand(
                        "device",
                        "Open device preview",
                        enabled = selectedThread != null && connected,
                    ) {
                        screen = AppRoute.Device
                    },
                    AppCommand(
                        "history",
                        "Conversation history",
                        enabled = selectedThread != null,
                    ) {
                        screen = AppRoute.History
                    },
                    AppCommand(
                        "search-history",
                        "Find in chat",
                        enabled =
                            connected &&
                                selectedThread != null &&
                                "orchestration:read" in repository.scopes,
                    ) {
                        screen = AppRoute.HistorySearch
                    },
                    AppCommand(
                        "stop",
                        "Stop current agent",
                        enabled = canOperate && selectedThread?.isWorking() == true,
                    ) {
                        selectedThread?.let { model.stopThread(it.id) }
                    },
                    AppCommand("settings", "Open settings", "Ctrl/Cmd+,") { screen = AppRoute.Settings },
                    AppCommand("connect", "T3 Connect") { screen = AppRoute.Cloud },
                    AppCommand("notifications", "Notifications and widget") {
                        screen = AppRoute.Notifications
                    },
                    AppCommand("usage", "Usage and subscription limits") {
                        screen = AppRoute.UsageDetails
                    },
                    AppCommand("shares", "Shared drafts") { screen = AppRoute.Shares },
                    AppCommand("clone", "Clone or create a project", enabled = connected) {
                        screen = AppRoute.ProjectOnboarding
                    },
                ),
                onDismiss = { commandsVisible = false },
            )
    }
  }
    }

/** What the desktop is called in the UI: its saved name, else its host name. */
internal fun hostLabel(connection: SavedConnection): String =
    connection.label?.takeIf { it.isNotBlank() }
        ?: runCatching { java.net.URI(connection.baseUrl).host }.getOrNull()?.takeIf { it.isNotBlank() }
        ?: "desktop"

internal fun hostAddress(connection: SavedConnection): String? =
    runCatching {
            val uri = java.net.URI(connection.baseUrl)
            uri.host?.let { host -> if (uri.port > 0) "$host:${uri.port}" else host }
        }
        .getOrNull()
