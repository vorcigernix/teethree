package com.example.teethree.ui

import com.example.teethree.data.isWorking
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.outlined.CompareArrows
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.ForkRight
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.*
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.teethree.AppViewModel
import com.example.teethree.data.ComposerDraft
import com.example.teethree.data.ConnectionStatus
import com.example.teethree.data.ModelSelection
import com.example.teethree.data.ProjectDefaultsTools
import com.example.teethree.data.RepositoryState
import com.example.teethree.data.T3Repository
import com.example.teethree.data.WorkspaceEnvironmentShell
import com.example.teethree.data.WorkspaceProjectRef
import com.example.teethree.data.effectiveProjectDefaults
import com.example.teethree.data.nullableString
import com.example.teethree.data.obj
import com.example.teethree.data.parseModelSelection
import com.example.teethree.data.projectDefaultModelOptions
import com.example.teethree.data.resolvedNewTaskWorkspaceMode
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WorkspaceTaskComposer(
    model: AppViewModel,
    target: WorkspaceProjectRef?,
    showEnvironment: Boolean,
    source: WorkspaceEnvironmentShell?,
    foregroundConnectionId: String?,
    onConfigure: () -> Unit,
    onAddContext: () -> Unit,
) {
    val app by model.state.collectAsStateWithLifecycle()
    val foreground = target?.connectionId == foregroundConnectionId
    val current by model.repository.state.collectAsStateWithLifecycle()
    val project =
        source?.projects?.find { it.id == target?.projectId }
            ?: current.projects.find { foreground && it.id == target?.projectId }
    val config = source?.serverConfig ?: current.serverConfig.takeIf { foreground }
    val defaults = effectiveProjectDefaults(config, project)
    val inherited = defaults.modelSelection?.let(::parseModelSelection)
    val name =
        current.providers
            .find { foreground && it.instanceId == inherited?.instanceId }
            ?.models
            ?.find { it.slug == inherited?.model }
            ?.name ?: inherited?.model ?: "Choose model"
    val owner = app.connections.find { it.id == target?.connectionId }
    val scopes = source?.scopes?.takeIf { it.isNotEmpty() } ?: owner?.scopes.orEmpty()
    val draftKey = "${target?.connectionId.orEmpty()}:new"
    val draft = app.drafts[draftKey] ?: ComposerDraft()
    val canConfigure = target != null && "orchestration:operate" in scopes && !app.busy
    // The list's orb answers for every task on it: it flows and glows while any agent works or
    // waits on you. It stays violet either way; the rose belongs to the card that is asking.
    val anyLive = current.connectionStatus == ConnectionStatus.Connected &&
        current.threads.any { !it.archived && (it.needsAttention || it.isWorking()) }
    TaskComposer(
        draft,
        editorKey = draftKey,
        readDraft = { model.state.value.drafts[draftKey] ?: ComposerDraft() },
        onDraftChange = { text -> target?.let { model.updateWorkspaceDraft(it, text) } },
        onSubmit = onConfigure,
        onAttach = { if (foreground) model.attach(null, it) },
        onRemoveAttachment = { if (foreground) model.removeAttachment(null, it) },
        actionsEnabled =
            foreground && canConfigure && current.connectionStatus == ConnectionStatus.Connected,
        // Speaking only fills the saved draft; starting the task is gated by submitEnabled. So the
        // mic works while connecting too, like typing does.
        voiceEnabled = target != null,
        workspaceCommands = true,
        attachmentRemovalEnabled = foreground && !app.busy,
        submitEnabled = canConfigure && (draft.text.isNotBlank() || draft.attachments.isNotEmpty()),
        busyLabel = app.busyLabel,
        onCancelTransfer = model::cancelTransfer,
        modelLabel = name,
        modeLabel =
            when (defaults.runtimeMode) {
                "full-access" -> "Full access"
                "auto" -> "Automatic"
                "auto-accept-edits" -> "Auto-edit"
                else -> "Ask first"
            },
        onModelOptions = onConfigure,
        onModeOptions = onConfigure,
        placeholder = "Describe a task for the agent…",
        energy = if (anyLive) EnergyMode.Working else EnergyMode.Idle,
        submitDescription = "Configure and start task",
        textFieldTag = "new-task-quick-composer",
        projectLabel =
            listOfNotNull(project?.title, source?.label?.takeIf { showEnvironment })
                .joinToString(" · ")
                .ifEmpty { null },
        voiceTarget = VoiceTarget.NewTask,
        onAddContext = onAddContext.takeIf { foreground },
        onRemoveContext = { if (foreground) model.removeComposerContext(null, it) },
        enterBehavior = app.preferences.composerEnterBehavior,
        onCopyContext = if (foreground) ({ model.copyComposerContext(null) }) else null,
        onPasteContext = if (foreground) ({ model.pasteComposerContext(null) }) else null,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NewConversationScreen(
    service: T3Repository,
    connectionKey: String?,
    repository: RepositoryState,
    initialProjectId: String?,
    draft: ComposerDraft,
    busy: Boolean,
    busyLabel: String?,
    canOperate: Boolean,
    onDraftChange: (String) -> Unit,
    onCancelTransfer: () -> Unit,
    onAttach: (Uri) -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onAddContext: (String?) -> Unit,
    onRemoveContext: (String) -> Unit,
    enterBehavior: String,
    onCopyContext: () -> Unit,
    onPasteContext: () -> Unit,
    onCreate: (String, ModelSelection, String, String, JsonObject) -> Unit,
    onBack: () -> Unit,
    readDraft: () -> ComposerDraft = { draft },
) {
    var projectId by rememberSaveable { mutableStateOf(initialProjectId) }
    val projects = repository.projects.filterNot { it.archived }
    val project = projects.find { it.id == projectId } ?: projects.firstOrNull()
    var instanceId by rememberSaveable(connectionKey, project?.id) { mutableStateOf<String?>(null) }
    var modelSlug by rememberSaveable(connectionKey, project?.id) { mutableStateOf<String?>(null) }
    var runtimeOverride by
        rememberSaveable(connectionKey, project?.id) { mutableStateOf<String?>(null) }
    var interactionMode by
        rememberSaveable(connectionKey, project?.id) { mutableStateOf("default") }
    var workspaceOverride by
        rememberSaveable(connectionKey, project?.id) { mutableStateOf<String?>(null) }
    var workspaceValueOverride by
        rememberSaveable(connectionKey, project?.id) { mutableStateOf<String?>(null) }
    var branch by rememberSaveable(connectionKey, project?.id) { mutableStateOf("") }
    var projectFile by remember(connectionKey, project?.id) { mutableStateOf<JsonObject?>(null) }
    var defaultsLoading by remember(connectionKey, project?.id) { mutableStateOf(false) }
    var defaultsError by remember(connectionKey, project?.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(connectionKey, project?.id, repository.connectionStatus) {
        val target = project ?: return@LaunchedEffect
        if (
            repository.connectionStatus != ConnectionStatus.Connected ||
                "filesystem:read" !in repository.scopes
        )
            return@LaunchedEffect
        defaultsLoading = true
        defaultsError = null
        try {
            projectFile = ProjectDefaultsTools(service).projectFile(target)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            defaultsError = error.message ?: "Project defaults could not be read."
        } finally {
            defaultsLoading = false
        }
    }
    val defaults = effectiveProjectDefaults(repository.serverConfig, project, projectFile)
    val inheritedModel = defaults.modelSelection?.let(::parseModelSelection)
    val defaultWorkspace =
        resolvedNewTaskWorkspaceMode(
            repository.serverConfig,
            project,
            repository.threads.any { it.projectId == project?.id },
            projectFile,
        )
    val workspaceType =
        workspaceOverride ?: if (defaultWorkspace == "worktree") "worktree" else "root"
    val workspaceValue = workspaceValueOverride ?: if (workspaceType == "worktree") "HEAD" else ""
    var showAdvanced by rememberSaveable { mutableStateOf(false) }
    var projectOptionsOpen by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    val allRuntimeModes =
        listOf(
            "approval-required" to "Ask for approval",
            "auto-accept-edits" to "Automatically accept edits",
            "auto" to "Automatic",
            "full-access" to "Full access",
        )
    val ceiling =
        repository.serverConfig
            ?.obj("managedPolicy")
            ?.obj("limits")
            ?.nullableString("maxRuntimeMode")
    val ceilingIndex = allRuntimeModes.indexOfFirst { it.first == ceiling }
    val runtimeModes =
        if (ceilingIndex >= 0) allRuntimeModes.take(ceilingIndex + 1) else allRuntimeModes
    val runtimeMode =
        runtimeOverride?.takeIf { mode -> runtimeModes.any { it.first == mode } }
            ?: defaults.runtimeMode
    val allowedModels = repository.serverConfig?.let { projectDefaultModelOptions(it, project?.id) }
    val providers =
        repository.providers
            .filter { it.available }
            .map { provider ->
                provider.copy(
                    models =
                        provider.models.filter { model ->
                            allowedModels == null ||
                                allowedModels.any {
                                    it.instanceId == provider.instanceId && it.model == model.slug
                                }
                        }
                )
            }
            .filter { it.models.isNotEmpty() }
    val provider =
        providers.find { it.instanceId == (instanceId ?: inheritedModel?.instanceId) }
            ?: providers.firstOrNull()
    val selectedModel =
        provider?.models?.find {
            it.slug ==
                (modelSlug
                    ?: inheritedModel?.takeIf { it.instanceId == provider.instanceId }?.model)
        } ?: provider?.models?.find { it.isDefault } ?: provider?.models?.firstOrNull()
    var optionsOverride by
        rememberSaveable(connectionKey, project?.id, provider?.instanceId, selectedModel?.slug) {
            mutableStateOf<String?>(null)
        }
    val selectedOptions =
        optionsOverride?.let { Json.parseToJsonElement(it) as JsonArray }
            ?: inheritedModel
                ?.takeIf {
                    it.instanceId == provider?.instanceId && it.model == selectedModel?.slug
                }
                ?.options

    val submit = {
        if (project != null && provider != null && selectedModel != null)
            onCreate(
                project.id,
                ModelSelection(provider.instanceId, selectedModel.slug, selectedOptions),
                runtimeMode,
                interactionMode,
                buildJsonObject {
                    put("type", workspaceType)
                    if (workspaceType == "worktree") {
                        put("baseRef", workspaceValue.trim())
                        put("startFromOrigin", defaults.startFromOrigin)
                        if (branch.isNotBlank()) put("branch", branch.trim())
                    }
                    if (workspaceType == "existing_worktree")
                        put("worktreePath", workspaceValue.trim())
                },
            )
    }
    val workspaceLabel =
        when (workspaceType) {
            "worktree" -> "New worktree"
            "existing_worktree" -> "Existing worktree"
            else -> "Project folder"
        }
    Scaffold(
        topBar = {
            KitTopBar(
                "New task",
                onBack = onBack,
                navigationIcon = Icons.Outlined.Close,
                navigationDescription = "Close new task",
                actions = {
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Outlined.MoreVert, "New task options", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(if (showAdvanced) "Hide task settings" else "Task settings") },
                                onClick = {
                                    menuOpen = false
                                    showAdvanced = !showAdvanced
                                },
                            )
                            // The starters, also once the draft has words: they join them.
                            taskTemplates.forEach { (name, prompt) ->
                                DropdownMenuItem(
                                    text = { Text(name) },
                                    enabled = !busy,
                                    onClick = {
                                        menuOpen = false
                                        onDraftChange(listOf(draft.text, prompt).filter { it.isNotBlank() }.joinToString("\n\n"))
                                    },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Clear message") },
                                enabled = !busy && draft.text.isNotEmpty(),
                                onClick = {
                                    menuOpen = false
                                    onDraftChange("")
                                },
                            )
                        }
                    }
                },
            )
        },
        bottomBar = {
            TaskComposer(
                enterBehavior = enterBehavior,
                onCopyContext = onCopyContext,
                onPasteContext = onPasteContext,
                draft = draft,
                editorKey = connectionKey.orEmpty(),
                readDraft = readDraft,
                onDraftChange = onDraftChange,
                onSubmit = submit,
                onAttach = onAttach,
                onRemoveAttachment = onRemoveAttachment,
                onAddContext = { onAddContext(project?.id) },
                onRemoveContext = onRemoveContext,
                modifier = Modifier.navigationBarsPadding().imePadding(),
                actionsEnabled = canOperate && !busy,
                attachmentRemovalEnabled = !busy,
                submitEnabled =
                    !busy &&
                        canOperate &&
                        project != null &&
                        selectedModel != null &&
                        (!defaultsLoading || workspaceOverride != null) &&
                        (draft.text.isNotBlank() || draft.attachments.isNotEmpty()) &&
                        (workspaceType == "root" || workspaceValue.isNotBlank()),
                busyLabel = busyLabel,
                onCancelTransfer = onCancelTransfer,
                modelLabel = selectedModel?.name ?: "Choose model",
                modeLabel = runtimeModes.first { it.first == runtimeMode }.second,
                onModelOptions = { showAdvanced = !showAdvanced },
                onModeOptions = { showAdvanced = !showAdvanced },
                placeholder = "Describe a task for the agent…",
                submitDescription = "Start task",
                textFieldTag = "new-task-composer",
                projectLabel = project?.title,
                voiceTarget = VoiceTarget.NewTask,
                // Nothing runs yet, so any provider's model will do.
                dockHeader =
                    if (provider != null && selectedModel != null) ({
                        NewTaskModelSwitch(
                            providers,
                            ModelSelection(provider.instanceId, selectedModel.slug, selectedOptions),
                            enabled = !busy && canOperate,
                            onSelect = { chosen ->
                                if (chosen.instanceId == provider.instanceId && chosen.model == selectedModel.slug)
                                    optionsOverride = (chosen.options ?: JsonArray(emptyList())).toString()
                                else {
                                    instanceId = chosen.instanceId
                                    modelSlug = chosen.model
                                }
                            },
                            onMoreSettings = { showAdvanced = true },
                        )
                    })
                    else null,
            )
        },
    ) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
            Column(
                Modifier.fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = maxHeight)
                    .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.Bottom),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        Modifier.size(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .border(1.dp, kitLine(), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        AgentMark(22.dp, tint = if (darkFramework()) DockAccent else accentInk())
                    }
                    Text(
                        "What should the agent do?",
                        style = kitText(28f, FontWeight.SemiBold, tracking = -.5f).copy(lineHeight = 1.15.em),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        "Give it a goal, pick a folder, or drop in a quick starter.",
                        style = kitText(14f),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                // Quick starters fill the draft; once there is one they step aside.
                if (draft.text.isBlank() && canOperate)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        taskTemplates.forEach { (name, prompt) ->
                            StarterRow(name, starterIcon(name), enabled = !busy) { onDraftChange(prompt) }
                        }
                    }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box {
                        ConfigPill(
                            project?.title ?: "Choose project",
                            Icons.Outlined.Folder,
                            iconTint = accentInk(),
                            trailing = Icons.Default.ExpandMore,
                            enabled = projects.isNotEmpty(),
                            description = "Project ${project?.title ?: "not chosen"}. Choose project",
                        ) { projectOptionsOpen = true }
                        DropdownMenu(expanded = projectOptionsOpen, onDismissRequest = { projectOptionsOpen = false }) {
                            projects.forEach { item ->
                                DropdownMenuItem(
                                    text = { Text(item.title) },
                                    onClick = {
                                        projectId = item.id
                                        projectOptionsOpen = false
                                    },
                                )
                            }
                        }
                    }
                    Box {
                        var accessOpen by remember { mutableStateOf(false) }
                        ConfigPill(
                            shortRuntimeLabel(runtimeMode),
                            Icons.Outlined.Shield,
                            description = "Agent permissions: ${runtimeModes.first { it.first == runtimeMode }.second}. Change",
                        ) { accessOpen = true }
                        DropdownMenu(expanded = accessOpen, onDismissRequest = { accessOpen = false }) {
                            runtimeModes.forEach { (mode, label) ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    trailingIcon =
                                        if (mode == runtimeMode) ({ Icon(Icons.Default.Check, "Current") }) else null,
                                    onClick = {
                                        runtimeOverride = mode
                                        accessOpen = false
                                    },
                                )
                            }
                        }
                    }
                    // On or off: a new worktree from HEAD, or the project folder itself. An
                    // existing worktree is picked in the task settings.
                    val onWorktree = workspaceType != "root"
                    ConfigPill(
                        if (workspaceType == "existing_worktree") "Existing worktree" else "Worktree",
                        Icons.Outlined.ForkRight,
                        iconTint = if (onWorktree) accentInk() else MaterialTheme.colorScheme.onSurfaceVariant,
                        muted = !onWorktree,
                        description = if (onWorktree) "Works in a worktree. Use the project folder" else "Works in the project folder. Use a new worktree",
                    ) {
                        workspaceOverride = if (onWorktree) "root" else "worktree"
                        workspaceValueOverride = null
                    }
                }
                if (defaultsLoading) BusyLine("Reading project defaults…", style = kitText(12.5f))
                defaultsError?.let { Text(it, style = kitText(12.5f), color = MaterialTheme.colorScheme.error) }
                if (showAdvanced)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        KitSectionLabel("Task settings", trailing = { KitLabelAction("Hide") { showAdvanced = false } })
                        KitCard {
                            KitChoiceRow(
                                "Provider",
                                provider?.displayName ?: "No providers available",
                                providers.map { it.instanceId to it.displayName },
                            ) {
                                instanceId = it
                                modelSlug = null
                            }
                            KitChoiceRow(
                                "Model",
                                selectedModel?.name ?: "No models available",
                                provider?.models.orEmpty().map { it.slug to it.name },
                            ) { modelSlug = it }
                            KitChoiceRow(
                                "Agent permissions",
                                runtimeModes.first { it.first == runtimeMode }.second,
                                runtimeModes,
                            ) { runtimeOverride = it }
                            KitChoiceRow(
                                "Agent mode",
                                if (interactionMode == "plan") "Plan" else "Build",
                                listOf("default" to "Build", "plan" to "Plan"),
                            ) { interactionMode = it }
                            KitChoiceRow(
                                "Workspace",
                                workspaceLabel,
                                listOf(
                                    "root" to "Project folder",
                                    "worktree" to "New worktree",
                                    "existing_worktree" to "Existing worktree",
                                ),
                                divider = false,
                            ) {
                                workspaceOverride = it
                                workspaceValueOverride = null
                            }
                        }
                        selectedModel?.let { model ->
                            ModelOptionControls(model, selectedOptions, enabled = !busy && canOperate) {
                                optionsOverride = (it ?: JsonArray(emptyList())).toString()
                            }
                        }
                        if (workspaceType != "root")
                            KitTextField(
                                workspaceValue,
                                { workspaceValueOverride = it },
                                if (workspaceType == "worktree") "Base branch or commit"
                                else "Worktree folder on the environment",
                                icon = if (workspaceType == "worktree") Icons.Outlined.ForkRight else Icons.Outlined.Folder,
                                mono = true,
                                clearDescription = null,
                            )
                        if (workspaceType == "worktree")
                            KitTextField(
                                branch,
                                { branch = it },
                                "New branch (optional)",
                                icon = Icons.Outlined.ForkRight,
                                mono = true,
                            )
                    }
                if (!canOperate)
                    Text(
                        "Reconnect with permission to run agents to start a conversation.",
                        style = kitText(13f),
                        color = MaterialTheme.colorScheme.error,
                    )
                if (providers.isEmpty())
                    Text(
                        "Configure a provider in your environment before starting a conversation.",
                        style = kitText(13f),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
            }
        }
    }
}

private fun shortRuntimeLabel(mode: String) =
    when (mode) {
        "full-access" -> "Full access"
        "auto" -> "Automatic"
        "auto-accept-edits" -> "Auto-edit"
        else -> "Ask first"
    }

private fun starterIcon(name: String): ImageVector =
    when {
        name.startsWith("Review") -> Icons.AutoMirrored.Outlined.CompareArrows
        name.startsWith("Investigate") -> Icons.Outlined.BugReport
        else -> Icons.Outlined.AutoFixHigh
    }

/** A quick starter: tap to put it in the draft. */
@Composable
private fun StarterRow(label: String, icon: ImageVector, enabled: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth()
            .clip(shape)
            .background(colors.surfaceContainer)
            .border(1.dp, kitLine(), shape)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = "Use this starter", onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, null, Modifier.size(17.dp), tint = colors.onSurfaceVariant)
        Text(label, Modifier.weight(1f), style = kitText(13.5f), color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** One of the task's settings above the dock: where it works, what it may do, worktree or not. */
@Composable
private fun ConfigPill(
    label: String,
    icon: ImageVector,
    iconTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    trailing: ImageVector? = null,
    muted: Boolean = false,
    enabled: Boolean = true,
    description: String,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.clip(shape)
            .background(colors.surfaceContainer)
            .border(1.dp, kitLine(), shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = description }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, null, Modifier.size(16.dp), tint = iconTint)
        Text(
            label,
            Modifier.widthIn(max = 180.dp),
            style = kitText(13f, FontWeight.Medium),
            color = if (muted) colors.onSurfaceVariant else colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (trailing != null) Icon(trailing, null, Modifier.size(16.dp), tint = colors.onSurfaceVariant)
    }
}

/** A setting in a card: its name, the current choice, and a menu of the others. */
@Composable
private fun KitChoiceRow(
    label: String,
    value: String,
    choices: List<Pair<String, String>>,
    divider: Boolean = true,
    onSelect: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        KitRow(
            label,
            value = value,
            divider = divider,
            enabled = choices.isNotEmpty(),
            chevron = false,
            onClick = { expanded = true },
            trailing = { Icon(Icons.Default.ExpandMore, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.outline) },
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            choices.forEach { (id, name) ->
                DropdownMenuItem(
                    text = { Text(name) },
                    onClick = {
                        onSelect(id)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
internal fun ChoiceField(
    label: String,
    value: String,
    choices: List<Pair<String, String>>,
    onSelect: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Box {
            OutlinedButton(
                onClick = { expanded = true },
                enabled = choices.isNotEmpty(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(value, Modifier.weight(1f))
                Icon(Icons.Default.ExpandMore, "Show options")
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                choices.forEach { (id, name) ->
                    DropdownMenuItem(
                        text = { Text(name) },
                        onClick = {
                            onSelect(id)
                            expanded = false
                        },
                    )
                }
            }
        }
    }
}
