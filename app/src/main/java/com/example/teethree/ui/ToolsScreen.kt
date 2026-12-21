package com.example.teethree.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.CallMerge
import androidx.compose.material.icons.automirrored.outlined.CallSplit
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.DriveFolderUpload
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.UnfoldMore
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.teethree.data.ConnectionStatus
import com.example.teethree.data.T3Project
import com.example.teethree.data.T3Repository
import com.example.teethree.data.WorkspaceBranch
import com.example.teethree.data.WorkspaceBranches
import com.example.teethree.data.WorkspaceChange
import com.example.teethree.data.WorkspaceDirectory
import com.example.teethree.data.WorkspaceEntry
import com.example.teethree.data.WorkspaceFile
import com.example.teethree.data.WorkspaceGitStatus
import com.example.teethree.data.WorkspacePatch
import com.example.teethree.data.WorkspacePullRequest
import com.example.teethree.data.WorkspacePullRequestDetail
import com.example.teethree.data.WorkspacePullRequestList
import com.example.teethree.data.WorkspaceTools
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

private val ToolsTabs = listOf("Files", "Git", "Pull requests")

private val PullRequestFilters = listOf("open", "merged", "closed", "all")

/** "~/Dev/app" for a folder in someone's home; any other path as it is. */
internal fun homeRelativePath(path: String): String =
    Regex("""^(/Users/(?!Shared(?:/|$))[^/]+|/home/[^/]+|[A-Za-z]:\\Users\\[^\\]+)(?=[/\\]|$)""")
        .replace(path, "~")

/** "1 item", "8 items", and "500+ items" when the server cut the listing short. */
internal fun folderItemCount(count: Int, truncated: Boolean): String =
    when {
        truncated -> "$count+ items"
        count == 1 -> "1 item"
        else -> "$count items"
    }

/**
 * [environmentLabel]: the environment's name, under the title while the files and Git tabs show.
 * The pull request tab shows the project's repository there instead.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsScreen(
    repository: T3Repository,
    projects: List<T3Project>,
    onBack: () -> Unit,
    initialProjectId: String? = null,
    environmentLabel: String? = null,
) {
    val state by repository.state.collectAsStateWithLifecycle()
    val tools = remember(repository) { WorkspaceTools(repository) }
    val scope = rememberCoroutineScope()
    var projectId by rememberSaveable { mutableStateOf(initialProjectId) }
    val project = projects.find { it.id == projectId } ?: projects.firstOrNull()
    var projectMenu by remember { mutableStateOf(false) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var directory by rememberSaveable(project?.id) { mutableStateOf("") }
    var entries by remember(project?.id) { mutableStateOf<WorkspaceDirectory?>(null) }
    var openedFile by remember(project?.id) { mutableStateOf<WorkspaceFile?>(null) }
    var git by remember(project?.id) { mutableStateOf<WorkspaceGitStatus?>(null) }
    var branches by remember(project?.id) { mutableStateOf<WorkspaceBranches?>(null) }
    var selected by remember(project?.id) { mutableStateOf<Set<String>>(emptySet()) }
    var commitMessage by rememberSaveable(project?.id) { mutableStateOf("") }
    var branchName by remember { mutableStateOf("") }
    var creatingBranch by remember { mutableStateOf(false) }
    var prState by rememberSaveable { mutableStateOf("open") }
    var requests by remember(project?.id) { mutableStateOf<WorkspacePullRequestList?>(null) }
    var detail by remember(project?.id) { mutableStateOf<WorkspacePullRequestDetail?>(null) }
    var patch by remember(project?.id) { mutableStateOf<WorkspacePatch?>(null) }
    var patchTitle by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    val connected = state.connectionStatus == ConnectionStatus.Connected
    val canRead =
        if (tab == 0) "filesystem:read" in state.scopes else "orchestration:read" in state.scopes
    val canWrite = connected && "source-control:write" in state.scopes
    val canReadDiff = connected && "filesystem:read" in state.scopes

    fun perform(action: suspend () -> Unit) {
        if (busy) return
        scope.launch {
            busy = true
            error = null
            notice = null
            try {
                action()
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                error = failure.message ?: "The environment could not complete this request."
            } finally {
                busy = false
            }
        }
    }

    fun back() {
        when {
            patch != null -> patch = null
            openedFile != null -> openedFile = null
            detail != null -> detail = null
            tab == 0 && directory.isNotEmpty() -> directory = directory.substringBeforeLast('/', "")
            else -> onBack()
        }
    }
    BackHandler(
        openedFile != null ||
            detail != null ||
            patch != null ||
            (tab == 0 && directory.isNotEmpty())
    ) {
        back()
    }
    detail?.let { current ->
        PullRequestScreen(
            repository,
            current,
            onBack = {
                detail = null
                refresh += 1
            },
        )
        return
    }
    LaunchedEffect(project?.id, tab, directory, prState, refresh, connected, canRead) {
        val current = project ?: return@LaunchedEffect
        if (!connected || !canRead) return@LaunchedEffect
        busy = true
        error = null
        try {
            when (tab) {
                0 -> {
                    entries = null
                    entries = tools.directory(current.workspaceRoot, directory)
                }
                1 ->
                    coroutineScope {
                        val status = async { tools.gitStatus(current.workspaceRoot) }
                        val refs = async { tools.branches(current.workspaceRoot) }
                        git = status.await()
                        branches = refs.await()
                        selected = selected.intersect(git?.files.orEmpty().map { it.path }.toSet())
                    }
                2 -> {
                    val request = detail?.request
                    if (request != null) detail = tools.pullRequestDetail(request)
                    else {
                        requests = null
                        requests = tools.pullRequests(current.id, prState)
                    }
                }
            }
        } catch (failure: CancellationException) {
            throw failure
        } catch (failure: Exception) {
            error = failure.message ?: "The environment could not load this view."
        } finally {
            busy = false
        }
    }

    val mainView = openedFile == null && patch == null
    Scaffold(
        modifier = Modifier.imePadding(),
        topBar = {
            val file = openedFile
            KitTopBar(
                when {
                    patch != null -> patchTitle.substringAfterLast('/')
                    file != null -> file.path.substringAfterLast('/')
                    else -> "Workspace tools"
                },
                subtitle =
                    when {
                        patch != null -> patchTitle.takeIf { '/' in it }
                        file != null -> file.path.takeIf { '/' in it }
                        tab == 2 -> project?.repositoryLabel ?: environmentLabel
                        else -> environmentLabel
                    },
                onBack = { back() },
                actions = {
                    IconButton(
                        onClick = {
                            if (file != null && project != null)
                                perform {
                                    openedFile = tools.file(project.workspaceRoot, file.path)
                                }
                            else {
                                patch = null
                                refresh += 1
                            }
                        },
                        enabled = connected && canRead && !busy,
                    ) {
                        Icon(
                            Icons.Outlined.Refresh,
                            contentDescription = "Refresh",
                            Modifier.size(22.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
            )
        },
    ) { insets ->
        Box(Modifier.fillMaxSize().padding(insets), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 1000.dp).fillMaxSize()) {
                // The pull request tab sets its controls 14 apart, the others 16, as drawn.
                val gap = if (tab == 2) 14.dp else 16.dp
                if (mainView)
                    Column(
                        Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(gap),
                    ) {
                        Box {
                            ProjectSelector(
                                project,
                                badge =
                                    if (tab == 2) project?.repositoryLabel
                                    // The branch is known once Git status has loaded for it.
                                    else git?.branch,
                                enabled = projects.isNotEmpty() && !busy,
                                onClick = { projectMenu = true },
                            )
                            DropdownMenu(
                                expanded = projectMenu,
                                onDismissRequest = { projectMenu = false },
                            ) {
                                projects.forEach { candidate ->
                                    DropdownMenuItem(
                                        text = { Text(candidate.title) },
                                        onClick = {
                                            projectId = candidate.id
                                            projectMenu = false
                                            notice = null
                                        },
                                    )
                                }
                            }
                        }
                        KitSegmented(
                            ToolsTabs,
                            selected = tab,
                            onSelect = { index ->
                                tab = index
                                error = null
                                notice = null
                            },
                            enabled = !busy,
                        )
                    }
                ToolsStatus(
                    connected = connected,
                    canRead = canRead,
                    busy = busy,
                    error = error,
                    notice = notice,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp),
                )
                val content = Modifier.weight(1f).fillMaxWidth()
                val listPadding =
                    PaddingValues(start = 20.dp, end = 20.dp, top = gap, bottom = 20.dp)
                when {
                    patch != null ->
                        PatchContent(patch!!, content, busy) {
                            val current = detail ?: return@PatchContent
                            val previous = patch ?: return@PatchContent
                            perform {
                                val next =
                                    tools.pullRequestDiff(current.request, previous.nextCursor)
                                patch = next.copy(text = previous.text + "\n" + next.text)
                            }
                        }
                    openedFile != null -> FileContent(openedFile!!, content)
                    project == null ->
                        Text(
                            "Add a project to browse its files and source control.",
                            Modifier.padding(24.dp),
                            style = kitText(14f),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    tab == 0 ->
                        LazyColumn(content, contentPadding = listPadding) {
                            filesTab(
                                project,
                                directory,
                                entries,
                                busy = busy,
                                canOpen = connected && canRead && !busy,
                                onParent = { directory = directory.substringBeforeLast('/', "") },
                                onOpen = { entry ->
                                    if (entry.directory) directory = entry.path
                                    else
                                        perform {
                                            openedFile =
                                                tools.file(project.workspaceRoot, entry.path)
                                        }
                                },
                            )
                        }
                    tab == 1 ->
                        LazyColumn(content, contentPadding = listPadding) {
                            gitTab(
                                project,
                                git,
                                branches,
                                selected,
                                commitMessage,
                                busy = busy,
                                canWrite = canWrite,
                                canReadDiff = canReadDiff,
                                onPull = {
                                    perform {
                                        tools.pull(project.workspaceRoot)
                                        refresh += 1
                                    }
                                },
                                onGitAction = { action ->
                                    perform {
                                        notice = tools.gitAction(project.workspaceRoot, action)
                                        refresh += 1
                                    }
                                },
                                onToggleAll = {
                                    val files = git?.files.orEmpty()
                                    selected =
                                        if (selected.size == files.size) emptySet()
                                        else files.map { it.path }.toSet()
                                },
                                onToggle = { path, checked ->
                                    selected = if (checked) selected + path else selected - path
                                },
                                onDiff = { file ->
                                    perform {
                                        patchTitle = file.path
                                        patch =
                                            tools.diff(
                                                git?.rootPath ?: project.workspaceRoot,
                                                file.path,
                                            )
                                    }
                                },
                                onCommitMessage = { commitMessage = it },
                                onCommit = {
                                    perform {
                                        notice =
                                            tools.gitAction(
                                                git?.rootPath ?: project.workspaceRoot,
                                                "commit",
                                                commitMessage,
                                                selected,
                                            )
                                        commitMessage = ""
                                        selected = emptySet()
                                        refresh += 1
                                    }
                                },
                                onNewBranch = { creatingBranch = true },
                                onSwitch = { branch ->
                                    perform {
                                        tools.switchBranch(project.workspaceRoot, branch.name)
                                        refresh += 1
                                    }
                                },
                                onMoreBranches = { cursor ->
                                    perform {
                                        val next = tools.branches(project.workspaceRoot, cursor)
                                        branches =
                                            next.copy(
                                                branches =
                                                    (branches?.branches.orEmpty() + next.branches)
                                                        .distinctBy { "${it.remote}:${it.name}" }
                                            )
                                    }
                                },
                            )
                        }
                    else ->
                        LazyColumn(content, contentPadding = listPadding) {
                            pullRequestsTab(
                                requests,
                                prState,
                                busy = busy,
                                canOpen = connected && canRead && !busy,
                                onFilter = { prState = it },
                                onOpen = { request ->
                                    perform { detail = tools.pullRequestDetail(request) }
                                },
                                onMore = {
                                    perform {
                                        val cursors = requests?.nextCursors
                                        val next = tools.pullRequests(project.id, prState, cursors)
                                        requests =
                                            next.copy(
                                                entries =
                                                    (requests?.entries.orEmpty() + next.entries)
                                                        .distinctBy(::pullRequestKey)
                                            )
                                    }
                                },
                            )
                        }
                }
            }
        }
    }
    if (creatingBranch && project != null)
        KitSheet(onDismiss = { if (!busy) creatingBranch = false }) {
            KitSheetTitle(
                "Create branch",
                subtitle = git?.branch?.let { "From $it" },
            )
            KitTextField(
                branchName,
                { branchName = it },
                placeholder = "Branch name",
                icon = Icons.AutoMirrored.Outlined.CallSplit,
                mono = true,
                enabled = !busy,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KitButton(
                    "Cancel",
                    onClick = { creatingBranch = false },
                    modifier = Modifier.weight(1f),
                    enabled = !busy,
                )
                KitButton(
                    "Create and switch",
                    onClick = {
                        perform {
                            tools.createBranch(project.workspaceRoot, branchName)
                            branchName = ""
                            creatingBranch = false
                            refresh += 1
                        }
                    },
                    modifier = Modifier.weight(1f),
                    style = KitButtonStyle.Primary,
                    enabled = canWrite && !busy && branchName.isNotBlank(),
                )
            }
        }
}

/** Why the tab can't show, that it is loading, and what the last action did or why it failed. */
@Composable
private fun ToolsStatus(
    connected: Boolean,
    canRead: Boolean,
    busy: Boolean,
    error: String?,
    notice: String?,
    modifier: Modifier = Modifier,
) {
    val problem =
        when {
            !connected -> "Reconnect to your environment to use workspace tools."
            !canRead -> "This connection does not have permission to read this view."
            else -> null
        }
    if (problem == null && !busy && error == null && notice == null) return
    Column(
        modifier.semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        problem?.let { Text(it, style = kitText(13f), color = dangerInk()) }
        if (busy)
            BusyLine(
                "Loading from your environment…",
                style = kitText(13f),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        error?.let { Text(it, style = kitText(13f), color = dangerInk()) }
        notice?.let { Text(it, style = kitText(13f), color = T3Colors.success) }
    }
}

/** The project the tools act on, opening the list of the others. */
@Composable
private fun ProjectSelector(
    project: T3Project?,
    badge: String?,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth()
            .height(46.dp)
            .clip(shape)
            .background(colors.surfaceContainer)
            .border(1.dp, kitLine(), shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Folder, null, Modifier.size(18.dp), tint = accentInk())
        Text(
            project?.title ?: "No projects available",
            Modifier.weight(1f),
            style = kitText(15f, FontWeight.SemiBold),
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (badge != null)
            Text(
                badge,
                Modifier.widthIn(max = 160.dp),
                style = kitText(11.5f, mono = true),
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.MiddleEllipsis,
            )
        Icon(
            Icons.Outlined.UnfoldMore,
            "Choose project",
            Modifier.size(18.dp),
            tint = colors.onSurfaceVariant,
        )
    }
}

/**
 * One row of a card that a lazy list draws row by row, so a long folder or branch list stays
 * lazy yet reads as the design's single card: rounded at its ends, edged, and split by hairlines.
 */
private fun Modifier.cardRow(first: Boolean, last: Boolean, fill: Color, line: Color): Modifier {
    val radius = KitCardRadius
    val shape =
        RoundedCornerShape(
            topStart = if (first) radius else 0.dp,
            topEnd = if (first) radius else 0.dp,
            bottomStart = if (last) radius else 0.dp,
            bottomEnd = if (last) radius else 0.dp,
        )
    return clip(shape).drawBehind {
        val corner = radius.toPx()
        val stroke = 1.dp.toPx()
        // The edge runs on past the ends a row doesn't close, where the clip hides it.
        val top = if (first) 0f else -corner - stroke
        val bottom = if (last) size.height else size.height + corner + stroke
        drawRoundRect(fill, Offset(0f, top), Size(size.width, bottom - top), CornerRadius(corner))
        drawRoundRect(
            line,
            Offset(stroke / 2, top + stroke / 2),
            Size(size.width - stroke, bottom - top - stroke),
            CornerRadius(corner - stroke / 2),
            style = Stroke(stroke),
        )
        if (!last)
            drawLine(
                line,
                Offset(0f, size.height - stroke / 2),
                Offset(size.width, size.height - stroke / 2),
                stroke,
            )
    }
}

private val KitCardRadius: Dp = 22.dp

@Composable
private fun cardRowModifier(first: Boolean, last: Boolean): Modifier =
    Modifier.fillMaxWidth()
        .cardRow(first, last, MaterialTheme.colorScheme.surfaceContainer, kitLine())

/** A section's small label with an action on its right that can be off. */
@Composable
private fun ToolsLabelAction(text: String, enabled: Boolean, onClick: () -> Unit) {
    Text(
        text,
        Modifier.clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .alpha(if (enabled) 1f else DisabledAlpha)
            .padding(horizontal = 4.dp, vertical = 2.dp),
        style = kitText(12.5f, FontWeight.Medium),
        color = accentInk(),
    )
}

@Composable
private fun ToolsNote(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier.padding(horizontal = 4.dp),
        style = kitText(13f),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private fun LazyListScope.filesTab(
    project: T3Project,
    directory: String,
    entries: WorkspaceDirectory?,
    busy: Boolean,
    canOpen: Boolean,
    onParent: () -> Unit,
    onOpen: (WorkspaceEntry) -> Unit,
) {
    item(key = "path") {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (directory.isEmpty()) homeRelativePath(project.workspaceRoot) else directory,
                Modifier.weight(1f),
                style = kitText(12f, mono = true),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.MiddleEllipsis,
            )
            entries?.let {
                Text(
                    folderItemCount(it.entries.size, it.truncated),
                    style = kitText(12f),
                    color = MaterialTheme.colorScheme.outline,
                )
            }
        }
    }
    item(key = "path-gap") { Spacer(Modifier.height(16.dp)) }
    val rows = entries?.entries.orEmpty()
    if (directory.isNotEmpty())
        item(key = "parent") {
            ToolsRow(
                Modifier.then(cardRowModifier(first = true, last = rows.isEmpty()))
                    .clickable(enabled = !busy, role = Role.Button, onClick = onParent),
                icon = Icons.Outlined.DriveFolderUpload,
                iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                enabled = !busy,
            ) {
                Text(
                    "Parent folder",
                    style = kitText(14f, FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    itemsIndexed(rows, key = { _, entry -> entry.path }) { index, entry ->
        ToolsRow(
            Modifier.then(
                    cardRowModifier(
                        first = index == 0 && directory.isEmpty(),
                        last = index == rows.lastIndex,
                    )
                )
                .clickable(enabled = canOpen, onClick = { onOpen(entry) }),
            icon = if (entry.directory) Icons.Outlined.Folder else Icons.Outlined.Description,
            iconDescription = if (entry.directory) "Folder" else "File",
            iconTint =
                if (entry.directory) accentInk() else MaterialTheme.colorScheme.onSurfaceVariant,
            enabled = canOpen,
            chevron = true,
        ) {
            Text(
                entry.path.substringAfterLast('/'),
                style = kitText(13.5f, mono = true),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (entry.ignored)
                Text(
                    "Ignored by source control",
                    style = kitText(12f),
                    color = MaterialTheme.colorScheme.outline,
                )
        }
    }
    if (entries?.truncated == true)
        item(key = "truncated") {
            ToolsNote("The server limited this folder listing.", Modifier.padding(top = 12.dp))
        }
    if (entries?.entries?.isEmpty() == true && !busy)
        item(key = "empty") { ToolsNote("This folder is empty.", Modifier.padding(top = 12.dp)) }
}

/** A row inside a card: an icon, what it names, and a chevron when it opens something. */
@Composable
private fun ToolsRow(
    modifier: Modifier,
    icon: ImageVector,
    iconTint: Color,
    enabled: Boolean,
    iconDescription: String? = null,
    chevron: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Row(
        modifier.alpha(if (enabled) 1f else DisabledAlpha)
            .heightIn(min = 46.dp)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, iconDescription, Modifier.size(20.dp), tint = iconTint)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) { content() }
        trailing?.invoke()
        if (chevron)
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                null,
                Modifier.size(17.dp),
                tint = MaterialTheme.colorScheme.outline,
            )
    }
}

private fun LazyListScope.gitTab(
    project: T3Project,
    git: WorkspaceGitStatus?,
    branches: WorkspaceBranches?,
    selected: Set<String>,
    commitMessage: String,
    busy: Boolean,
    canWrite: Boolean,
    canReadDiff: Boolean,
    onPull: () -> Unit,
    onGitAction: (String) -> Unit,
    onToggleAll: () -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onDiff: (WorkspaceChange) -> Unit,
    onCommitMessage: (String) -> Unit,
    onCommit: () -> Unit,
    onNewBranch: () -> Unit,
    onSwitch: (WorkspaceBranch) -> Unit,
    onMoreBranches: (Int) -> Unit,
) {
    // Until the status arrives nothing is known, not even whether there is a repository; the
    // loading line above stands in, rather than "No repository found" while it loads.
    if (git == null) return
    item(key = "status") { GitStatusCard(project, git, busy, canWrite, onPull, onGitAction) }
    if (!git.isRepository) return
    item(key = "changes-label") {
        KitSectionLabel(
            "Changed files",
            Modifier.padding(top = 20.dp, bottom = 10.dp),
            trailing = {
                if (git.files.isNotEmpty())
                    ToolsLabelAction(
                        if (selected.size == git.files.size) "Clear" else "Select all",
                        enabled = !busy && canWrite,
                        onClick = onToggleAll,
                    )
            },
        )
    }
    if (git.files.isEmpty()) item(key = "clean") { ToolsNote("Working tree is clean.") }
    itemsIndexed(git.files, key = { _, file -> "change:${file.path}" }) { index, file ->
        val checked = file.path in selected
        Row(
            cardRowModifier(first = index == 0, last = index == git.files.lastIndex)
                .toggleable(
                    value = checked,
                    enabled = canWrite && !busy,
                    role = Role.Checkbox,
                    onValueChange = { onToggle(file.path, it) },
                )
                .padding(start = 4.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = checked,
                onCheckedChange = null,
                Modifier.padding(12.dp),
                enabled = canWrite && !busy,
                colors =
                    CheckboxDefaults.colors(
                        checkedColor = accentInk(),
                        uncheckedColor = MaterialTheme.colorScheme.outline,
                        checkmarkColor = MaterialTheme.colorScheme.surface,
                    ),
            )
            Column(
                Modifier.weight(1f).padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    file.path,
                    style = kitText(13f, mono = true),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val counts = kitText(12f, mono = true)
                    if (file.insertions > 0)
                        Text("+${file.insertions}", style = counts, color = T3Colors.success)
                    if (file.deletions > 0)
                        Text("−${file.deletions}", style = counts, color = dangerInk())
                }
            }
            IconButton(onClick = { onDiff(file) }, enabled = !busy && canReadDiff) {
                Icon(
                    Icons.Outlined.Code,
                    contentDescription = "View diff for ${file.path}",
                    Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    if (git.files.isNotEmpty())
        item(key = "commit") {
            Column(
                Modifier.padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ToolsTextArea(
                    commitMessage,
                    onCommitMessage,
                    placeholder = "Commit message",
                    enabled = !busy && canWrite,
                )
                KitButton(
                    "Commit ${selected.size} selected files",
                    onClick = onCommit,
                    modifier = Modifier.fillMaxWidth(),
                    style = KitButtonStyle.Primary,
                    enabled =
                        !busy && canWrite && selected.isNotEmpty() && commitMessage.isNotBlank(),
                )
            }
        }
    item(key = "branches-label") {
        KitSectionLabel(
            "Branches",
            Modifier.padding(top = 20.dp, bottom = 10.dp),
            trailing = {
                ToolsLabelAction("New branch", enabled = canWrite && !busy, onClick = onNewBranch)
            },
        )
    }
    val refs = branches?.branches.orEmpty()
    itemsIndexed(refs, key = { _, branch -> "branch:${branch.remote}:${branch.name}" }) {
        index,
        branch ->
        val canSwitch = canWrite && !busy && !branch.current
        ToolsRow(
            cardRowModifier(first = index == 0, last = index == refs.lastIndex)
                .clickable(enabled = canSwitch, role = Role.Button, onClick = { onSwitch(branch) }),
            icon = Icons.AutoMirrored.Outlined.CallSplit,
            iconTint =
                if (branch.current) accentInk() else MaterialTheme.colorScheme.onSurfaceVariant,
            // The current branch is the point of the list, not a row to dim.
            enabled = canSwitch || branch.current,
            trailing = {
                when {
                    branch.current -> KitStatusPill("current", T3Colors.success)
                    branch.remote ->
                        Text(
                            "remote",
                            style = kitText(12f),
                            color = MaterialTheme.colorScheme.outline,
                        )
                }
            },
        ) {
            Text(
                branch.name,
                style = kitText(13.5f, mono = true),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    branches?.nextCursor?.let { cursor ->
        item(key = "more-branches") {
            KitButton(
                "Load more branches",
                onClick = { onMoreBranches(cursor) },
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                height = 42.dp,
                enabled = !busy,
            )
        }
    }
}

/** Where the repository stands, and the actions that move it: pull, push, open a pull request. */
@Composable
private fun GitStatusCard(
    project: T3Project,
    git: WorkspaceGitStatus,
    busy: Boolean,
    canWrite: Boolean,
    onPull: () -> Unit,
    onGitAction: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    KitCard {
        Column(
            Modifier.padding(horizontal = 16.dp, vertical = 15.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                KitIconBadge(
                    if (git.isRepository) Icons.AutoMirrored.Outlined.CallSplit
                    else Icons.Outlined.FolderOff,
                    tint = if (git.isRepository) accentInk() else colors.onSurfaceVariant,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        git.branch
                            ?: if (git.isRepository) "Detached HEAD" else "No repository found",
                        style = kitText(16f, FontWeight.SemiBold, mono = git.branch != null),
                        color = colors.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        if (git.isRepository) "${git.ahead} ahead · ${git.behind} behind"
                        else project.workspaceRoot,
                        style = kitText(12.5f, mono = !git.isRepository),
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.MiddleEllipsis,
                    )
                }
            }
            if (git.isRepository) {
                val canSync = canWrite && !busy && git.hasRemote
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    KitButton(
                        "Pull",
                        onClick = onPull,
                        icon = Icons.Outlined.Download,
                        height = 36.dp,
                        enabled = canSync,
                    )
                    KitButton(
                        "Push",
                        onClick = { onGitAction("push") },
                        icon = Icons.Outlined.Upload,
                        height = 36.dp,
                        enabled = canSync,
                    )
                    KitButton(
                        "Open pull request",
                        onClick = { onGitAction("create_pr") },
                        icon = Icons.AutoMirrored.Outlined.CallMerge,
                        height = 36.dp,
                        enabled = canSync,
                    )
                }
            }
        }
    }
}

/** A message box of a few lines, in the kit's field styling. */
@Composable
private fun ToolsTextArea(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    enabled: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    val textStyle = kitText(14f).copy(color = colors.onSurface)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
        enabled = enabled,
        textStyle = textStyle,
        minLines = 2,
        maxLines = 6,
        cursorBrush = SolidColor(accentInk()),
        keyboardOptions = KeyboardOptions.Default,
        decorationBox = { field ->
            Box(
                Modifier.fillMaxWidth()
                    .clip(shape)
                    .background(colors.surfaceContainer)
                    .border(1.dp, if (focused) accentInk().copy(alpha = .4f) else kitLine(), shape)
                    .alpha(if (enabled) 1f else DisabledAlpha)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                if (value.isEmpty()) Text(placeholder, style = textStyle, color = colors.outline)
                field()
            }
        },
    )
}

private fun LazyListScope.pullRequestsTab(
    requests: WorkspacePullRequestList?,
    filter: String,
    busy: Boolean,
    canOpen: Boolean,
    onFilter: (String) -> Unit,
    onOpen: (WorkspacePullRequest) -> Unit,
    onMore: () -> Unit,
) {
    item(key = "filters") {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PullRequestFilters.forEach { option ->
                val chosen = filter == option
                KitChip(
                    option.replaceFirstChar { it.uppercase() },
                    selected = chosen,
                    onClick = { onFilter(option) },
                    // Only the chosen view is loaded, and further pages may hold more.
                    count =
                        requests?.takeIf { chosen }?.let {
                            val more = it.nextCursors.isNotEmpty() || it.truncated
                            "${it.entries.size}${if (more) "+" else ""}"
                        },
                    enabled = !busy,
                )
            }
        }
    }
    item(key = "filters-gap") { Spacer(Modifier.height(14.dp)) }
    requests?.errors.orEmpty().forEachIndexed { index, message ->
        item(key = "error:$index") {
            Text(
                message,
                Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                style = kitText(13f),
                color = dangerInk(),
            )
        }
    }
    val entries = requests?.entries.orEmpty()
    itemsIndexed(entries, key = { _, request -> pullRequestKey(request) }) { index, request ->
        PullRequestCard(
            request,
            enabled = canOpen,
            modifier = Modifier.padding(top = if (index == 0) 0.dp else 10.dp),
            onClick = { onOpen(request) },
        )
    }
    if (requests?.entries?.isEmpty() == true && !busy)
        item(key = "none") { ToolsNote("No pull requests match this view.") }
    if (requests?.truncated == true && requests.nextCursors.isEmpty())
        item(key = "limited") {
            ToolsNote(
                "The server limited this pull request listing.",
                Modifier.padding(top = 12.dp),
            )
        }
    if (requests?.nextCursors?.isNotEmpty() == true)
        item(key = "more") {
            KitButton(
                "Load more pull requests",
                onClick = onMore,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                height = 42.dp,
                enabled = !busy,
            )
        }
}

private fun pullRequestKey(request: WorkspacePullRequest) =
    "${request.host}:${request.repository}:${request.number}"

/** Open in green, merged in violet, closed in rose, as code hosts mark them. */
@Composable
private fun pullRequestStateInk(state: String): Color =
    when (state) {
        "open" -> T3Colors.success
        "merged" -> runningInk()
        "closed" -> dangerInk()
        else -> MaterialTheme.colorScheme.outline
    }

@Composable
private fun PullRequestCard(
    request: WorkspacePullRequest,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier.fillMaxWidth()
            .clip(shape)
            .background(colors.surfaceContainer)
            .border(1.dp, kitLine(), shape)
            .clickable(enabled = enabled, onClick = onClick)
            .alpha(if (enabled) 1f else DisabledAlpha)
            .padding(horizontal = 15.dp, vertical = 13.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(8.dp).clip(CircleShape).background(pullRequestStateInk(request.state))
            )
            Text(
                "#${request.number}",
                style = kitText(12.5f, FontWeight.SemiBold, mono = true),
                color = colors.onSurface,
            )
            if (request.state.isNotBlank())
                Text(
                    "· ${request.state.replaceFirstChar { it.uppercase() }}",
                    style = kitText(12f),
                    color = colors.onSurfaceVariant,
                )
        }
        Text(
            request.title,
            style = kitText(14.5f, FontWeight.Medium).copy(lineHeight = 1.32.em),
            color = colors.onSurface,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            listOf(request.author, request.repository)
                .filter { it.isNotBlank() }
                .joinToString(" · "),
            style = kitText(12f),
            color = colors.outline,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun FileContent(file: WorkspaceFile, modifier: Modifier = Modifier) {
    val lines = remember(file.contents) { file.contents.lines() }
    val appearance = LocalClientAppearance.current
    val code = kitText(appearance.codeFontSize.toFloat(), mono = true)
    SelectionContainer(modifier) {
        LazyColumn(contentPadding = PaddingValues(20.dp), modifier = Modifier.fillMaxSize()) {
            if (file.truncated)
                item {
                    Text(
                        "The server limited this file preview.",
                        Modifier.padding(bottom = 12.dp),
                        style = kitText(12.5f),
                        color = accentInk(),
                    )
                }
            items(lines.size) { index ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "${index + 1}",
                        modifier = Modifier.widthIn(min = 32.dp),
                        style = code,
                        fontSize = appearance.codeFontSize.sp,
                        lineHeight = (appearance.codeFontSize + 6).sp,
                        color = MaterialTheme.colorScheme.outline,
                    )
                    Text(
                        lines[index].ifEmpty { " " },
                        modifier =
                            Modifier.weight(1f)
                                .then(
                                    if (appearance.codeWordBreak) Modifier
                                    else Modifier.horizontalScroll(rememberScrollState())
                                ),
                        style = code,
                        fontSize = appearance.codeFontSize.sp,
                        lineHeight = (appearance.codeFontSize + 6).sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        softWrap = appearance.codeWordBreak,
                    )
                }
            }
        }
    }
}

@Composable
private fun PatchContent(
    patch: WorkspacePatch,
    modifier: Modifier,
    busy: Boolean,
    onLoadMore: () -> Unit,
) {
    val lines = remember(patch.text) { patch.text.lines() }
    val appearance = LocalClientAppearance.current
    val code = kitText(appearance.codeFontSize.toFloat(), mono = true)
    SelectionContainer(modifier) {
        LazyColumn(contentPadding = PaddingValues(20.dp), modifier = Modifier.fillMaxSize()) {
            items(lines.size) { index ->
                val line = lines[index]
                Text(
                    line.ifEmpty { " " },
                    modifier =
                        Modifier.fillMaxWidth()
                            .then(
                                if (appearance.codeWordBreak) Modifier
                                else Modifier.horizontalScroll(rememberScrollState())
                            ),
                    style = code,
                    fontSize = appearance.codeFontSize.sp,
                    lineHeight = (appearance.codeFontSize + 6).sp,
                    softWrap = appearance.codeWordBreak,
                    color =
                        when {
                            line.startsWith('+') -> T3Colors.success
                            line.startsWith('-') -> dangerInk()
                            line.startsWith("@@") -> accentInk()
                            else -> MaterialTheme.colorScheme.onSurface
                        },
                )
            }
            if (patch.truncated)
                item {
                    Text(
                        "The server limited this diff preview.",
                        Modifier.padding(top = 12.dp),
                        style = kitText(12.5f),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            if (patch.nextCursor != null)
                item {
                    KitButton(
                        "Load more changes",
                        onClick = onLoadMore,
                        modifier = Modifier.padding(top = 12.dp),
                        height = 42.dp,
                        enabled = !busy,
                    )
                }
        }
    }
}
