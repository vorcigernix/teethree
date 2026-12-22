package com.example.teethree.ui

import com.example.teethree.data.subagentsRunning
import com.example.teethree.data.isWorking
import com.example.teethree.data.ownRunLive
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.example.teethree.data.ApprovalOption
import com.example.teethree.data.ComposerDraft
import com.example.teethree.data.RuntimeRequest
import com.example.teethree.data.T3Thread
import com.example.teethree.data.TimelineItem
import com.example.teethree.ui.adaptive.AdaptiveAlertDialog as AlertDialog

/**
 * The chat for a half-folded foldable resting on a table: the agent's latest words fill the upper
 * half, and the lower half is a voice console with the pending decision, the mic, and what it hears.
 *
 * [hingeTop] and [hingeBottom] are the fold's edges in window pixels.
 */
@Composable
internal fun TabletopChat(
    hingeTop: Float,
    hingeBottom: Float,
    thread: T3Thread,
    projectLabel: String?,
    modelLabel: String,
    modeLabel: String,
    timeline: List<TimelineItem>,
    pendingRequests: List<RuntimeRequest>,
    draft: ComposerDraft,
    busy: Boolean,
    canOperate: Boolean,
    onBack: () -> Unit,
    onKeyboard: () -> Unit,
    onDraftChange: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onRespond: (String, String) -> Unit,
    onAttach: (Uri) -> Unit,
    /** The follow-up setting: what you say while the agent runs steers that run, not queues. */
    steersFollowUps: Boolean = false,
    /** A subagent or side chat of this conversation waits on you: how to say so, and the way there. */
    asking: String? = null,
    onOpenAsking: (() -> Unit)? = null,
    /** Back leads to the conversation this one works for, not to the list. */
    backToParent: Boolean = false,
) {
    val editable = !thread.archived && !com.example.teethree.data.providerManagedChild(thread)
    val conversation =
        rememberVoiceConversation(
            thread,
            timeline,
            pendingRequests,
            draft,
            editable = editable,
            canAnswer = canOperate && !busy,
            onRespond = onRespond,
            onSend = onSend,
            onDraftChange = onDraftChange,
        )
    val voice = conversation.voice
    val startVoice = rememberVoiceStarter(voice, conversation.handle)
    val attachSources = rememberAttachSources(onAttach)
    val density = LocalDensity.current
    var top by remember { mutableFloatStateOf(0f) }
    val upper = with(density) { (hingeTop - top).coerceAtLeast(0f).toDp() }
    val fold = with(density) { (hingeBottom - hingeTop).coerceAtLeast(0f).toDp() }
    val reply = timeline.lastOrNull { it.type == "assistant" }
    val lastSegment = remember(timeline) { lastActivitySegment(timeline) }
    Column(
        Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .onGloballyPositioned { top = it.boundsInWindow().top }
            .testTag("tabletop-chat")
    ) {
        Column(Modifier.fillMaxWidth().height(upper).statusBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 24.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        if (backToParent) "Back to the parent conversation" else "Back to conversations",
                    )
                }
                Text(
                    listOfNotNull(thread.title, projectLabel).joinToString("  ·  "),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (editable) HandsFreeToggle(conversation.handsFree, conversation.setHandsFree)
            }
            SpokenReply(
                speaking = conversation.speakingId != null,
                working = thread.isWorking(),
                // Stopped on you, here or one conversation down: in the chat header's words.
                waiting = if (pendingRequests.isNotEmpty()) "Needs your OK" else asking,
                reply = reply?.let { speechText(it.text) }.orEmpty(),
                segment = lastSegment,
                modifier = Modifier.weight(1f),
            )
        }
        Box(
            Modifier.fillMaxWidth().height(fold).background(MaterialTheme.colorScheme.surfaceContainer)
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        // The lower half is the control surface: its live cards and the mic light it from one
        // layer behind them.
        val ambient = rememberAmbientStage()
        CompositionLocalProvider(LocalAmbientStage provides ambient) {
        Box(Modifier.fillMaxSize()) {
        AmbientBackdrop(ambient, MaterialTheme.colorScheme.surfaceContainer, Modifier.matchParentSize())
        BoxWithConstraints(Modifier.fillMaxSize().navigationBarsPadding()) {
            // A flip phone's half is too narrow for three columns: one card sits beside the mic.
            val wide = maxWidth >= 720.dp
            Row(
                Modifier.fillMaxSize()
                    .padding(
                        horizontal = if (wide) 32.dp else 16.dp,
                        vertical = if (wide) 24.dp else 16.dp,
                    ),
                horizontalArrangement = Arrangement.spacedBy(if (wide) 24.dp else 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val sideCard = Modifier.weight(1f).fillMaxHeight()
                val approval = conversation.approval
                val lastSent = timeline.lastOrNull { it.type == "user" }?.text
                when {
                    approval != null ->
                        TabletopApproval(approval, canOperate && !busy, onRespond, sideCard)
                    !wide && voice.listening ->
                        HeardCard(lastSent, voice, conversation.handsFree, sideCard)
                    // The work is blocked on you, one conversation down: that comes before it.
                    asking != null && onOpenAsking != null ->
                        TabletopAskingCard(asking, onOpenAsking, sideCard)
                    thread.isWorking() ->
                        TabletopRunCard(
                            lastSegment, thread.subagentsRunning(), thread.ownRunLive(),
                            steers = steersFollowUps && thread.activeRunId != null,
                            canOperate, onStop, sideCard,
                        )
                    !wide -> HeardCard(lastSent, voice, conversation.handsFree, sideCard)
                    else -> TabletopContextCard(projectLabel, modelLabel, modeLabel, sideCard)
                }
                MicColumn(
                    voice = voice,
                    speaking = conversation.speakingId != null,
                    enabled = editable && canOperate,
                    compact = !wide,
                    live = approval != null || thread.isWorking() || conversation.speakingId != null,
                    onStart = startVoice,
                    onPause = {
                        if (voice.listening) voice.cancel()
                        else if (conversation.speakingId != null) conversation.skipSpeaking()
                    },
                    onKeyboard = onKeyboard,
                    attach = attachSources,
                )
                if (wide) HeardCard(lastSent, voice, conversation.handsFree, sideCard)
            }
        }
        }
        }
    }
}

/** The steps of the most recent run of activity, for the progress line under the reply. */
private fun lastActivitySegment(timeline: List<TimelineItem>): List<TimelineItem> {
    val end = timeline.indexOfLast { it.type != "user" && it.type != "assistant" }
    if (end < 0) return emptyList()
    var start = end
    while (start > 0 && timeline[start - 1].type.let { it != "user" && it != "assistant" }) start--
    return timeline.subList(start, end + 1)
}

@Composable
private fun SpokenReply(
    speaking: Boolean,
    working: Boolean,
    /** What waits on you, if anything: a run that waits is not working, so it says this instead. */
    waiting: String?,
    reply: String,
    segment: List<TimelineItem>,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val sidePadding = (maxWidth * 0.09f).coerceIn(24.dp, 96.dp)
        Column(
            Modifier.fillMaxSize().padding(horizontal = sidePadding, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
        ) {
            if (speaking || waiting != null || working)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    when {
                        speaking -> SpeakingWave(barWidth = 4.dp, maxHeight = 24.dp)
                        waiting != null -> EnergyOrb(EnergyMode.NeedsYou, size = 18.dp)
                        else -> AuroSpinner(size = 18.dp)
                    }
                    Text(
                        when {
                            speaking -> "Speaking"
                            waiting != null -> waiting
                            else -> "Working…"
                        },
                        Modifier.testTag("tabletop-state"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color =
                            when {
                                speaking -> voiceInk()
                                waiting != null -> attentionInk()
                                else -> workingInk()
                            },
                    )
                }
            // Long replies shrink to fit the half instead of scrolling out of reach.
            BasicText(
                reply.ifEmpty { "Tap the mic and tell the agent what to do." },
                Modifier.weight(1f, fill = false),
                style =
                    MaterialTheme.typography.displayMedium.copy(
                        color = if (reply.isEmpty()) colors.onSurfaceVariant else colors.onSurface,
                        letterSpacing = (-0.4).sp,
                        // In em, so lines close up as the text shrinks: a fixed height keeps
                        // full-size gaps between smaller lines, and fewer of them fit.
                        lineHeight = 1.22.em,
                    ),
                autoSize = TextAutoSize.StepBased(minFontSize = 18.sp, maxFontSize = 36.sp),
                overflow = TextOverflow.Ellipsis,
            )
            if (segment.isNotEmpty()) {
                val working = segment.any { it.stepState() == StepState.Working }
                val failed = segment.any { it.stepState() == StepState.Failed }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    activitySummary(segment).forEach { part ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            when {
                                working -> AuroSpinner(size = 14.dp, strokeWidth = 1.5.dp)
                                failed ->
                                    Icon(
                                        Icons.Outlined.ErrorOutline,
                                        null,
                                        Modifier.size(18.dp),
                                        tint = colors.error,
                                    )
                                else ->
                                    Icon(
                                        Icons.Outlined.CheckCircle,
                                        null,
                                        Modifier.size(18.dp),
                                        tint = T3Colors.success,
                                    )
                            }
                            Text(
                                part,
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabletopApproval(
    request: RuntimeRequest,
    enabled: Boolean,
    onRespond: (String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    var confirmation by remember(request) { mutableStateOf<ApprovalOption?>(null) }
    val choose: (ApprovalOption) -> Unit = {
        confirmation = it.confirmationOrNull()
        if (confirmation == null) onRespond(request.id, it.decision)
    }
    val primary = request.options.firstOrNull { it.decision == "accept" }
    val others =
        request.options.filter { it != primary }.sortedByDescending { it.decision == "acceptForSession" }
    val spoken =
        request.options.sortedByDescending { it.decision == "accept" }.mapNotNull {
            approvalKeyword(it.decision)?.takeIf { _ -> it.warning == null }
        }
    TabletopCard(modifier, resin = Auro.Rose) {
        Text(
            request.prompt.ifBlank { "Your approval is needed" },
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Medium,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
        )
        if (spoken.isNotEmpty())
            Text(spokenChoices(spoken.reversed()), style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(4.dp))
        primary?.let { option ->
            Surface(
                onClick = { choose(option) },
                enabled = enabled,
                shape = CircleShape,
                color = Color.White,
                contentColor = ResinInk,
                modifier = Modifier.fillMaxWidth().height(56.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        option.label,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            others.forEach { option ->
                Surface(
                    onClick = { choose(option) },
                    enabled = enabled,
                    shape = CircleShape,
                    color = Color(0xA80B0C10),
                    contentColor = Color.White,
                    modifier = Modifier.weight(1f).height(48.dp),
                ) {
                    Box(Modifier.padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                        Text(
                            option.label,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
    confirmation?.let { option ->
        AlertDialog(
            onDismissRequest = { confirmation = null },
            title = { Text(option.label) },
            text = { Text(option.warning.orEmpty()) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmation = null
                        onRespond(request.id, option.decision)
                    },
                    enabled = enabled,
                ) {
                    Text("Confirm")
                }
            },
            dismissButton = { TextButton(onClick = { confirmation = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun TabletopRunCard(
    segment: List<TimelineItem>,
    subagents: Int,
    ownRun: Boolean,
    /** What you say now reaches the run in progress, as against waiting for it to end. */
    steers: Boolean,
    canOperate: Boolean,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val quiet = Color.White.copy(alpha = .78f)
    TabletopCard(modifier, resin = Auro.Violet) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AgentMark(24.dp, tint = Color(0xFF9FE9F5))
            Text(
                when {
                    subagents == 1 -> "1 subagent running"
                    subagents > 1 -> "$subagents subagents running"
                    ownRun -> "Agent running"
                    // Its own run is over; what it started is still going.
                    else -> "Working in the background"
                },
                style = MaterialTheme.typography.headlineSmall,
            )
        }
        if (segment.isNotEmpty())
            Text(
                summaryLine(activitySummary(segment)),
                style = MaterialTheme.typography.bodyLarge,
                color = quiet,
            )
        Text(
            when {
                steers -> "Talk to steer it. It hears you between steps."
                ownRun -> "Talk to it. It hears you when this run ends."
                // Its own run is over: there is nothing to steer, only a next turn to start.
                else -> "Talk to it. What you say starts its next turn."
            },
            style = MaterialTheme.typography.bodyLarge,
            color = quiet,
        )
        Surface(
            onClick = onStop,
            enabled = canOperate,
            // A Stop that cannot be pressed has to look it.
            modifier = Modifier.alpha(if (canOperate) 1f else DisabledAlpha),
            shape = CircleShape,
            color = Color(0xD008071A),
            contentColor = Color.White,
        ) {
            Row(
                Modifier.height(40.dp).padding(start = 12.dp, end = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Default.Stop, null, Modifier.size(18.dp))
                Text("Stop", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** A subagent or a side chat of this conversation waits on you: the answer is given in its own chat. */
@Composable
private fun TabletopAskingCard(label: String, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    TabletopCard(modifier, resin = Auro.Rose) {
        Text(label, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Medium)
        Text(
            "It has stopped on something only you can settle.",
            style = MaterialTheme.typography.bodyLarge,
            color = Color.White.copy(alpha = .78f),
        )
        Spacer(Modifier.height(4.dp))
        Surface(
            onClick = onOpen,
            shape = CircleShape,
            color = Color.White,
            contentColor = ResinInk,
            modifier = Modifier.fillMaxWidth().height(56.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text("Open it", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun TabletopContextCard(
    projectLabel: String?,
    modelLabel: String,
    modeLabel: String,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    TabletopCard(modifier) {
        Text("Ready when you are", style = MaterialTheme.typography.headlineSmall)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            projectLabel?.let { ContextChip(DockChip(it, Icons.Outlined.Folder, "Project $it", null)) }
            ContextChip(DockChip(modelLabel, Icons.Outlined.AutoAwesome, "Model $modelLabel", null))
            ContextChip(DockChip(modeLabel, Icons.Outlined.Shield, modeLabel, null))
        }
    }
}

@Composable
private fun TabletopCard(
    modifier: Modifier = Modifier,
    /** A card that carries a live action is resin, lights the half behind it, and reads in white. */
    resin: AuroPalette? = null,
    body: @Composable ColumnScope.() -> Unit,
) {
    if (resin != null) {
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            Column(
                modifier
                    .auroFlow(resin, cornerRadius = 32.dp, ambient = AmbientGlow(.7f, reachX = 48.dp, reachY = 48.dp, spread = .35f))
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                content = body,
            )
        }
        return
    }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(32.dp),
        modifier = modifier,
    ) {
        Column(
            Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            content = body,
        )
    }
}

@Composable
private fun MicColumn(
    voice: VoiceInput,
    speaking: Boolean,
    enabled: Boolean,
    compact: Boolean,
    /** The agent is working, speaking or waiting on you: the mic's resin flows and glows. */
    live: Boolean,
    onStart: (hold: Boolean) -> Unit,
    onPause: () -> Unit,
    onKeyboard: () -> Unit,
    attach: AttachSources,
) {
    val outer = if (compact) 150.dp else 200.dp
    val halo = if (compact) 124.dp else 160.dp
    val button = if (compact) 96.dp else 120.dp
    val corner = if (compact) 36.dp else 44.dp
    val icon = if (compact) 44.dp else 52.dp
    Column(
        Modifier.width(if (compact) 176.dp else 260.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 16.dp),
    ) {
        val pushToTalk = rememberPushToTalk(voice)
        Box(
            Modifier.size(outer).releaseEndsHold(pushToTalk),
            contentAlignment = Alignment.Center,
        ) {
            // One button whose role changes with listening, so its resin and its light carry on
            // rather than starting over each time a capture begins or ends.
            val listening = voice.listening
            VoiceHeroButton(
                if (listening) Icons.Default.GraphicEq else Icons.Default.Mic,
                if (listening) "Listening. Tap to send now" else "Talk to the agent",
                enabled = listening || enabled,
                onTap = { if (listening) voice.finish(VoiceFinish.Send) else onStart(false) },
                onHoldStart =
                    if (listening) null
                    else ({
                        pushToTalk.begin()
                        onStart(true)
                    }),
                onHoldEnd = pushToTalk::release,
                buttonSize = button,
                haloSize = halo,
                corner = corner,
                iconSize = icon,
                resin = true,
                live = listening || live,
            )
        }
        Text(
            when {
                voice.listening -> "Listening…"
                speaking -> "Speaking…"
                else -> voice.error ?: "Tap to talk"
            },
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp),
            color =
                if (voice.error != null && !voice.listening) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurface,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 16.dp)) {
            val side = if (compact) 48.dp else 56.dp
            DockCircleButton(Icons.Outlined.Keyboard, "Type instead", onKeyboard, size = side)
            DockCircleButton(
                Icons.Default.Pause,
                if (voice.listening) "Stop listening" else "Stop speaking",
                onPause,
                enabled = voice.listening || speaking,
                size = side,
            )
            AttachMenu(attach) { open ->
                DockCircleButton(
                    Icons.Outlined.AddPhotoAlternate,
                    "Attach image or file",
                    open,
                    enabled = enabled,
                    size = side,
                )
            }
        }
    }
}

@Composable
private fun HeardCard(
    lastSent: String?,
    voice: VoiceInput,
    handsFree: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(color = colors.surfaceContainerLowest, shape = RoundedCornerShape(32.dp), modifier = modifier) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (lastSent != null) {
                Text(
                    "You",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurfaceVariant,
                )
                Text(
                    lastSent,
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp, lineHeight = 25.sp),
                    fontWeight = FontWeight.Normal,
                    color = colors.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                HorizontalDivider(color = colors.outlineVariant)
            }
            if (voice.listening) {
                Text(
                    "Hearing now",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = voiceInk(),
                )
                Text(
                    joinSpeech(voice.transcript, voice.partial).ifEmpty { "…" },
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
                Waveform(
                    voice.levels.takeLast(18),
                    barWidth = 4.dp,
                    gap = 3.dp,
                    maxHeight = 30.dp,
                    minHeight = 6.dp,
                    color = colors.primary,
                    ink = liveInk(),
                )
            } else
                Text(
                    if (handsFree) "I'll listen when the agent needs you."
                    else "Turn on Hands-free to talk without touching the screen.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.onSurfaceVariant,
                )
        }
    }
}
