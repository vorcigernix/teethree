package com.example.teethree.ui

import android.net.Uri
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.placeCursorAtEnd
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.outlined.AlternateEmail
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.teethree.data.ComposerDraft
import com.example.teethree.data.composerEditableText
import com.example.teethree.data.replaceComposerDraftText
import kotlinx.coroutines.flow.drop

@Composable
internal fun TaskComposer(
    draft: ComposerDraft,
    onDraftChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onAttach: (Uri) -> Unit,
    onRemoveAttachment: (String) -> Unit,
    modifier: Modifier = Modifier,
    editable: Boolean = true,
    actionsEnabled: Boolean = true,
    attachmentRemovalEnabled: Boolean = true,
    submitEnabled: Boolean = true,
    busyLabel: String? = null,
    onCancelTransfer: () -> Unit = {},
    modelLabel: String = "Model",
    modeLabel: String = "Ask first",
    onModelOptions: (() -> Unit)? = null,
    onModeOptions: (() -> Unit)? = null,
    placeholder: String = "Reply to the agent…",
    submitDescription: String = "Send message",
    textFieldTag: String = "chat-composer",
    onAddContext: (() -> Unit)? = null,
    onRemoveContext: (String) -> Unit = {},
    enterBehavior: String = "send",
    onCopyContext: (() -> Unit)? = null,
    onPasteContext: (() -> Unit)? = null,
    projectLabel: String? = null,
    voiceTarget: VoiceTarget = VoiceTarget.Reply,
    voice: VoiceInput? = null,
    onVoiceResult: ((String, VoiceFinish) -> Unit)? = null,
    compactListening: Boolean = false,
    compactListeningLabel: String = "Listening…",
    /** What the agent behind this composer is doing: it lights the talk orb, or the keyboard composer. */
    energy: EnergyMode = EnergyMode.Idle,
    /** What the agent is doing right now, with Stop: the voice sheet leads with it. */
    liveStep: (@Composable () -> Unit)? = null,
    /** One line under the sheet's controls while it carries a live step. */
    liveHint: String? = null,
    /** Capture can stay on when other actions can't, e.g. while replies queue offline. */
    voiceEnabled: Boolean = actionsEnabled,
    workspaceCommands: Boolean = false,
    editorKey: String = textFieldTag,
    readDraft: () -> ComposerDraft = { draft },
    /**
     * Replaces the idle voice dock, e.g. with a request that waits on you. It gets a way to start a
     * spoken answer (null when voice is unavailable); while listening, the listening sheet shows.
     */
    takeover: (@Composable (startVoice: (() -> Unit)?) -> Unit)? = null,
    /** A message the agent guesses comes next: it shows while the composer is empty. */
    suggestion: String? = null,
    /** Takes the voice dock's context row, e.g. the new task's model switch. */
    dockHeader: (@Composable () -> Unit)? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val enter = remember { ComposerEnterHandler() }
    val editableText = remember(draft.text, draft.context) {
        composerEditableText(draft.text, draft.context)
    }
    val inputMode = LocalComposerInputMode.current
    val context = LocalContext.current
    val focus = remember { FocusRequester() }
    var focusWhenShown by remember { mutableStateOf(false) }
    val ownVoice = if (voice == null) rememberVoiceInput() else null
    val activeVoice = voice ?: ownVoice!!
    val supervise = rememberUpdatedState(LocalSupervision.current)
    val openProject = rememberUpdatedState(LocalProjectCommand.current)
    val latestDraft = rememberUpdatedState(draft)
    val latestSubmit = rememberUpdatedState(onSubmit)
    val latestSubmitEnabled = rememberUpdatedState(submitEnabled)
    val latestDraftChange = rememberUpdatedState(onDraftChange)
    val latestSuggestion = rememberUpdatedState(suggestion)
    // The transcript joins whatever was typed, then sends; "Edit text" opens the keyboard on it
    // instead. Screens with approvals pass [onVoiceResult] to route short answers first.
    val beginVoice =
        rememberVoiceStarter(activeVoice) { text, finish ->
            if (text.isBlank() || isDiscardPhrase(text)) return@rememberVoiceStarter
            if (workspaceCommands && finish == VoiceFinish.Send) {
                spokenProject(text)?.let {
                    openProject.value(it)
                    return@rememberVoiceStarter
                }
                supervisionCommand(text)?.let {
                    supervise.value(it)
                    return@rememberVoiceStarter
                }
            }
            val custom = onVoiceResult
            if (custom != null) custom(text, finish)
            else {
                val current = latestDraft.value
                val combined =
                    joinSpeech(composerEditableText(current.text, current.context), text)
                val next = replaceComposerDraftText(current, combined)
                latestDraftChange.value(next)
                // Only send when the screen could: otherwise the words stay in the dock, next to a
                // send button that lights up once it can (e.g. the new-task form is still loading).
                if (finish == VoiceFinish.Send && latestSubmitEnabled.value) {
                    SpokenMessages.record(context, next, activeVoice.lastDurationMs)
                    latestSubmit.value()
                }
            }
            if (finish == VoiceFinish.Edit) {
                inputMode.onChange(false)
                focusWhenShown = true
            }
        }
    // Above both docks: a photo still lands if the composer switches while the camera is open.
    val attachSources = rememberAttachSources(onAttach)
    LaunchedEffect(inputMode.voice, focusWhenShown) {
        if (!inputMode.voice && focusWhenShown) {
            focus.requestFocus()
            focusWhenShown = false
        }
    }
    if (inputMode.voice && editable && takeover != null && !activeVoice.listening) {
        Column(modifier.fillMaxWidth()) {
            takeover(if (activeVoice.available && voiceEnabled) ({ beginVoice(false) }) else null)
        }
        return
    }
    if (inputMode.voice && editable) {
        Column(modifier.fillMaxWidth()) {
            VoiceDock(
                voice = activeVoice,
                onStartVoice = beginVoice,
                onKeyboard = {
                    inputMode.onChange(false)
                    focusWhenShown = true
                },
                attach = attachSources,
                enabled = voiceEnabled,
                attachEnabled = actionsEnabled,
                chips =
                    listOfNotNull(
                        projectLabel?.let {
                            DockChip(it, Icons.Outlined.Folder, "Project $it", null)
                        },
                        DockChip(
                            modelLabel,
                            Icons.Outlined.AutoAwesome,
                            "Model $modelLabel. Choose model",
                            onModelOptions?.takeIf { actionsEnabled },
                        ),
                        DockChip(
                            modeLabel,
                            Icons.Outlined.Shield,
                            "$modeLabel. Choose interaction mode",
                            onModeOptions?.takeIf { actionsEnabled },
                        ),
                    ),
                target = voiceTarget,
                draftPreview = editableText,
                suggestion = suggestion?.takeIf { editableText.isEmpty() },
                onUseSuggestion = {
                    latestSuggestion.value?.let {
                        latestDraftChange.value(replaceComposerDraftText(latestDraft.value, it))
                    }
                },
                onSend = onSubmit,
                sendEnabled = editable && submitEnabled,
                sendDescription = submitDescription,
                compactListening = compactListening,
                compactLabel = compactListeningLabel,
                live = energy != EnergyMode.Idle,
                hasTopContent = draft.attachments.isNotEmpty() || draft.context != null,
                liveStep = liveStep,
                liveHint = liveHint,
                header = dockHeader,
                topContent = {
                    AttachmentStrip(draft.attachments, attachmentRemovalEnabled, onRemoveAttachment)
                    ComposerContextStrip(draft.context, attachmentRemovalEnabled, onRemoveContext)
                },
            )
            busyLabel?.let {
                TransferRow(it, onCancelTransfer, Modifier.padding(horizontal = 12.dp))
            }
        }
        return
    }
    // Keep the IME's composition, selection and undo history local to this conversation.
    // The floating dock can receive an older draft a frame after the next keystroke.
    val field = remember(editorKey) {
        val initial = readDraft()
        TextFieldState(composerEditableText(initial.text, initial.context))
    }
    val currentDraft by rememberUpdatedState(readDraft)
    LaunchedEffect(field) {
        snapshotFlow { field.text.toString() }.drop(1).collect { text ->
            val current = currentDraft()
            if (text != composerEditableText(current.text, current.context)) {
                latestDraftChange.value(replaceComposerDraftText(current, text))
            }
        }
    }
    LaunchedEffect(field, editableText) {
        if (field.text.toString() != editableText && currentDraft().text == draft.text) {
            field.setTextAndPlaceCursorAtEnd(editableText)
        }
    }
    Column(modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color.Transparent,
            contentColor = colors.onSurface,
            // In voice mode the talk orb and the sheets carry the agent's light. The keyboard
            // composer is not resin, so while the agent works or waits it throws that light itself.
            modifier = Modifier
                .ambientLight(
                    if (energy == EnergyMode.NeedsYou) Auro.Rose else Auro.Composer,
                    AmbientGlow(.62f, spread = .55f).takeIf { energy != EnergyMode.Idle },
                    cornerRadius = 24.dp,
                )
                .agentPanel(24.dp),
        ) {
            Column {
                AttachmentStrip(draft.attachments, attachmentRemovalEnabled, onRemoveAttachment)
                ComposerContextStrip(draft.context, attachmentRemovalEnabled, onRemoveContext)
                // Shown in place of the placeholder; tapping its hint, or typing a space, takes it.
                val shownSuggestion = suggestion?.takeIf { field.text.isEmpty() }
                BasicTextField(
                    state = field,
                    // A phone has no Tab key, and a space has no other use at the start of an
                    // empty message: it takes the suggestion, as on the desktop's mobile app.
                    inputTransformation = remember {
                        InputTransformation {
                            val offered = latestSuggestion.value
                            if (offered != null && originalText.isEmpty() && asCharSequence().toString() == " ") {
                                replace(0, length, offered)
                                placeCursorAtEnd()
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        autoCorrectEnabled = true,
                    ),
                    enabled = editable,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                    cursorBrush = SolidColor(colors.primary),
                    lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 6),
                    modifier =
                        Modifier.fillMaxWidth()
                            .focusRequester(focus)
                            .onFocusChanged { focused = it.isFocused }
                            .onPreviewKeyEvent { event ->
                                val native = event.nativeKeyEvent
                                // On a keyboard, Tab takes the suggestion, as on the desktop.
                                val offered = latestSuggestion.value
                                if (
                                    native.keyCode == android.view.KeyEvent.KEYCODE_TAB &&
                                        offered != null &&
                                        field.text.isEmpty() &&
                                        !native.isShiftPressed &&
                                        !native.isCtrlPressed &&
                                        !native.isAltPressed &&
                                        !native.isMetaPressed
                                ) {
                                    if (native.action == android.view.KeyEvent.ACTION_DOWN)
                                        field.setTextAndPlaceCursorAtEnd(offered)
                                    return@onPreviewKeyEvent true
                                }
                                enter.handle(
                                    native.keyCode == android.view.KeyEvent.KEYCODE_ENTER ||
                                        native.keyCode ==
                                            android.view.KeyEvent.KEYCODE_NUMPAD_ENTER,
                                    native.action == android.view.KeyEvent.ACTION_DOWN,
                                    native.action == android.view.KeyEvent.ACTION_UP,
                                    native.repeatCount > 0,
                                    native.flags and android.view.KeyEvent.FLAG_SOFT_KEYBOARD != 0,
                                    enterBehavior,
                                    native.isShiftPressed,
                                    native.isCtrlPressed,
                                    native.isMetaPressed,
                                    editable && submitEnabled,
                                    onSubmit,
                                )
                            }
                            .testTag(textFieldTag)
                            .semantics { contentDescription = "Message" },
                    decorator = { input ->
                        Row(
                            Modifier.fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp)
                                .heightIn(min = 32.dp)
                        ) {
                            Box(Modifier.weight(1f)) {
                                if (field.text.isEmpty()) {
                                    Text(
                                        shownSuggestion ?: placeholder,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = colors.onSurfaceVariant,
                                        maxLines = 4,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                input()
                            }
                            if (shownSuggestion != null && editable)
                                Text(
                                    "Space to use",
                                    Modifier.padding(start = 8.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(role = Role.Button, onClickLabel = "Use the suggested message") {
                                            field.setTextAndPlaceCursorAtEnd(shownSuggestion)
                                        }
                                        .padding(horizontal = 6.dp, vertical = 3.dp)
                                        .testTag("composer-suggestion"),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.primary,
                                )
                        }
                    },
                )
                ComposerActions(
                    enabled = actionsEnabled,
                    attach = attachSources,
                    onDictated = {
                        onDraftChange(
                            replaceComposerDraftText(
                                draft,
                                listOf(field.text.toString(), it)
                                    .filter(String::isNotBlank)
                                    .joinToString(" "),
                            )
                        )
                    },
                    modifier =
                        Modifier.fillMaxWidth().padding(start = 2.dp, end = 8.dp, bottom = 4.dp),
                    onVoiceMode =
                        if (activeVoice.available) ({ inputMode.onChange(true) }) else null,
                    middleContent = {
                        Row(
                            Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            onAddContext?.let { action ->
                                ComposerOption(
                                    "Context",
                                    Icons.Outlined.AlternateEmail,
                                    "Add workspace, skill, or chat context",
                                    actionsEnabled,
                                    action,
                                )
                            }
                            onPasteContext?.let { action ->
                                ComposerOption(
                                    "Paste context",
                                    Icons.Outlined.ContentPaste,
                                    "Paste copied task context",
                                    actionsEnabled,
                                    action,
                                )
                            }
                            onCopyContext?.let { action ->
                                ComposerOption(
                                    "Copy context",
                                    Icons.Outlined.ContentCopy,
                                    "Copy task with context",
                                    editable &&
                                        (draft.text.isNotEmpty() || draft.attachments.isNotEmpty()),
                                    action,
                                )
                            }
                            onModelOptions?.let { action ->
                                ComposerOption(
                                    modelLabel,
                                    Icons.Outlined.AutoAwesome,
                                    "Choose model",
                                    actionsEnabled,
                                    action,
                                )
                            }
                            onModeOptions?.let { action ->
                                ComposerOption(
                                    modeLabel,
                                    Icons.Outlined.Shield,
                                    "Choose interaction mode",
                                    actionsEnabled,
                                    action,
                                )
                            }
                        }
                    },
                    trailingContent = {
                        FilledIconButton(
                            onClick = onSubmit,
                            enabled = submitEnabled,
                            modifier = Modifier.size(48.dp),
                            colors = androidx.compose.material3.IconButtonDefaults.filledIconButtonColors(
                                containerColor = colors.onSurface, contentColor = colors.surface,
                            ),
                            shape = CircleShape,
                        ) {
                            Icon(Icons.Default.ArrowUpward, submitDescription, Modifier.size(20.dp))
                        }
                    },
                )
            }
        }
        busyLabel?.let { TransferRow(it, onCancelTransfer) }
    }
}

@Composable
private fun TransferRow(label: String, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().padding(start = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // A transfer is under way right now, so it carries the thread of light.
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            AuroProgressLine(Modifier.fillMaxWidth())
        }
        TextButton(onClick = onCancel) { Text("Cancel") }
    }
}

@Composable
private fun ComposerOption(
    label: String,
    icon: ImageVector,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent,
        modifier = Modifier.semantics { contentDescription = description },
    ) {
        Row(
            Modifier.height(32.dp).padding(horizontal = 9.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                icon,
                null,
                Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
