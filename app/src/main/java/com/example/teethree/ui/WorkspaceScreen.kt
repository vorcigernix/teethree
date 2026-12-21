package com.example.teethree.ui

import androidx.compose.material.icons.outlined.Schedule
import com.example.teethree.data.waitingOn
import com.example.teethree.data.withSubagentRequests
import com.example.teethree.data.subagentsRunning
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.saveable.Saver
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.semantics.Role
import com.example.teethree.data.BulkThreadAction
import com.example.teethree.data.BulkThreadPlan
import com.example.teethree.data.GroupedRow
import com.example.teethree.data.hidePressure
import com.example.teethree.data.hostPressure
import com.example.teethree.data.shownPressureWarnings
import com.example.teethree.data.ThreadGroup
import com.example.teethree.data.groupedRows
import com.example.teethree.data.listedThreadGroups
import com.example.teethree.data.threadGroupsOn
import com.example.teethree.data.bool
import com.example.teethree.data.bulkThreadPlan
import com.example.teethree.data.threadSnoozeChoices
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.unit.IntOffset
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import kotlinx.coroutines.launch
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.lazy.rememberLazyListState
import com.example.teethree.ui.adaptive.AdaptiveAlertDialog as AlertDialog
import com.example.teethree.data.activityLabel
import com.example.teethree.data.completedSinceVisit
import com.example.teethree.data.failed
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.teethree.data.T3Project
import com.example.teethree.data.T3Thread
import com.example.teethree.data.RuntimeRequest
import com.example.teethree.data.isWorking
import com.example.teethree.data.WorkspaceEnvironmentPhase
import com.example.teethree.data.WorkspaceEnvironmentShell
import com.example.teethree.data.WorkspaceProjectRef
import com.example.teethree.data.WorkspaceThreadRef
import com.example.teethree.data.groupWorkspaceProjects
import com.example.teethree.data.hiddenThreadIds
import com.example.teethree.data.nullableString
import com.example.teethree.data.obj
import com.example.teethree.data.parsedInstant
import com.example.teethree.data.threadIsListed
import com.example.teethree.data.threadSnoozed
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.delay
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

private enum class ChatFilter { All, Inbox, CatchUp, Bookmarks }

private data class EnvironmentThreadItem(
    val ref: WorkspaceThreadRef,
    val projectRef: WorkspaceProjectRef,
    val thread: T3Thread,
    val projectTitle: String,
    val environmentLabel: String,
    val phase: WorkspaceEnvironmentPhase,
)

@Composable
fun WorkspaceScreen(
    projects: List<T3Project>,
    threads: List<T3Thread>,
    connectionLabel: String,
    isConnected: Boolean,
    loading: Boolean,
    error: String?,
    showArchived: Boolean,
    onShowArchivedChange: (Boolean) -> Unit,
    onThreadOpen: (T3Thread) -> Unit,
    onNewThread: () -> Unit,
    onSettings: () -> Unit,
    onConnect: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    onReviewRequests: ((List<WorkspaceThreadRef>) -> Unit)? = null,
    openProjectGroup: String? = null,
    openInbox: Boolean = false,
    openCatchUp: Boolean = false,
    onCommandHandled: () -> Unit = {},
    bookmarks: Set<String> = emptySet(),
    canCreateThread: Boolean = true,
    onAddProject: () -> Unit = {},
    onTools: () -> Unit = {},
    selectedThreadId: String? = null,
    showNavigationActions: Boolean = true,
    onOpenNavigation: (() -> Unit)? = null,
    bottomComposer: (@Composable (T3Project?) -> Unit)? = null,
    compactLayout: Boolean = true,
    projectGrouping: String = "repository",
    serverConfig: JsonObject? = null,
    environments: List<WorkspaceEnvironmentShell>? = null,
    selectedConnectionId: String? = null,
    onEnvironmentThreadOpen: ((WorkspaceThreadRef) -> Unit)? = null,
    bottomEnvironmentComposer: (@Composable (WorkspaceProjectRef?) -> Unit)? = null,
    onEnvironmentNewThread: ((WorkspaceProjectRef?) -> Unit)? = null,
    canSettle: (WorkspaceThreadRef) -> Boolean = { false },
    onSetSettled: (WorkspaceThreadRef, T3Thread, Boolean) -> Unit = { _, _, _ -> },
    /** Pending requests of waiting threads on [selectedConnectionId], by thread id. */
    listRequests: Map<String, RuntimeRequest> = emptyMap(),
    /** Thread ids whose answer from the list is on its way. */
    answeringThreadIds: Set<String> = emptySet(),
    onListRespond: ((WorkspaceThreadRef, RuntimeRequest, String) -> Unit)? = null,
    /**
     * One action on several chats picked together. Only chats [canSettle] allows can be picked:
     * those on the active connection, where commands go.
     */
    onBulk: ((BulkThreadAction, List<WorkspaceThreadRef>, Instant?) -> Unit)? = null,
    /** Moves chats into a group, or out of theirs with null. */
    onGroup: ((List<WorkspaceThreadRef>, ThreadGroup?) -> Unit)? = null,
    /** Renames a group, or breaks it up with a null name. */
    onEditGroup: ((ThreadGroup, String?) -> Unit)? = null,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var searchVisible by rememberSaveable { mutableStateOf(false) }
    var projectGroupKey by rememberSaveable { mutableStateOf<String?>(null) }
    var showSnoozed by rememberSaveable { mutableStateOf(false) }
    var filter by rememberSaveable { mutableStateOf(ChatFilter.All) }
    val inbox = filter == ChatFilter.Inbox
    val catchUp = filter == ChatFilter.CatchUp
    val savedOnly = filter == ChatFilter.Bookmarks
    fun chooseFilter(next: ChatFilter) {
        filter = if (next == filter) ChatFilter.All else next
        projectGroupKey = null
    }
    var settledTab by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(openInbox, openCatchUp, openProjectGroup) {
        if (openInbox || openCatchUp || openProjectGroup != null) {
            filter = when {
                openInbox -> ChatFilter.Inbox
                openCatchUp -> ChatFilter.CatchUp
                else -> ChatFilter.All
            }
            settledTab = false
            showSnoozed = false
            query = ""
            projectGroupKey = openProjectGroup
            onCommandHandled()
        }
    }
    var confirmSettle by remember { mutableStateOf(false) }
    val list = rememberLazyListState()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    // A swipe moves the row at once; the server's answer then replaces the guess.
    val settleGuesses = remember { mutableStateMapOf<String, Boolean>() }
    // Bumped on every settle and Undo, so a returning row gets a fresh, unswiped state.
    val swipeGenerations = remember { mutableStateMapOf<String, Int>() }
    var menuOpen by remember { mutableStateOf(false) }
    // Chats picked to act on together; null when the list isn't selecting.
    var selection by rememberSaveable(stateSaver = SelectionSaver) { mutableStateOf<Set<String>?>(null) }
    var bulkSnoozing by remember { mutableStateOf(false) }
    var confirmBulkDelete by remember { mutableStateOf(false) }
    // Groups folded or opened against how their part of the list starts.
    var groupToggles by rememberSaveable(stateSaver = GroupTogglesSaver) { mutableStateOf(emptySet<String>()) }
    var groupPicker by remember { mutableStateOf(false) }
    var renamingGroup by remember { mutableStateOf<ThreadGroup?>(null) }
    var ungroupingGroup by remember { mutableStateOf<ThreadGroup?>(null) }
    val context = LocalContext.current
    val pressureStore = remember(context) { PressureDismissalStore(context) }
    var pressureHides by remember(pressureStore) { mutableStateOf(pressureStore.read()) }
    // A timed hide runs out on its own: the notice looks again each minute.
    val minute by produceState(Instant.now()) {
        while (true) {
            delay(60_000)
            value = Instant.now()
        }
    }
    val sources =
        environments
            ?: listOf(
                WorkspaceEnvironmentShell(
                    selectedConnectionId.orEmpty(),
                    serverConfig?.obj("environment")?.nullableString("environmentId"),
                    connectionLabel,
                    if (isConnected) WorkspaceEnvironmentPhase.Live
                    else if (loading) WorkspaceEnvironmentPhase.Connecting
                    else WorkspaceEnvironmentPhase.Disconnected,
                    projects,
                    threads,
                    serverConfig = serverConfig,
                    error = error,
                    shellReady = !loading,
                )
            )
    val projectsByRef =
        remember(sources) {
            sources
                .flatMap { source ->
                    source.projects.map {
                        WorkspaceProjectRef(source.connectionId, source.environmentId, it.id) to it
                    }
                }
                .toMap()
        }
    val projectGroups =
        remember(sources, projectGrouping, showArchived) {
            groupWorkspaceProjects(sources, projectGrouping).filter { showArchived || !it.archived }
        }
    val selectedGroup = projectGroups.find { it.key == projectGroupKey }
    val selectedProjectRef = selectedGroup?.representative
    val selectedProject = selectedProjectRef?.let(projectsByRef::get)
    val defaultProjectRef =
        selectedProjectRef
            ?: sources
                .sortedBy { it.connectionId != selectedConnectionId }
                .firstNotNullOfOrNull { source ->
                    source.projects
                        .firstOrNull { !it.archived }
                        ?.let {
                            WorkspaceProjectRef(source.connectionId, source.environmentId, it.id)
                        }
                }
    val allThreads = sources.flatMap { it.threads }
    val canCreateAtDestination =
        if (environments == null) isConnected && canCreateThread
        else
            sources
                .find { it.connectionId == defaultProjectRef?.connectionId }
                ?.let {
                    it.phase == WorkspaceEnvironmentPhase.Live &&
                        "orchestration:operate" in it.scopes
                } == true
    var lifecycleNow by remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(allThreads, lifecycleNow) {
        val current = Instant.now()
        val next =
            allThreads
                .mapNotNull { parsedInstant(it.snoozedUntil) }
                .filter { it.isAfter(current) }
                .minOrNull()
        if (next != null) {
            delay(Duration.between(current, next).toMillis())
            lifecycleNow = Instant.now()
        }
    }
    val hiddenIds =
        remember(sources) {
            sources.associate { it.connectionId to hiddenThreadIds(it.threads, it.serverConfig) }
        }
    val visibleThreads =
        remember(
            sources,
            projectsByRef,
            selectedGroup,
            query,
            showArchived,
            showSnoozed,
            hiddenIds,
            lifecycleNow,
        ) {
            sources
                .flatMap { source ->
                    // A parent whose subagent has stopped to ask you something needs you itself.
                    source.threads.withSubagentRequests().mapNotNull { thread ->
                        val projectRef =
                            WorkspaceProjectRef(
                                source.connectionId,
                                source.environmentId,
                                thread.projectId,
                            )
                        val projectTitle = projectsByRef[projectRef]?.title ?: "Project"
                        if (
                            threadIsListed(thread) &&
                                thread.id !in hiddenIds[source.connectionId].orEmpty() &&
                                thread.archived == showArchived &&
                                (showArchived ||
                                    threadSnoozed(thread, lifecycleNow) == showSnoozed) &&
                                (selectedGroup == null || projectRef in selectedGroup.members) &&
                                (query.isBlank() ||
                                    thread.title.contains(query, true) ||
                                    thread.preview.contains(query, true) ||
                                    projectTitle.contains(query, true) ||
                                    source.label.contains(query, true))
                        )
                            EnvironmentThreadItem(
                                WorkspaceThreadRef(
                                    source.connectionId,
                                    source.environmentId,
                                    thread.id,
                                ),
                                projectRef,
                                thread,
                                projectTitle,
                                source.label,
                                source.phase,
                            )
                        else null
                    }
                }
                .sortedWith(
                    compareByDescending<EnvironmentThreadItem> { it.thread.pinned }
                        .thenBy { it.thread.settled }
                        .thenByDescending { it.thread.updatedAt }
                )
        }
    fun settleKey(ref: WorkspaceThreadRef) = "${ref.connectionId}:${ref.threadId}"
    SideEffect {
        visibleThreads.forEach { row ->
            val key = settleKey(row.ref)
            if (settleGuesses[key] == row.thread.settled) settleGuesses.remove(key)
        }
    }
    fun EnvironmentThreadItem.isSettled() =
        !thread.needsAttention &&
            !thread.isWorking() &&
            (settleGuesses[settleKey(ref)] ?: thread.settled)
    val current = visibleThreads.filterNot { it.isSettled() }
    val settled = visibleThreads.filter { it.isSettled() }
    val waitingRows = current.filter { it.thread.needsAttention }
    val completed = current.filter {
        // Settling ends a pull request watch, so "settle completed" leaves a watching chat alone.
        it.thread.status == "completed" && !it.thread.isWorking() && it.thread.waitingOn() == null &&
            !it.thread.needsAttention &&
            !it.thread.pinned && canSettle(it.ref)
    }
    val finished = current.filter { !it.thread.needsAttention && it.thread.completedSinceVisit() }
    val running = current.filter { !it.thread.needsAttention && it.thread.isWorking() }
    val searching = query.isNotBlank()
    val sections =
        if (showArchived) listOf("" to visibleThreads)
        else if (searching) listOf("Current" to current, "Settled" to settled)
        else if (savedOnly) listOf("Bookmarks" to visibleThreads.filter { settleKey(it.ref) in bookmarks })
        else if (inbox) listOf("Needs you" to waitingRows)
        else if (catchUp) listOf(
            "Needs you" to waitingRows,
            "Finished since last viewed" to finished,
            "Running" to running,
        )
        else if (settledTab) listOf("" to settled)
        else
            listOf(
                "Needs you" to current.filter { it.thread.needsAttention },
                "Running" to running,
                "Earlier" to current.filter { !it.thread.needsAttention && !it.thread.isWorking() },
            )
    fun setSettled(row: EnvironmentThreadItem, target: Boolean) {
        val key = settleKey(row.ref)
        swipeGenerations[key] = (swipeGenerations[key] ?: 0) + 1
        settleGuesses[key] = target
        onSetSettled(row.ref, row.thread, target)
        scope.launch {
            // If the desktop never confirms (say the request failed), drop the guess.
            launch {
                delay(15_000)
                if (settleGuesses[key] == target) settleGuesses.remove(key)
            }
            snackbar.currentSnackbarData?.dismiss()
            val result =
                snackbar.showSnackbar(
                    if (target) "Chat settled" else "Moved back to Current",
                    actionLabel = "Undo",
                    duration = SnackbarDuration.Short,
                )
            if (result == SnackbarResult.ActionPerformed) {
                swipeGenerations[key] = (swipeGenerations[key] ?: 0) + 1
                settleGuesses[key] = !target
                onSetSettled(row.ref, row.thread, !target)
            }
        }
    }
    val activeConfig = sources.find { it.connectionId == selectedConnectionId }?.serverConfig ?: serverConfig
    val snoozing = activeConfig?.obj("environment")?.obj("capabilities")?.bool("threadSnooze") == true
    // A machine's last reading is stale once it disconnects, so only live machines warn.
    val strained =
        sources
            .filter { it.phase == WorkspaceEnvironmentPhase.Live }
            .mapNotNull { source ->
                val pressure = hostPressure(source.serverConfig) ?: return@mapNotNull null
                val environmentId = source.environmentId ?: source.connectionId
                val kinds = shownPressureWarnings(pressureHides, environmentId, pressure, minute)
                if (kinds.isEmpty()) null
                else StrainedMachine(source.connectionId, environmentId, source.label, pressure, kinds)
            }
    // Machines whose Thread groups setting is on; elsewhere a chat lists as if in no group.
    val groupsOn =
        remember(sources) { sources.filter { threadGroupsOn(it.serverConfig) }.mapTo(hashSetOf()) { it.connectionId } }
    // Settled and snoozed chats are set aside, so their groups start folded.
    fun groupParked(heading: String) = heading == "Settled" || (heading == "" && settledTab) || showSnoozed
    fun groupToggleKey(heading: String, groupId: String) = if (groupParked(heading)) "parked:$groupId" else groupId
    // Needs you and Running stay in the order things happen: only resting chats gather in groups.
    fun groupsListIn(heading: String) =
        !showArchived && (heading == "Earlier" || heading == "Current" || heading == "Settled" || (heading == "" && settledTab))
    val layouts =
        sections.map { (heading, rows) ->
            if (groupsOn.isEmpty() || !groupsListIn(heading)) rows.map { GroupedRow.Item(it, null) }
            else
                groupedRows(
                    rows,
                    groupOf = { row -> row.thread.group?.takeIf { row.ref.connectionId in groupsOn } },
                    collapsed = { group -> (groupToggleKey(heading, group.id) in groupToggles) != groupParked(heading) },
                    keep = { row ->
                        row.thread.id == selectedThreadId &&
                            (selectedConnectionId == null || row.ref.connectionId == selectedConnectionId)
                    },
                )
        }
    // Only what the list shows can be picked: a folded group's chats aren't.
    val selectableRows =
        if (onBulk == null) emptyList()
        else
            layouts
                .flatMap { entries -> entries.mapNotNull { (it as? GroupedRow.Item)?.row } }
                .filter { canSettle(it.ref) }
                .distinctBy { settleKey(it.ref) }
    val selectedRows = selection?.let { keys -> selectableRows.filter { settleKey(it.ref) in keys } }.orEmpty()
    val bulkPlan =
        remember(selectedRows, snoozing, lifecycleNow) {
            bulkThreadPlan(selectedRows.map { it.thread }, Instant.now(), snoozing)
        }
    BackHandler(enabled = selection != null) { selection = null }
    fun settleMany(rows: List<EnvironmentThreadItem>, target: Boolean) {
        val bulk = onBulk ?: return
        fun guess(value: Boolean) = rows.forEach { row ->
            val key = settleKey(row.ref)
            swipeGenerations[key] = (swipeGenerations[key] ?: 0) + 1
            settleGuesses[key] = value
        }
        guess(target)
        bulk(if (target) BulkThreadAction.Settle else BulkThreadAction.Unsettle, rows.map { it.ref }, null)
        scope.launch {
            launch {
                delay(15_000)
                rows.forEach { row ->
                    val key = settleKey(row.ref)
                    if (settleGuesses[key] == target) settleGuesses.remove(key)
                }
            }
            snackbar.currentSnackbarData?.dismiss()
            val result =
                snackbar.showSnackbar(
                    if (target) "${chatCount(rows.size)} settled"
                    else "${chatCount(rows.size)} moved back to Current",
                    actionLabel = "Undo",
                    duration = SnackbarDuration.Short,
                )
            if (result == SnackbarResult.ActionPerformed) {
                guess(!target)
                bulk(if (target) BulkThreadAction.Unsettle else BulkThreadAction.Settle, rows.map { it.ref }, null)
            }
        }
    }
    fun runBulk(action: BulkThreadAction, until: Instant? = null) {
        val bulk = onBulk ?: return
        val ids = bulkPlan.targets(action).mapTo(hashSetOf()) { it.id }
        val rows = selectedRows.filter { it.thread.id in ids }
        if (rows.isEmpty()) return
        selection = null
        val refs = rows.map { it.ref }
        when (action) {
            BulkThreadAction.Settle, BulkThreadAction.Unsettle ->
                settleMany(rows, action == BulkThreadAction.Settle)
            BulkThreadAction.Archive -> {
                bulk(action, refs, null)
                scope.launch {
                    snackbar.currentSnackbarData?.dismiss()
                    val result =
                        snackbar.showSnackbar(
                            "${chatCount(rows.size)} archived",
                            actionLabel = "Undo",
                            duration = SnackbarDuration.Short,
                        )
                    if (result == SnackbarResult.ActionPerformed) bulk(BulkThreadAction.Unarchive, refs, null)
                }
            }
            else -> bulk(action, refs, until)
        }
    }
    fun groupSelected(group: ThreadGroup?) {
        val move = onGroup ?: return
        val rows = selectedRows.filter { if (group == null) it.thread.group != null else it.thread.group != group }
        selection = null
        if (rows.isNotEmpty()) move(rows.map { it.ref }, group)
    }
    val groupedThreads = sources.filter { it.connectionId in groupsOn }.flatMap { it.threads }
    if (groupPicker)
        GroupPickerSheet(
            groups = listedThreadGroups(groupedThreads),
            title =
                (if (selectedRows.isNotEmpty() && selectedRows.all { it.thread.group != null }) "Move " else "Add ") +
                    chatCount(selectedRows.size) + " to a group",
            counts = groupedThreads.mapNotNull { it.group?.id }.groupingBy { it }.eachCount(),
            onJoin = { group ->
                groupPicker = false
                groupSelected(group)
            },
            onDismiss = { groupPicker = false },
        )
    renamingGroup?.let { group ->
        GroupRenameSheet(
            group,
            onRename = { name ->
                renamingGroup = null
                onEditGroup?.invoke(group, name)
            },
            onDismiss = { renamingGroup = null },
        )
    }
    ungroupingGroup?.let { group ->
        GroupUngroupSheet(
            group,
            count = groupedThreads.count { it.group?.id == group.id }.takeIf { it > 0 },
            onUngroup = {
                ungroupingGroup = null
                onEditGroup?.invoke(group, null)
            },
            onDismiss = { ungroupingGroup = null },
        )
    }
    if (bulkSnoozing) AlertDialog(
        onDismissRequest = { bulkSnoozing = false },
        title = { Text("Snooze ${chatCount(bulkPlan.targets(BulkThreadAction.Snooze).size).lowercase()}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                threadSnoozeChoices(activeConfig, Instant.now()).forEach { choice ->
                    TextButton(onClick = {
                        bulkSnoozing = false
                        runBulk(BulkThreadAction.Snooze, choice.until)
                    }) { Text(choice.label) }
                }
            }
        },
        confirmButton = { TextButton(onClick = { bulkSnoozing = false }) { Text("Cancel") } },
    )
    if (confirmBulkDelete) {
        val count = bulkPlan.targets(BulkThreadAction.Delete).size
        AlertDialog(
            onDismissRequest = { confirmBulkDelete = false },
            title = { Text(if (count == 1) "Delete this chat?" else "Delete $count chats?") },
            text = {
                Text(
                    (if (count == 1) "It's" else "They're") +
                        " removed from the desktop and every device. This can't be undone."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmBulkDelete = false
                    runBulk(BulkThreadAction.Delete)
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmBulkDelete = false }) { Text("Cancel") } },
        )
    }
    if (confirmSettle) AlertDialog(
        onDismissRequest = { confirmSettle = false },
        title = { Text("Settle ${completed.size} completed chats?") },
        text = { Text("Only unpinned completed chats in this view will move to Settled.") },
        confirmButton = { TextButton(onClick = {
            confirmSettle = false
            completed.forEach { onSetSettled(it.ref, it.thread, true) }
        }) { Text("Settle") } },
        dismissButton = { TextButton(onClick = { confirmSettle = false }) { Text("Cancel") } },
    )
    val listKey = listOf(query, settledTab, projectGroupKey, filter, showArchived, showSnoozed)
    var previousList by remember { mutableStateOf(listKey) }
    LaunchedEffect(listKey) {
        if (listKey != previousList) {
            list.scrollToItem(0)
            // Another view shows other chats: what was picked here isn't on screen any more.
            selection = null
        }
        previousList = listKey
    }
    val ambient = rememberAmbientStage()
    CompositionLocalProvider(LocalAmbientStage provides ambient) {
    Box(modifier) {
    // Live cards light the screen from one layer behind the header and the list.
    AmbientBackdrop(ambient, MaterialTheme.colorScheme.background, Modifier.matchParentSize())
    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            Surface(color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface) {
                Column(Modifier.statusBarsPadding()) {
                    if (selection != null)
                        Row(
                            Modifier.fillMaxWidth().height(68.dp).padding(end = 8.dp).testTag("selection-header"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(onClick = { selection = null }) {
                                Icon(Icons.Outlined.Close, "Stop selecting")
                            }
                            Text(
                                if (selectedRows.isEmpty()) "Select chats" else "${selectedRows.size} selected",
                                Modifier.weight(1f).padding(start = 4.dp),
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Medium),
                            )
                            val everything = selectableRows.isNotEmpty() && selectedRows.size == selectableRows.size
                            TextButton(
                                onClick = {
                                    selection =
                                        if (everything) emptySet()
                                        else selectableRows.mapTo(linkedSetOf()) { settleKey(it.ref) }
                                },
                                enabled = selectableRows.isNotEmpty(),
                            ) {
                                Text(if (everything) "Select none" else "Select all")
                            }
                        }
                    else
                    Row(
                        Modifier.fillMaxWidth().height(68.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (onOpenNavigation != null)
                            IconButton(onClick = onOpenNavigation) {
                                Icon(Icons.Outlined.Menu, "Open navigation")
                            }
                        Box(Modifier.padding(start = if (onOpenNavigation == null) 20.dp else 0.dp, end = 12.dp)) {
                            AgentMark(32.dp)
                        }
                        Column(
                            Modifier.weight(1f)
                        ) {
                            Text(
                                when {
                                    showArchived -> "Archived"
                                    showSnoozed -> "Snoozed"
                                    else -> "Chats"
                                },
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontWeight = FontWeight.Medium,
                                    letterSpacing = (-0.4).sp,
                                    lineHeight = 29.sp,
                                ),
                            )
                            // "Connecting to devbox…" sits where the subtitle goes, then gives way.
                            ConnectionStatusLine {
                                val live = isConnected && !showArchived && !showSnoozed && !searching &&
                                    (waitingRows.isNotEmpty() || running.isNotEmpty())
                                val summary = when {
                                    catchUp && !showArchived && !searching ->
                                        "${waitingRows.size} waiting · ${finished.size} finished · ${running.size} running"
                                    live -> listOfNotNull(
                                        waitingRows.size.takeIf { it > 0 }?.let { "$it needs you" },
                                        running.size.takeIf { it > 0 }?.let { "$it running" },
                                    ).joinToString(" · ")
                                    visibleThreads.size == 1 -> "1 conversation"
                                    else -> "${visibleThreads.size} conversations"
                                }
                                Text(
                                    summary,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    // The summary doubles as the way in: requests first, else catch up.
                                    modifier = if (live && filter == ChatFilter.All && selectedGroup == null)
                                        Modifier.testTag("agent-overview").clickable {
                                            chooseFilter(if (waitingRows.isNotEmpty()) ChatFilter.Inbox else ChatFilter.CatchUp)
                                        }
                                    else Modifier,
                                )
                            }
                        }
                        if (compactLayout)
                            IconButton(onClick = { searchVisible = !searchVisible }) {
                                Icon(Icons.Outlined.Search, "Search chats")
                            }
                        val link = LocalLink.current
                        if (link != null)
                            HostIndicator(
                                onClick = { if (link.phase.offline) link.help() else onConnect() }
                            )
                        else
                            IconButton(onClick = onConnect) {
                                Icon(
                                    Icons.Outlined.CloudQueue,
                                    "Connections: $connectionLabel. ${if (loading) "Connecting" else if (isConnected) "Connected" else "Disconnected"}",
                                )
                            }
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(Icons.Outlined.MoreHoriz, "Chat list options")
                            }
                            DropdownMenu(
                                expanded = menuOpen,
                                onDismissRequest = { menuOpen = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text("New task") },
                                    enabled = canCreateAtDestination,
                                    onClick = {
                                        menuOpen = false
                                        if (onEnvironmentNewThread != null)
                                            onEnvironmentNewThread(defaultProjectRef)
                                        else onNewThread()
                                    },
                                )
                                if (onBulk != null)
                                    DropdownMenuItem(
                                        text = { Text("Select chats") },
                                        enabled = selectableRows.isNotEmpty(),
                                        onClick = {
                                            menuOpen = false
                                            selection = emptySet()
                                        },
                                    )
                                if (!showArchived && !settledTab && filter == ChatFilter.All && !searching && completed.isNotEmpty())
                                    DropdownMenuItem(
                                        text = { Text("Settle completed (${completed.size})") },
                                        onClick = { menuOpen = false; confirmSettle = true },
                                    )
                                DropdownMenuItem(
                                    text = { Text("Add project") },
                                    enabled = isConnected && canCreateThread,
                                    onClick = {
                                        menuOpen = false
                                        onAddProject()
                                    },
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (showArchived) "Show active chats"
                                            else "Show archived chats"
                                        )
                                    },
                                    onClick = {
                                        menuOpen = false
                                        onShowArchivedChange(!showArchived)
                                    },
                                )
                                if (!showArchived)
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                if (showSnoozed) "Show unsnoozed chats"
                                                else "Show snoozed chats"
                                            )
                                        },
                                        onClick = {
                                            menuOpen = false
                                            filter = ChatFilter.All
                                            showSnoozed = !showSnoozed
                                        },
                                    )
                                DropdownMenuItem(
                                    text = { Text("Reconnect") },
                                    enabled = !loading,
                                    onClick = {
                                        menuOpen = false
                                        onRefresh()
                                    },
                                )
                                if (showNavigationActions) {
                                    DropdownMenuItem(
                                        text = { Text("Files, Git, and pull requests") },
                                        enabled = isConnected,
                                        onClick = {
                                            menuOpen = false
                                            onTools()
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Settings") },
                                        onClick = {
                                            menuOpen = false
                                            onSettings()
                                        },
                                    )
                                }
                            }
                        }
                    }
                    if (!compactLayout || searchVisible || query.isNotBlank())
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            modifier =
                                Modifier.fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp),
                            placeholder = { Text("Search chats") },
                            singleLine = true,
                            trailingIcon = {
                                IconButton(
                                    onClick = {
                                        query = ""
                                        searchVisible = false
                                    }
                                ) {
                                    Icon(Icons.Outlined.Close, "Close search")
                                }
                            },
                            shape = RoundedCornerShape(18.dp),
                        )
                    val chipColors = FilterChipDefaults.filterChipColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        selectedContainerColor = MaterialTheme.colorScheme.onSurface,
                        selectedLabelColor = MaterialTheme.colorScheme.surface,
                    )
                    val chipLine = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    @Composable
                    fun chipBorder(selected: Boolean) = if (selected) null else chipLine
                    @Composable
                    fun counted(label: String, count: Int, tint: Color, selected: Boolean) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(label)
                            if (count > 0) Text(
                                "$count",
                                color = if (selected) Color.Unspecified else tint,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item {
                            FilterChip(
                                shape = CircleShape, colors = chipColors,
                                border = chipBorder(selectedProject == null && filter == ChatFilter.All),
                                selected = selectedProject == null && filter == ChatFilter.All,
                                onClick = { chooseFilter(ChatFilter.All) },
                                label = { Text("All") },
                            )
                        }
                        if (!showArchived && !searching && !showSnoozed) {
                            item {
                                FilterChip(
                                    shape = CircleShape, colors = chipColors, border = chipBorder(inbox),
                                    selected = inbox,
                                    onClick = { chooseFilter(ChatFilter.Inbox) },
                                    label = { counted("Inbox", waitingRows.size, Energy.RoseInk, inbox) },
                                )
                            }
                            item {
                                FilterChip(
                                    shape = CircleShape, colors = chipColors, border = chipBorder(catchUp),
                                    selected = catchUp,
                                    onClick = { chooseFilter(ChatFilter.CatchUp) },
                                    label = { counted("Catch up", finished.size, Energy.CyanInk, catchUp) },
                                )
                            }
                            if (bookmarks.isNotEmpty() || savedOnly) item {
                                FilterChip(
                                    shape = CircleShape, colors = chipColors, border = chipBorder(savedOnly),
                                    selected = savedOnly,
                                    onClick = { chooseFilter(ChatFilter.Bookmarks) },
                                    label = { Text("Bookmarks") },
                                )
                            }
                        }
                        items(projectGroups, key = { it.key }) { group ->
                            FilterChip(
                                shape = CircleShape, colors = chipColors,
                                border = chipBorder(selectedGroup?.key == group.key),
                                selected = selectedGroup?.key == group.key,
                                onClick = {
                                    filter = ChatFilter.All
                                    projectGroupKey =
                                        if (selectedGroup?.key == group.key) null else group.key
                                },
                                label = { Text(group.label, maxLines = 1) },
                            )
                        }
                    }
                    if (settledTab && !showArchived && !searching && filter == ChatFilter.All)
                        Row(
                            Modifier.padding(start = 12.dp, top = 6.dp)
                                .clip(CircleShape)
                                .clickable { settledTab = false }
                                .testTag("tab-current")
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, null, Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Settled · ${settled.size}", style = MaterialTheme.typography.titleSmall)
                            Text("  Current · ${current.size}", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                }
            }
        },
        contentWindowInsets = WindowInsets(0),
    ) { insets ->
        // The project chip on the dock names where a new task goes, so no caption above it.
        val compact = LocalClientAppearance.current.compactChats
        val composer: (@Composable () -> Unit)? =
            if (
                compactLayout &&
                    !showArchived &&
                    (bottomComposer != null || bottomEnvironmentComposer != null)
            )
                ({
                    CompositionLocalProvider(
                        LocalCompactDock provides (compact || inbox || catchUp),
                        LocalDockScrolling provides list.isScrollInProgress,
                    ) {
                        if (bottomEnvironmentComposer != null)
                            bottomEnvironmentComposer(defaultProjectRef)
                        else bottomComposer?.invoke(selectedProject ?: projects.firstOrNull())
                    }
                })
            else null
        val dock: (@Composable () -> Unit)? =
            if (selection != null)
                ({
                    BulkActionBar(
                        bulkPlan,
                        archivedView = showArchived,
                        snoozing = snoozing,
                        onAddToGroup =
                            if (onGroup != null && !showArchived && selectedConnectionId.let { it == null || it in groupsOn } && threadGroupsOn(activeConfig))
                                ({ groupPicker = true })
                            else null,
                        onRemoveFromGroup =
                            if (onGroup != null && selectedRows.any { it.thread.group != null }) ({ groupSelected(null) })
                            else null,
                        onAction = { action ->
                            when (action) {
                                BulkThreadAction.Snooze -> bulkSnoozing = true
                                BulkThreadAction.Delete -> confirmBulkDelete = true
                                else -> runBulk(action)
                            }
                        },
                    )
                })
            else composer
        val link = LocalLink.current
        val linkTrouble = link != null && link.phase.offline
        val reducedMotion = rememberReducedMotion()
        // Threads that appeared since the last list we showed (e.g. started on the desktop while
        // this phone was away): they expand in with a fading tint. Filter changes don't count.
        val threadIds = threads.map { it.id }.toSet()
        var knownIds by remember { mutableStateOf<Set<String>?>(null) }
        val freshIds = remember { mutableStateMapOf<String, Unit>() }
        LaunchedEffect(threadIds) {
            knownIds?.let { known -> (threadIds - known).forEach { freshIds[it] = Unit } }
            knownIds = threadIds
            delay(1_000)
            freshIds.clear()
        }
        FloatingDockLayout(
            com.example.teethree.ui.adaptive.DockSlots.List,
            Modifier.fillMaxSize().padding(insets),
            dock = dock,
        ) { dockPadding ->
        LazyColumn(
            Modifier.fillMaxSize(),
            state = list,
            contentPadding =
                PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = 0.dp,
                    bottom =
                        (if (dock != null) dockPadding
                        else WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()) +
                            8.dp,
                ),
        ) {
            if (error != null && !linkTrouble)
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(18.dp),
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Text(
                                error,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier =
                                    Modifier.semantics {
                                        contentDescription = "Connection error: $error"
                                    },
                            )
                            TextButton(onClick = onRefresh, enabled = !loading) {
                                Text("Try again")
                            }
                        }
                    }
                }
            if (strained.isNotEmpty())
                item(key = "host-pressure") {
                    fun threadOf(machine: StrainedMachine, threadId: String) =
                        sources.find { it.connectionId == machine.connectionId }?.threads?.find { it.id == threadId }
                    HostPressureNotice(
                        strained,
                        threadTitle = { machine, threadId -> threadOf(machine, threadId)?.title?.ifBlank { "Untitled chat" } },
                        onOpenThread = { machine, threadId ->
                            val thread = threadOf(machine, threadId)
                            if (onEnvironmentThreadOpen != null)
                                onEnvironmentThreadOpen(
                                    WorkspaceThreadRef(
                                        machine.connectionId,
                                        sources.find { it.connectionId == machine.connectionId }?.environmentId,
                                        threadId,
                                    )
                                )
                            else thread?.let(onThreadOpen)
                        },
                        onHide = { hide ->
                            pressureHides =
                                hidePressure(
                                    pressureHides,
                                    strained.map { Triple(it.environmentId, it.pressure, it.kinds) },
                                    hide,
                                    Instant.now(),
                                )
                            pressureStore.save(pressureHides)
                        },
                    )
                }
            if (inbox && !searching && !showArchived && waitingRows.isNotEmpty() && onReviewRequests != null)
                item(key = "review-requests") {
                    FilledTonalButton(
                        onClick = { onReviewRequests(waitingRows.map { it.ref }) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Review in order · ${waitingRows.size}") }
                }
            sections.forEachIndexed { sectionIndex, (heading, rows) ->
                val entries = layouts[sectionIndex]
                // Groups with chats listed under them; the others close their card on the heading.
                val openGroups = entries.mapNotNullTo(hashSetOf()) { (it as? GroupedRow.Item)?.group?.id }
                // Earlier always shows when something is settled: its heading is the way there.
                if (rows.isNotEmpty() || (heading == "Earlier" && settled.isNotEmpty())) {
                    if (heading.isNotEmpty()) item(key = "section:$heading") {
                        Row(
                            Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 18.dp, bottom = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "$heading · ${rows.size}",
                                Modifier.weight(1f),
                                style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.2.sp),
                                color = MaterialTheme.colorScheme.outline,
                            )
                            if (heading == "Earlier" && !showArchived && !searching && filter == ChatFilter.All)
                                Row(
                                    Modifier.clip(CircleShape)
                                        .clickable { settledTab = true }
                                        .testTag("tab-settled")
                                        .padding(start = 6.dp, top = 2.dp, bottom = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("Settled · ${settled.size}", fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                        }
                    }
                    items(
                        entries,
                        key = { entry ->
                            when (entry) {
                                is GroupedRow.Heading -> "group:$heading:${entry.group.id}"
                                is GroupedRow.Item ->
                                    Json.encodeToString(listOf(entry.row.ref.connectionId, entry.row.ref.threadId))
                            }
                        },
                        contentType = { if (it is GroupedRow.Heading) "group" else "chat" },
                    ) { entry ->
                        val itemMotion =
                            if (reducedMotion) Modifier
                            else
                                Modifier.animateItem(
                                    fadeInSpec = tween(300),
                                    placementSpec =
                                        spring(
                                            stiffness = Spring.StiffnessMediumLow,
                                            visibilityThreshold = IntOffset.VisibilityThreshold,
                                        ),
                                    fadeOutSpec = tween(150),
                                )
                        if (entry is GroupedRow.Heading) {
                            val group = entry.group
                            val editable =
                                onEditGroup != null && rows.any { it.thread.group?.id == group.id && canSettle(it.ref) }
                            GroupHeadingRow(
                                entry,
                                open = group.id in openGroups,
                                onToggle = {
                                    val key = groupToggleKey(heading, group.id)
                                    groupToggles = if (key in groupToggles) groupToggles - key else groupToggles + key
                                },
                                onRename = if (editable) ({ renamingGroup = group }) else null,
                                onUngroup = if (editable) ({ ungroupingGroup = group }) else null,
                                modifier = itemMotion,
                            )
                            return@items
                        }
                        val member = entry as GroupedRow.Item
                        val row = member.row
                        val rowSettled = row.isSettled()
                        val swipeable =
                            selection == null && !showArchived && !row.thread.needsAttention &&
                                !row.thread.isWorking() && canSettle(row.ref)
                        val rowKey = settleKey(row.ref)
                        val selectable = onBulk != null && canSettle(row.ref)
                        GroupMemberFrame(member.group, member.last, itemMotion) {
                        SettleSwipe(
                            settled = rowSettled,
                            generation = swipeGenerations[settleKey(row.ref)] ?: 0,
                            enabled = swipeable,
                            onSettle = { setSettled(row, !rowSettled) },
                        ) {
                        val ownConnection = selectedConnectionId == null || row.ref.connectionId == selectedConnectionId
                        SelectableRow(
                            selecting = selection != null,
                            checked = selection?.contains(rowKey) == true,
                            enabled = selectable,
                            label = row.thread.title.ifBlank { "Untitled chat" },
                            onToggle = {
                                selection = selection?.let { if (rowKey in it) it - rowKey else it + rowKey }
                            },
                        ) {
                        WorkspaceThreadRow(
                            row.thread,
                            buildString {
                                append(row.projectTitle)
                                if (sources.size > 1) append(" · ${row.environmentLabel}")
                                if (row.phase != WorkspaceEnvironmentPhase.Live) append(" · Saved")
                            },
                            row.thread.id == selectedThreadId &&
                                (selectedConnectionId == null ||
                                    row.ref.connectionId == selectedConnectionId),
                            onClick = {
                                if (onEnvironmentThreadOpen != null)
                                    onEnvironmentThreadOpen(row.ref)
                                else onThreadOpen(row.thread)
                            },
                            fresh = row.thread.id in freshIds,
                            // A saved copy is not happening now: its cards hold still and dark.
                            live = row.phase == WorkspaceEnvironmentPhase.Live,
                            request = if (ownConnection && onListRespond != null) listRequests[row.thread.id] else null,
                            answering = ownConnection && row.thread.id in answeringThreadIds,
                            onRespond = { request, decision -> onListRespond?.invoke(row.ref, request, decision) },
                            onLongClick = if (selectable && selection == null) ({ selection = setOf(rowKey) }) else null,
                            grouped = member.group != null,
                            groupedLast = member.last,
                        )
                        }
                        }
                        }
                    }
                }
            }
            val tabEmpty = sections.all { it.second.isEmpty() }
            if (tabEmpty && visibleThreads.isNotEmpty() && query.isBlank())
                item(key = "tab-empty") {
                    Text(
                        if (savedOnly) "No bookmarked chats"
                        else if (inbox) "No outstanding requests"
                        else if (catchUp) "You’re caught up"
                        else if (settledTab) "Nothing settled yet. Swipe a finished chat to settle it."
                        else "All caught up",
                        Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
            if (visibleThreads.isEmpty())
                item {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        // Like the header's ring: turning only while a try is in flight.
                        if (loading && (link == null || rememberLinkAttempting()))
                            AuroSpinner(size = 28.dp, strokeWidth = 2.5.dp)
                        Text(
                            when {
                                loading -> "Connecting…"
                                query.isNotBlank() -> "No matching chats"
                                showArchived -> "No archived chats"
                                showSnoozed -> "No snoozed chats"
                                !isConnected -> "Connect to your workspace"
                                else -> "Your next idea starts here"
                            },
                            style = MaterialTheme.typography.titleMedium,
                        )
                        if (!isConnected && !loading)
                            FilledTonalButton(onClick = onConnect) { Text("Choose a connection") }
                    }
                }
        }
        SnackbarHost(
            snackbar,
            Modifier.align(Alignment.BottomCenter)
                .padding(
                    bottom =
                        if (dock != null) dockPadding
                        else WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                ),
        )
        // Layered over the top of the list, so it never pushes anything down.
        WaitingProgressLine(Modifier.align(Alignment.TopCenter).padding(horizontal = 20.dp))
        }
    }
    }
    }
}

@Composable
private fun WorkspaceThreadRow(
    thread: T3Thread,
    project: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fresh: Boolean = false,
    live: Boolean = true,
    request: RuntimeRequest? = null,
    answering: Boolean = false,
    onRespond: (RuntimeRequest, String) -> Unit = { _, _ -> },
    /** Starts picking chats to act on together, with this one picked. */
    onLongClick: (() -> Unit)? = null,
    /** Listed inside a group's card, [groupedLast] at its foot. */
    grouped: Boolean = false,
    groupedLast: Boolean = false,
) {
    when {
        thread.needsAttention ->
            NeedsYouCard(thread, project, onClick, modifier, live, request, answering, onRespond, onLongClick)
        thread.isWorking() -> RunningCard(thread, project, isSelected, live, onClick, modifier, onLongClick)
        else -> EarlierRow(thread, project, isSelected, live, onClick, modifier, fresh, onLongClick, grouped, groupedLast)
    }
}

/** A row's tap and long press: a long press starts picking chats. */
private fun Modifier.rowClicks(onClick: () -> Unit, onLongClick: (() -> Unit)?) =
    combinedClickable(
        onClick = onClick,
        onLongClick = onLongClick,
        onLongClickLabel = if (onLongClick != null) "Select" else null,
    )

/**
 * A request waiting on you: the one loud thing on the list, filled with rose resin. A plain
 * approval can be answered right here; anything that needs reading or typing opens the chat.
 */
@Composable
private fun NeedsYouCard(
    thread: T3Thread,
    project: String,
    onClick: () -> Unit,
    modifier: Modifier,
    live: Boolean,
    request: RuntimeRequest?,
    answering: Boolean,
    onRespond: (RuntimeRequest, String) -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val time = relativeThreadTime(thread.updatedAt)
    // Only a one-time allow without a warning is safe to give from a glance at the list.
    val allow = request?.options?.firstOrNull { it.decision == "accept" && it.warning == null }
    val deny = request?.options?.let { options ->
        options.firstOrNull { it.decision == "decline" } ?: options.firstOrNull { it.decision == "cancel" }
    }
    val inline = request != null && request.questions.isEmpty() && allow != null && deny != null
    val command = request?.takeIf { it.kind.contains("command") }?.prompt?.takeIf(String::isNotBlank)
    Column(
        modifier.fillMaxWidth()
            .padding(bottom = 10.dp)
            .auroFlow(
                Auro.Rose, cornerRadius = 30.dp,
                ambient = AmbientGlow(.82f, spread = .58f).takeIf { live },
            )
            .border(1.dp, RoseEdge, RoundedCornerShape(30.dp))
            .rowClicks(onClick, onLongClick)
            .padding(start = 20.dp, top = 16.dp, end = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    thread.title.ifBlank { "Untitled chat" },
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    if (time.isBlank()) project else "$project · asked $time ago",
                    color = Color.White.copy(alpha = .69f),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                Modifier.size(36.dp).clip(CircleShape).background(Color(0xA00B0C10))
                    .clickable(onClickLabel = "Open chat", onClick = onClick),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.AutoMirrored.Outlined.ArrowForward, "Open chat", Modifier.size(20.dp), tint = Color.White) }
        }
        val detail = command ?: request?.prompt?.takeIf { inline && it.isNotBlank() }
            ?: thread.preview.lineSequence().firstOrNull()?.takeIf(String::isNotBlank)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                if (command != null) "Wants to run" else thread.activityLabel(),
                color = Color.White.copy(alpha = .82f),
                fontSize = 13.sp,
            )
            if (detail != null)
                Text(
                    detail,
                    Modifier.weight(1f, fill = false)
                        .background(Color(0xB00B0C10), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    color = Color.White,
                    fontSize = 13.sp,
                    fontFamily = T3MonoFontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            @Composable
            fun pill(label: String, light: Boolean, enabled: Boolean, weight: Float, onTap: () -> Unit, check: Boolean = false) {
                Row(
                    Modifier.weight(weight).height(46.dp)
                        .clip(RoundedCornerShape(23.dp))
                        .background(if (light) Color.White.copy(alpha = if (enabled) 1f else .55f) else Color(0xA80B0C10))
                        .clickable(enabled = enabled, role = androidx.compose.ui.semantics.Role.Button, onClick = onTap),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val ink = if (light) Color(0xFF0B0C10) else Color.White
                    if (check) Icon(Icons.Outlined.Check, null, Modifier.padding(end = 6.dp).size(20.dp), tint = ink)
                    Text(label, color = ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            when {
                answering -> pill("Sending…", light = true, enabled = false, weight = 1f, onTap = {})
                inline -> {
                    pill(deny!!.label, light = false, enabled = true, weight = 1f, onTap = { onRespond(request!!, deny.decision) })
                    pill(allow!!.label, light = true, enabled = true, weight = 1f, check = true,
                        onTap = { onRespond(request!!, allow.decision) })
                }
                else -> pill(
                    if (request?.questions?.isNotEmpty() == true || thread.pendingRequestKind == "user_input") "Answer"
                    else "Review",
                    light = true, enabled = true, weight = 1f, onTap = onClick,
                )
            }
        }
    }
}

private val RoseEdge = Color(0x30FF7BA8)
private val RunningEdge = Color(0x18FFFFFF)

/**
 * A task the agent is working on right now: a dark card with a breath of moving light. It is the
 * quiet one; the request above it and the dock below carry the light that spills onto the screen.
 */
@Composable
private fun RunningCard(
    thread: T3Thread,
    project: String,
    isSelected: Boolean,
    live: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
    onLongClick: (() -> Unit)? = null,
) {
    val time = relativeThreadTime(thread.updatedAt)
    val shape = RoundedCornerShape(26.dp)
    Row(
        modifier.fillMaxWidth()
            .padding(bottom = 10.dp)
            // Its light moves while the work does, and holds still when all we have is a saved copy.
            .auroFlow(
                Auro.Running, cornerRadius = 26.dp, moving = live,
                shadowAlpha = .16f, shadowBlur = 12.dp, shadowOffset = 4.dp,
            )
            .border(1.dp, if (isSelected) Color.White.copy(alpha = .4f) else RunningEdge, shape)
            .rowClicks(onClick, onLongClick)
            .semantics { selected = isSelected }
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                thread.title.ifBlank { "Untitled chat" },
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            // With work handed off, the agent's last message can be minutes old: lead with who is busy.
            val agents = thread.subagentsRunning()
            val said = plainFirstLine(thread.preview)
            val step = when {
                agents > 0 -> listOfNotNull(subagentCount(agents), said).joinToString(" · ")
                said != null -> said
                else -> "${thread.activityLabel()} · $project"
            }
            SameSizeSwap(step) { text ->
                Text(text, fontSize = 13.sp, color = Color.White.copy(alpha = .75f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Text(time, fontSize = 12.sp, color = Color.White.copy(alpha = .63f))
    }
}

/** The first line of a message with something on it, without its Markdown marks. */
internal fun plainFirstLine(message: String): String? =
    message.lineSequence()
        .map { it.replace(MarkdownMarks, "").trim() }
        .firstOrNull { it.isNotEmpty() }

// Leading block marks, and emphasis marks; an underscore inside a word (test_math.py) is a letter.
private val MarkdownMarks = Regex("^\\s*(#{1,6}|[-*+>]|\\d+\\.)\\s+|[*`~]+|(?<!\\w)_+|_+(?!\\w)")

/** Finished and idle chats: quiet rows with a hairline between them. */
@Composable
private fun EarlierRow(
    thread: T3Thread,
    project: String,
    isSelected: Boolean,
    live: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
    fresh: Boolean,
    onLongClick: (() -> Unit)? = null,
    grouped: Boolean = false,
    groupedLast: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val unread = thread.completedSinceVisit()
    // A finished task leads with what came of it: the first line of its last message. Anything
    // that still needs saying about its state (failed, stopping, a saved copy) keeps the label.
    val waiting = thread.waitingOn()
    val outcome =
        thread.preview
            .takeIf { live && !thread.failed && waiting == null && thread.status in setOf("completed", "idle") }
            ?.let(::plainFirstLine)
    val secondary = outcome ?: "${thread.activityLabel()} · $project"
    val time = relativeThreadTime(thread.updatedAt)
    val changeTint = rememberChangeTint(secondary, fresh)
    val tintColor = colors.secondaryContainer
    val line = colors.outlineVariant
    val compact = LocalClientAppearance.current.compactChats
    // Inside a group's card the rows are denser and the card's edge does the dividing.
    val vertical = if (compact) 6.dp else if (grouped) 10.dp else 11.dp
    Row(
        modifier.fillMaxWidth()
            .then(
                if (!grouped) Modifier.clip(RoundedCornerShape(14.dp))
                else Modifier.clipSegment(if (groupedLast) CardSegment.Bottom else CardSegment.Middle)
            )
            .background(
                if (!isSelected) Color.Transparent
                else if (grouped) colors.surfaceContainerHigh
                else colors.surfaceContainer
            )
            .rowClicks(onClick, onLongClick)
            .semantics { selected = isSelected }
            .drawBehind {
                if (changeTint > 0f) drawRect(tintColor.copy(alpha = changeTint))
                if (!grouped)
                    drawLine(line, Offset(16.dp.toPx(), size.height), Offset(size.width, size.height), 1.dp.toPx())
            }
            .padding(start = 16.dp, end = if (grouped) 16.dp else 4.dp, top = vertical, bottom = vertical),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (grouped) 10.dp else 14.dp),
    ) {
        val icon = when {
            thread.failed -> Icons.Outlined.ErrorOutline
            thread.pinned -> Icons.Outlined.PushPin
            // Parked, not finished: the agent picks it up again when what it waits for moves.
            waiting != null -> Icons.Outlined.Schedule
            thread.status == "completed" -> Icons.Outlined.Check
            else -> Icons.Outlined.SmartToy
        }
        val tint = when {
            thread.failed -> colors.error
            unread -> T3Colors.success
            else -> colors.outline
        }
        if (grouped) Icon(icon, null, tint = tint, modifier = Modifier.size(16.dp))
        else
            Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
            }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(if (grouped) 1.dp else 3.dp)) {
            Text(
                thread.title.ifBlank { "Untitled chat" },
                fontSize = if (grouped) 14.sp else 16.sp,
                fontWeight = if (unread) FontWeight.Medium else FontWeight.Normal,
                color = if (unread || isSelected) colors.onSurface else colors.onSurface.copy(alpha = .78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            // Same-size swap: the new text fades in over the old, nothing reflows.
            SameSizeSwap(secondary) { text ->
                Text(
                    text,
                    fontSize = if (grouped) 12.sp else 13.sp,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SameSizeSwap(time) { text -> Text(text, fontSize = if (grouped) 11.5.sp else 12.sp, color = colors.outline) }
            Box(Modifier.size(8.dp).background(if (unread) Energy.CyanInk else Color.Transparent, CircleShape))
        }
    }
}

/**
 * Android's list swipe: the row follows the finger either way and, past the threshold, slides off
 * and leaves this list (settled, or back to Current); a snackbar offers Undo. Screen readers get
 * the same as a custom action.
 */
@Composable
private fun SettleSwipe(
    settled: Boolean,
    generation: Int,
    enabled: Boolean,
    onSettle: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (!enabled) {
        Box(modifier) { content() }
        return
    }
    // A fresh state per settled value: a row brought back by Undo must not arrive already swiped
    // off, or it would settle itself again.
    val state = androidx.compose.runtime.key(generation) { rememberSwipeToDismissBoxState() }
    val label = if (settled) "Move to Current" else "Settle"
    SwipeToDismissBox(
        state,
        backgroundContent = {
            val direction = state.dismissDirection
            val reached = state.targetValue != SwipeToDismissBoxValue.Settled
            val fill by androidx.compose.animation.animateColorAsState(
                if (reached) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainerHighest,
                label = "settle-fill",
            )
            val iconScale by androidx.compose.animation.core.animateFloatAsState(
                if (reached) 1.15f else 1f,
                label = "settle-icon",
            )
            Row(
                Modifier.fillMaxSize()
                    .background(fill, RoundedCornerShape(18.dp))
                    .padding(horizontal = 24.dp),
                horizontalArrangement =
                    if (direction == SwipeToDismissBoxValue.StartToEnd) Arrangement.Start
                    else Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    if (settled) Icons.Outlined.Unarchive else Icons.Outlined.Inventory2,
                    label,
                    Modifier.graphicsLayer {
                        scaleX = iconScale
                        scaleY = iconScale
                    },
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        },
        modifier =
            modifier.testTag("settle-swipe").semantics {
                customActions = listOf(CustomAccessibilityAction(label) { onSettle(); true })
            },
        onDismiss = { onSettle() },
    ) {
        // Opaque, so the action colour only shows where the row has moved away.
        Box(Modifier.background(MaterialTheme.colorScheme.surface, RoundedCornerShape(18.dp))) {
            content()
        }
    }
}


private fun relativeThreadTime(value: String): String = runCatching {
    val minutes = Duration.between(Instant.parse(value), Instant.now()).toMinutes().coerceAtLeast(0)
    when {
        minutes < 1 -> "Now"
        minutes < 60 -> "${minutes}m"
        minutes < 1440 -> "${minutes / 60}h"
        else -> "${minutes / 1440}d"
    }
}
    .getOrDefault("")

private val SelectionSaver =
    Saver<Set<String>?, ArrayList<String>>(save = { it?.let(::ArrayList) }, restore = { it.toSet() })

private fun chatCount(count: Int) = if (count == 1) "1 chat" else "$count chats"

private val GroupTogglesSaver = Saver<Set<String>, ArrayList<String>>(save = { ArrayList(it) }, restore = { it.toSet() })

/**
 * While the list is picking chats, a row gets a mark on its left and a tap picks it instead of
 * opening it. Rows that can't be picked (another connection's) step back. The row keeps its place
 * in the tree either way, so nothing inside it starts over.
 */
@Composable
private fun SelectableRow(
    selecting: Boolean,
    checked: Boolean,
    enabled: Boolean,
    label: String,
    onToggle: () -> Unit,
    content: @Composable () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().then(
            if (selecting && !enabled)
                // Per draw, so a card's glow past its edge isn't cut off by a layer.
                Modifier.graphicsLayer {
                    alpha = .45f
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                }
            else Modifier
        ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnimatedVisibility(
            selecting,
            enter = expandHorizontally() + fadeIn(),
            exit = shrinkHorizontally() + fadeOut(),
        ) {
            SelectionMark(checked, enabled)
        }
        Box(Modifier.weight(1f)) {
            content()
            if (selecting)
                Box(
                    Modifier.matchParentSize()
                        .toggleable(
                            value = checked,
                            enabled = enabled,
                            role = Role.Checkbox,
                            onValueChange = { onToggle() },
                        )
                        .semantics { contentDescription = label }
                        .testTag("select-row")
                )
        }
    }
}

@Composable
private fun SelectionMark(checked: Boolean, enabled: Boolean) {
    val colors = MaterialTheme.colorScheme
    val fill by animateColorAsState(if (checked) colors.onSurface else Color.Transparent, label = "selection")
    Box(
        Modifier.padding(start = 2.dp, end = 12.dp)
            .size(24.dp)
            .background(fill, CircleShape)
            .border(
                1.5.dp,
                if (checked) colors.onSurface else colors.outline.copy(alpha = if (enabled) 1f else .5f),
                CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) Icon(Icons.Outlined.Check, null, Modifier.size(16.dp), tint = colors.surface)
    }
}

/** While picking chats: what can be done to them, where the composer sits otherwise. */
@Composable
private fun BulkActionBar(
    plan: BulkThreadPlan,
    archivedView: Boolean,
    snoozing: Boolean,
    onAction: (BulkThreadAction) -> Unit,
    onAddToGroup: (() -> Unit)? = null,
    onRemoveFromGroup: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    var more by remember { mutableStateOf(false) }
    Surface(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp).testTag("bulk-actions"),
        shape = RoundedCornerShape(30.dp),
        color = colors.surfaceContainerHigh,
        border = BorderStroke(1.dp, colors.outlineVariant),
        shadowElevation = 8.dp,
    ) {
        Row(
            Modifier.padding(8.dp).height(48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val snooze = plan.snoozeAction
            val showsSnooze = snoozing && !archivedView && plan.targets(snooze).isNotEmpty()
            if (plan.selected.isEmpty())
                Text(
                    "Tap chats to pick them",
                    Modifier.weight(1f).padding(start = 12.dp),
                    color = colors.onSurfaceVariant,
                )
            else {
                plan.primary?.let { action ->
                    Button(
                        onClick = { onAction(action) },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.onSurface,
                            contentColor = colors.surface,
                        ),
                    ) {
                        Text(plan.label(action), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (showsSnooze)
                    FilledTonalButton(
                        onClick = { onAction(snooze) },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    ) {
                        Text(plan.label(snooze), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                if (plan.primary == null && !showsSnooze) Spacer(Modifier.weight(1f))
            }
            Box {
                IconButton(onClick = { more = true }, enabled = plan.selected.isNotEmpty()) {
                    Icon(Icons.Outlined.MoreHoriz, "More actions")
                }
                DropdownMenu(expanded = more, onDismissRequest = { more = false }) {
                    @Composable
                    fun item(label: String, color: Color = Color.Unspecified, run: () -> Unit) =
                        DropdownMenuItem(
                            text = { Text(label, color = color) },
                            onClick = {
                                more = false
                                run()
                            },
                        )
                    fun offered(action: BulkThreadAction) = action != plan.primary && plan.targets(action).isNotEmpty()
                    listOf(
                            // A search can pick settled and current chats together.
                            BulkThreadAction.Unsettle,
                            BulkThreadAction.Pin,
                            BulkThreadAction.Unpin,
                            BulkThreadAction.MarkUnread,
                        )
                        .filter(::offered)
                        .forEach { action -> item(plan.label(action)) { onAction(action) } }
                    onAddToGroup?.let { item("Add to group…", run = it) }
                    onRemoveFromGroup?.let { item("Remove from group", run = it) }
                    listOf(if (archivedView) BulkThreadAction.Unarchive else BulkThreadAction.Archive, BulkThreadAction.Delete)
                        .filter(::offered)
                        .forEach { action ->
                            item(plan.label(action), if (action == BulkThreadAction.Delete) colors.error else Color.Unspecified) {
                                onAction(action)
                            }
                        }
                }
            }
        }
    }
}

private fun BulkThreadPlan.label(action: BulkThreadAction): String {
    val name =
        when (action) {
            BulkThreadAction.Settle -> "Settle"
            BulkThreadAction.Unsettle -> "Move to Current"
            BulkThreadAction.Snooze -> "Snooze"
            BulkThreadAction.Wake -> "Wake"
            BulkThreadAction.Pin -> "Pin"
            BulkThreadAction.Unpin -> "Unpin"
            BulkThreadAction.MarkUnread -> "Mark unread"
            BulkThreadAction.Archive -> "Archive"
            BulkThreadAction.Unarchive -> "Unarchive"
            BulkThreadAction.Delete -> "Delete"
        }
    val count = targets(action).size
    // When only some of the picked chats take it, say how many do.
    return if (count == selected.size) name else "$name ($count)"
}
