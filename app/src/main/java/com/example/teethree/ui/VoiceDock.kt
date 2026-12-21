package com.example.teethree.ui

import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.material3.LocalTextStyle
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.core.Animatable
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.foundation.border
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.sp
import android.os.SystemClock
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Stable
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

@Immutable
internal data class DockChip(
    val label: String,
    val icon: ImageVector,
    val description: String,
    val onClick: (() -> Unit)?,
)

internal enum class VoiceTarget(val caption: String) {
    NewTask("new task"),
    Reply("reply"),
    Offline("queued reply"),
    Approval("answering approval"),
    Steering("steering current run"),
}

internal val LocalCompactDock = androidx.compose.runtime.compositionLocalOf { false }

/**
 * The list behind the dock is scrolling. The idle dock turns see-through instead of changing
 * size, so the rows read through it and nothing jumps under the finger.
 */
internal val LocalDockScrolling = androidx.compose.runtime.compositionLocalOf { false }

/** How much of the idle dock is left while the list behind it scrolls. */
private const val ScrollingDockAlpha = .18f

/**
 * How long the dock stays see-through once the list stops. Flicking through a long list stops and
 * starts many times; the dock waits for the reading to settle instead of blinking in between.
 */
private const val DockReturnDelayMs = 900L

/**
 * The voice-first composer: one large mic, with the keyboard and attachments a tap away. While a
 * capture runs it becomes the listening panel, or the slim live bar in hands-free mode so the
 * conversation stays readable.
 */
@Composable
internal fun VoiceDock(
    voice: VoiceInput,
    onStartVoice: (hold: Boolean) -> Unit,
    onKeyboard: () -> Unit,
    attach: AttachSources,
    enabled: Boolean,
    attachEnabled: Boolean,
    chips: List<DockChip>,
    target: VoiceTarget,
    modifier: Modifier = Modifier,
    draftPreview: String = "",
    onSend: (() -> Unit)? = null,
    sendEnabled: Boolean = false,
    sendDescription: String = "Send",
    compactListening: Boolean = false,
    compactLabel: String = "Listening…",
    /** An action is under way (the agent works or waits on you): the mic's resin flows and glows. */
    live: Boolean = false,
    /** Whether [topContent] has anything to show. */
    hasTopContent: Boolean = false,
    /** What the agent is doing right now, with Stop: it leads the sheet in a running conversation. */
    liveStep: (@Composable () -> Unit)? = null,
    liveHint: String? = null,
    topContent: @Composable ColumnScope.() -> Unit = {},
    /** A message the agent guesses comes next, shown while the draft is empty. */
    suggestion: String? = null,
    onUseSuggestion: () -> Unit = {},
    /** Takes the context row's place above the controls, e.g. the new task's model switch. */
    header: (@Composable () -> Unit)? = null,
) {
    val pushToTalk = rememberPushToTalk(voice)
    val scrolling = LocalDockScrolling.current
    var settling by remember { mutableStateOf(false) }
    LaunchedEffect(scrolling) {
        if (scrolling) settling = true
        else {
            delay(DockReturnDelayMs)
            settling = false
        }
    }
    // Listening always shows the whole sheet: it is what you are talking to.
    val faded = settling && !voice.listening
    // It eases away as the list starts moving and drifts back slowly once it has rested.
    val alpha by animateFloatAsState(
        if (faded) ScrollingDockAlpha else 1f,
        tween(if (faded) 320 else 650, easing = FastOutSlowInEasing),
        label = "dock-scroll-fade",
    )
    Box(
        modifier
            .fillMaxWidth()
            // Each draw takes the alpha on its own: an offscreen layer would clip the shadow.
            .graphicsLayer {
                this.alpha = alpha
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }
            .releaseEndsHold(pushToTalk)
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp)
    ) {
        when {
            voice.listening && compactListening ->
                LiveVoiceBar(voice, compactLabel, onKeyboard = {
                    voice.cancel()
                    onKeyboard()
                })
            voice.listening ->
                ListeningPanel(
                    voice,
                    target,
                    onEdit = { voice.finish(VoiceFinish.Edit) },
                    chips = chips,
                )
            else ->
                IdleDock(
                    voice,
                    pushToTalk,
                    onStartVoice,
                    onKeyboard,
                    attach,
                    enabled,
                    attachEnabled,
                    chips,
                    target,
                    draftPreview,
                    onSend,
                    sendEnabled,
                    sendDescription,
                    live,
                    hasTopContent,
                    topContent,
                    liveStep,
                    liveHint,
                    suggestion,
                    onUseSuggestion,
                    header,
                )
        }
    }
}

@Composable
private fun IdleDock(
    voice: VoiceInput,
    pushToTalk: PushToTalk,
    onStartVoice: (hold: Boolean) -> Unit,
    onKeyboard: () -> Unit,
    attach: AttachSources,
    enabled: Boolean,
    attachEnabled: Boolean,
    chips: List<DockChip>,
    target: VoiceTarget,
    draftPreview: String,
    onSend: (() -> Unit)?,
    sendEnabled: Boolean,
    sendDescription: String,
    live: Boolean,
    hasTopContent: Boolean,
    topContent: @Composable ColumnScope.() -> Unit,
    liveStep: (@Composable () -> Unit)?,
    liveHint: String?,
    suggestion: String?,
    onUseSuggestion: () -> Unit,
    header: (@Composable () -> Unit)?,
) {
    val compact = LocalCompactDock.current && draftPreview.isBlank() && liveStep == null
    val shape = RoundedCornerShape(36.dp)
    // One sheet holds the whole composer: where the message goes, then the ways to say it, with
    // talking as the one bright control. It is resin like every surface that acts for you, and
    // it flows and lights the screen only while an agent is working or waiting.
    OnResin {
        Column(
            Modifier.fillMaxWidth()
                .auroFlow(
                    if (liveStep != null) Auro.Steer else Auro.Composer,
                    cornerRadius = 36.dp,
                    ambient = AmbientGlow(.86f, spread = .62f).takeIf { live },
                    shadowAlpha = .4f, shadowBlur = 32.dp, shadowOffset = 14.dp,
                )
                .border(1.dp, Color(0x387BCBFF), shape)
                .animateContentSize()
                .testTag("voice-dock")
                // The running sheet carries the step, the model switch and the controls: it sits tighter.
                .padding(start = 20.dp, end = 18.dp, top = if (liveStep != null) 16.dp else 18.dp, bottom = if (liveStep != null) 14.dp else 18.dp),
            verticalArrangement = Arrangement.spacedBy(if (liveStep != null) 12.dp else 16.dp),
        ) {
            if (hasTopContent) Column { topContent() }
            if (draftPreview.isNotBlank())
                // Words already in the draft (spoken or typed): tap to edit, or send them as they are.
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        draftPreview,
                        Modifier.weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClickLabel = "Edit draft", onClick = onKeyboard)
                            .padding(vertical = 4.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = .86f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (onSend != null)
                        Box(
                            Modifier.size(44.dp).clip(CircleShape)
                                .background(Color.White.copy(alpha = if (sendEnabled) 1f else .4f))
                                .clickable(enabled = sendEnabled, role = Role.Button, onClick = onSend)
                                .semantics { contentDescription = sendDescription }
                                .testTag("voice-dock-send"),
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Default.ArrowUpward, null, Modifier.size(20.dp), tint = ResinInkDark) }
                }
            else if (suggestion != null && liveStep == null)
                // What the agent guesses you'll ask next: tap to put it in the draft, then send or edit.
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = enabled, role = Role.Button, onClickLabel = "Use the suggested message", onClick = onUseSuggestion)
                        .padding(vertical = 4.dp)
                        .testTag("voice-dock-suggestion"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        suggestion,
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = .62f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "Use",
                        Modifier.clip(CircleShape)
                            .background(Color.White.copy(alpha = .14f))
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                        fontSize = 13.sp,
                        color = Color.White.copy(alpha = if (enabled) .92f else .5f),
                    )
                }
            // Why the mic did not work needs the full sentence, so it gets the full width.
            voice.error?.let { message ->
                Text(
                    message,
                    Modifier.fillMaxWidth().testTag("voice-dock-error"),
                    fontSize = 12.5.sp,
                    lineHeight = 16.sp,
                    color = Color(0xFFFFB3C7),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // In a running conversation the sheet leads with what the agent is doing.
            if (liveStep != null) liveStep()
            else if (header != null) header()
            else if (!compact) DockContextRow(chips, target)
            DockActions(
                pushToTalk, onStartVoice, onKeyboard, attach, enabled, attachEnabled, chips,
                talkLabel = if (target == VoiceTarget.Steering) "Steer" else "Talk",
                typeLabel = if (draftPreview.isNotBlank()) "Edit" else "Type",
                compactHeight = liveStep != null,
            )
            val hint = when {
                liveStep != null -> liveHint
                target == VoiceTarget.Offline && !compact -> "Queued until you reconnect"
                else -> null
            }
            if (hint != null)
                Text(
                    hint,
                    Modifier.fillMaxWidth(),
                    fontSize = 12.sp,
                    lineHeight = 14.sp,
                    color = Color.White.copy(alpha = .69f),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
        }
    }
}

/** Where the message goes and how the agent will handle it, and what kind of message it is. */
@Composable
private fun DockContextRow(chips: List<DockChip>, target: VoiceTarget) {
    val place = chips.firstOrNull { it.icon == Icons.Outlined.Folder }
    val rest = chips.filter { it !== place }.joinToString(" · ") { it.label }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (place != null) {
                Icon(Icons.Outlined.Folder, null, Modifier.size(15.dp), tint = Color.White.copy(alpha = .78f))
                // A very long project name ends in an ellipsis and still leaves the model a little room.
                Text(place.label, Modifier.widthIn(max = 170.dp), fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            // The model and mode give way first when the row runs out of room.
            if (rest.isNotBlank())
                Text(
                    if (place != null) "· $rest" else rest,
                    Modifier.weight(1f, fill = false),
                    fontSize = 12.5.sp,
                    color = Color.White.copy(alpha = .69f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
        }
        Text(
            when (target) {
                VoiceTarget.NewTask -> "New task"
                VoiceTarget.Offline -> "Queued"
                VoiceTarget.Approval -> "Answer"
                else -> "Reply"
            },
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = DockAccent,
            maxLines = 1,
        )
    }
}

internal val DockAccent = Color(0xFF9FE9F5)
private val DockControl = Color(0x9908071A)
private val DockControlEdge = Color(0x2EFFFFFF)

/** Attach, type, talk and the task's settings: talking is the bright one. */
@Composable
private fun DockActions(
    pushToTalk: PushToTalk,
    onStartVoice: (hold: Boolean) -> Unit,
    onKeyboard: () -> Unit,
    attach: AttachSources,
    enabled: Boolean,
    attachEnabled: Boolean,
    chips: List<DockChip>,
    talkLabel: String,
    typeLabel: String,
    compactHeight: Boolean,
) {
    val height = if (compactHeight) 48.dp else 50.dp
    val gap = if (compactHeight) 8.dp else 10.dp
    val options = chips.filter { it.onClick != null }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val typeStyle = LocalTextStyle.current.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium)
        val measurer = rememberTextMeasurer()
        val typeWidth = with(LocalDensity.current) {
            remember(typeLabel, typeStyle) { measurer.measure(typeLabel, typeStyle, maxLines = 1).size.width }.toDp()
        }
        // A narrow phone keeps the keyboard button as its icon, never as a clipped word: the
        // round buttons, the gaps, a talk button of at least 100 dp and the pill around the label.
        val round = if (options.isEmpty()) 1 else 2
        val labelled = maxWidth >= height * round + gap * (round + 1) + 100.dp + 55.dp + typeWidth
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(gap)) {
            AttachMenu(attach) { open ->
                Box(
                    Modifier.size(height).clip(CircleShape).background(DockControl)
                        .border(1.dp, DockControlEdge, CircleShape)
                        .clickable(enabled = attachEnabled, role = Role.Button, onClick = open)
                        .semantics { contentDescription = "Attach image or file" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.Add, null, Modifier.size(22.dp),
                        tint = Color.White.copy(alpha = if (attachEnabled) 1f else .38f))
                }
            }
            Row(
                Modifier.height(height).clip(CircleShape).background(DockControl)
                    .border(1.dp, DockControlEdge, CircleShape)
                    .clickable(role = Role.Button, onClick = onKeyboard)
                    .semantics(mergeDescendants = true) { contentDescription = "Type instead" }
                    .padding(start = if (labelled) 14.dp else (height - 19.dp) / 2, end = if (labelled) 16.dp else (height - 19.dp) / 2),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Outlined.Keyboard, null, Modifier.size(19.dp), tint = Color.White.copy(alpha = .85f))
                if (labelled) Text(typeLabel, color = Color.White, style = typeStyle, maxLines = 1, softWrap = false)
            }
            // Tap to dictate, hold for push-to-talk.
            var pressed by remember { mutableStateOf(false) }
            val scale by animateFloatAsState(if (pressed) 0.97f else 1f, label = "talk-press")
            Row(
                Modifier.weight(1f).height(height).scale(scale).clip(CircleShape)
                    .background(Color.White.copy(alpha = if (enabled) 1f else .4f))
                    .voicePress(
                        "Talk to the agent",
                        enabled,
                        onTap = { onStartVoice(false) },
                        onHoldStart = {
                            pushToTalk.begin()
                            onStartVoice(true)
                        },
                        onHoldEnd = pushToTalk::release,
                        onPressed = { pressed = it },
                    )
                    .testTag("voice-mic"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
            ) {
                Icon(Icons.Default.Mic, null, Modifier.size(20.dp), tint = ResinInkDark)
                Text(talkLabel, color = ResinInkDark, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
            // The tune mark promises a menu: only show it when there is one to open.
            if (options.isNotEmpty()) {
                var menu by remember { mutableStateOf(false) }
                Box(
                    Modifier.size(height).clip(CircleShape).background(DockControl)
                        .border(1.dp, DockControlEdge, CircleShape)
                        .clickable(onClickLabel = "Task options", role = Role.Button) { menu = true }
                        .semantics { contentDescription = "Task options" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.Tune, null, Modifier.size(20.dp), tint = Color.White.copy(alpha = .85f))
                    // The menu floats over the app, not on the resin: it takes the app's colours.
                    OffResin {
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            options.forEach { chip ->
                                DropdownMenuItem(
                                    text = { Text(chip.label) },
                                    leadingIcon = { Icon(chip.icon, null) },
                                    onClick = {
                                        menu = false
                                        chip.onClick?.invoke()
                                    },
                                    modifier = Modifier.semantics { contentDescription = chip.description },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ListeningPanel(
    voice: VoiceInput,
    target: VoiceTarget,
    chips: List<DockChip> = emptyList(),
    onEdit: () -> Unit,
) {
    val onResin = Color.White
    CompositionLocalProvider(LocalContentColor provides onResin) {
        Column(
            Modifier.fillMaxWidth()
                .dimBehind()
                .auroFlow(
                    Auro.Listening, cornerRadius = 40.dp,
                    // Above the scrim that dims the screen, so its light is not dimmed with it.
                    ambient = AmbientGlow(.88f, spread = .66f, level = { voice.recentLevel() }, inFront = true),
                    shadowAlpha = .44f, shadowBlur = 36.dp, shadowOffset = 16.dp,
                )
                .border(1.dp, Color(0x387BCBFF), RoundedCornerShape(40.dp))
                .testTag("voice-listening")
                .padding(start = 24.dp, end = 22.dp, top = 22.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(Modifier.size(9.dp).dropShadow(CircleShape, Shadow(8.dp, RecordingRed.copy(alpha = .67f)))
                    .background(RecordingRed, CircleShape))
                Text("Listening", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "· ${target.caption}",
                    Modifier.weight(1f),
                    fontSize = 14.sp,
                    color = onResin.copy(alpha = .69f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    elapsedLabel(voice.startedAt),
                    fontSize = 14.sp,
                    fontFamily = T3MonoFontFamily,
                    color = onResin.copy(alpha = .82f),
                )
            }
            LiveTranscript(voice)
            Box(Modifier.fillMaxWidth().height(52.dp), contentAlignment = Alignment.Center) {
                Waveform(
                    voice.levels,
                    barWidth = 4.dp,
                    gap = 4.dp,
                    maxHeight = 44.dp,
                    minHeight = 6.dp,
                    color = onResin,
                    spectrum = true,
                )
            }
            if (chips.isNotEmpty())
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    chips.forEach { chip ->
                        Row(
                            Modifier.height(32.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(ResinPill)
                                .border(1.dp, onResin.copy(alpha = .18f), RoundedCornerShape(18.dp))
                                .padding(start = 10.dp, end = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(chip.icon, null, Modifier.size(16.dp), tint = onResin.copy(alpha = .82f))
                            Text(chip.label, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                        }
                    }
                }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ResinPillButton(Icons.Default.Close, "Cancel", "Discard what you said") { voice.cancel() }
                ResinPillButton(Icons.Outlined.Edit, "Edit", "Edit before sending", onEdit)
                Row(
                    Modifier.weight(1f).height(56.dp)
                        .clip(CircleShape)
                        .background(onResin)
                        .clickable(role = Role.Button) { voice.finish(VoiceFinish.Send) }
                        .semantics(mergeDescendants = true) { contentDescription = "Send now" }
                        .testTag("voice-send"),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.ArrowUpward, null, Modifier.size(22.dp), tint = ResinInkDark)
                    Text("Send", Modifier.padding(start = 6.dp), color = ResinInkDark,
                        fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Text(
                "Pause to send · say “cancel” to discard",
                Modifier.fillMaxWidth(),
                fontSize = 12.sp,
                color = onResin.copy(alpha = .78f),
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * While you speak, everything above the sheet steps back behind a scrim, so the transcript leads.
 * Drawn from the sheet outwards (it sits in the dock, over the screen), fading in as it opens.
 */
@Composable
private fun Modifier.dimBehind(): Modifier {
    val scrim = MaterialTheme.colorScheme.surface
    val shown = remember { Animatable(0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, tween(300)) }
    return drawBehind {
        val reach = 4000.dp.toPx()
        val side = 200.dp.toPx()
        drawRect(
            scrim.copy(alpha = .72f * shown.value),
            topLeft = Offset(-side, -reach),
            size = Size(size.width + 2 * side, reach + size.height + side),
        )
    }
}

/** How loud the last moments of speech were, 0..1, for light that swells with the voice. */
internal fun VoiceInput.recentLevel(): Float {
    val recent = levels.takeLast(3)
    return if (recent.isEmpty()) 0f else recent.average().toFloat()
}

private val RecordingRed = Color(0xFFFF4F6D)
private val ResinPill = Color(0x9908071A)
private val ResinInkDark = Color(0xFF0B0C10)

@Composable
private fun ResinPillButton(icon: ImageVector, label: String, description: String, onClick: () -> Unit) {
    Row(
        Modifier.height(56.dp)
            .clip(CircleShape)
            .background(ResinPill)
            .border(1.dp, Color.White.copy(alpha = .18f), CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = description }
            .padding(start = 14.dp, end = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = Color.White)
        Text(label, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun LiveTranscript(voice: VoiceInput) {
    val colors = MaterialTheme.colorScheme
    val scroll = rememberScrollState()
    LaunchedEffect(voice.transcript, voice.partial) { scroll.animateScrollTo(scroll.maxValue) }
    Column(
        Modifier.fillMaxWidth().heightIn(max = 180.dp).verticalScroll(scroll),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        val style = MaterialTheme.typography.headlineSmall.copy(
            fontSize = 27.sp, lineHeight = 32.sp, fontWeight = FontWeight.Medium,
        )
        val ink = LocalContentColor.current
        if (voice.transcript.isEmpty() && voice.partial.isEmpty())
            Text("Go ahead, I'm listening…", style = style, color = ink.copy(alpha = .7f))
        if (voice.transcript.isNotEmpty())
            Text(voice.transcript, style = style, color = ink)
        if (voice.partial.isNotEmpty()) Text(voice.partial, style = style, color = ink.copy(alpha = .7f))
    }
}

/** Hands-free capture: a slim bar, so the approval card and the reply stay in view. */
@Composable
private fun LiveVoiceBar(voice: VoiceInput, label: String, onKeyboard: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        color = Color.Transparent,
        contentColor = Color.White,
        shape = RoundedCornerShape(36.dp),
        modifier =
            Modifier.fillMaxWidth()
                .auroFlow(
                    Auro.Listening, cornerRadius = 36.dp,
                    ambient = AmbientGlow(.8f, spread = .5f, level = { voice.recentLevel() }),
                    shadowBlur = 24.dp, shadowOffset = 10.dp,
                )
                .border(1.dp, Color(0x387BCBFF), RoundedCornerShape(36.dp))
                .testTag("voice-live-bar"),
    ) {
        Row(
            Modifier.height(72.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DockCircleButton(Icons.Outlined.Keyboard, "Type instead", onKeyboard, size = 48.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val heard = joinSpeech(voice.transcript, voice.partial)
                Text(
                    heard.ifEmpty { label },
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Waveform(
                    voice.levels.takeLast(18),
                    barWidth = 3.dp,
                    gap = 3.dp,
                    maxHeight = 14.dp,
                    spectrum = true,
                    minHeight = 4.dp,
                    color = colors.primary,
                )
            }
            Box(
                Modifier.size(56.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .clickable(role = Role.Button, onClickLabel = "Send now") {
                        voice.finish(VoiceFinish.Send)
                    }
                    .semantics { contentDescription = "Listening. Tap to send now" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.GraphicEq, null, Modifier.size(28.dp), tint = ResinInkDark)
            }
        }
    }
}

/** Shown above the reply that hands-free mode is reading aloud. */
@Composable
internal fun ReadingAloudRow(onSkip: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().padding(bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SpeakingWave()
        Text(
            "Reading aloud",
            Modifier.weight(1f),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            color = voiceInk(),
        )
        Surface(
            onClick = onSkip,
            shape = CircleShape,
            color = Color.Transparent,
            border = BorderStroke(1.dp, colors.outlineVariant),
        ) {
            Row(
                Modifier.height(32.dp).padding(start = 8.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(Icons.Default.SkipNext, null, Modifier.size(18.dp))
                Text("Skip", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
internal fun ContextChip(chip: DockChip) {
    val colors = MaterialTheme.colorScheme
    val content =
        @Composable {
            Row(
                Modifier.height(32.dp).padding(horizontal = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(chip.icon, null, Modifier.size(15.dp), tint = colors.onSurfaceVariant)
                Text(
                    chip.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    val shape = RoundedCornerShape(14.dp)
    val semantics = Modifier.semantics { contentDescription = chip.description }
    if (chip.onClick != null)
        Surface(
            onClick = chip.onClick,
            shape = shape,
            color = Color.Transparent,
            modifier = semantics,
        ) {
            content()
        }
    else Surface(shape = shape, color = Color.Transparent, modifier = semantics) { content() }
}

@Composable
internal fun DockCircleButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    size: Dp = 56.dp,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.size(size).semantics { contentDescription = description },
    ) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(24.dp)) }
    }
}

@Composable
private fun LabeledCircleButton(
    icon: ImageVector,
    label: String,
    description: String,
    onClick: () -> Unit,
) {
    Column(
        Modifier.width(72.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        DockCircleButton(icon, description, onClick)
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * The talk gesture: a tap runs [onTap]; with [onHoldStart], pressing past the long-press timeout
 * starts push-to-talk and lifting runs [onHoldEnd]. [onPressed] follows the finger for feedback.
 */
@Composable
internal fun Modifier.voicePress(
    description: String,
    enabled: Boolean,
    onTap: () -> Unit,
    onHoldStart: (() -> Unit)?,
    onHoldEnd: () -> Unit,
    onPressed: (Boolean) -> Unit,
): Modifier {
    val haptics = LocalHapticFeedback.current
    val tap by rememberUpdatedState(onTap)
    val holdStart by rememberUpdatedState(onHoldStart)
    val holdEnd by rememberUpdatedState(onHoldEnd)
    val press by rememberUpdatedState(onPressed)
    return semantics {
            role = Role.Button
            contentDescription = description
            if (enabled) {
                onClick {
                    tap()
                    true
                }
                if (onHoldStart != null)
                    onLongClick("Hold to talk") {
                        tap()
                        true
                    }
            }
        }
        .pointerInput(enabled, onHoldStart != null) {
            if (!enabled) return@pointerInput
            awaitEachGesture {
                awaitFirstDown()
                press(true)
                try {
                var released = false
                val up =
                    withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        waitForUpOrCancellation().also { released = true }
                    }
                val hold = holdStart
                when {
                    released -> if (up != null) tap()
                    hold == null -> if (waitForUpOrCancellation() != null) tap()
                    else -> {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        hold()
                        // Starting a capture usually swaps this button for the listening
                        // panel, which cancels this gesture: that is not a release, so only
                        // a real lift ends it here. [releaseEndsHold] on the container
                        // catches the lift after the swap.
                        if (waitForUpOrCancellation() != null) holdEnd()
                    }
                }
                } finally {
                    // Also when the gesture is cut off because this very press changed what the
                    // button is (it restarts): the button must not stay pressed.
                    press(false)
                }
            }
        }
}

/**
 * The 88dp primary button in its halo. A tap runs [onTap]; with [onHoldStart], pressing past the
 * long-press timeout starts push-to-talk and releasing runs [onHoldEnd].
 */
@Composable
internal fun VoiceHeroButton(
    icon: ImageVector,
    description: String,
    enabled: Boolean,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
    onHoldStart: (() -> Unit)? = null,
    onHoldEnd: () -> Unit = {},
    buttonSize: Dp = 88.dp,
    haloSize: Dp = 112.dp,
    corner: Dp = 32.dp,
    iconSize: Dp = 40.dp,
    resin: Boolean = false,
    /** While the agent is busy the resin flows and lights the dock around it. */
    live: Boolean = false,
    /** A ring in the screen's colour that cuts the button out of whatever it overlaps. */
    ring: Color? = null,
) {
    val colors = MaterialTheme.colorScheme
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (pressed) 0.94f else 1f, label = "voice-press")
    val shape = RoundedCornerShape(corner)
    Box(
        Modifier.size(haloSize),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier
                .size(buttonSize)
                .scale(scale)
                .then(
                    if (resin && enabled)
                        Modifier.auroFlow(
                            Auro.Orb, corner,
                            ambient = if (live) AmbientGlow(.78f, spread = .5f) else null,
                            moving = live,
                            shadowColor = Auro.Orb.field.accent, shadowAlpha = .4f, shadowBlur = 24.dp, shadowOffset = 2.dp,
                        )
                    else Modifier.clip(shape).background(if (enabled) colors.onSurface else colors.onSurface.copy(.12f))
                )
                .then(if (ring != null) Modifier.border(5.dp, ring, shape) else Modifier)
                .voicePress(description, enabled, onTap, onHoldStart, onHoldEnd) { pressed = it },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                null,
                Modifier.size(iconSize),
                tint = when {
                    resin && enabled -> Color.White
                    enabled -> colors.surface
                    else -> colors.onSurface.copy(alpha = 0.38f)
                },
            )
        }
    }
}

@Composable
internal fun Waveform(
    levels: List<Float>,
    barWidth: Dp,
    gap: Dp,
    maxHeight: Dp,
    minHeight: Dp,
    color: Color,
    modifier: Modifier = Modifier,
    spectrum: Boolean = false,
    /** Overrides [color] and [spectrum]. */
    ink: Brush? = null,
) {
    val brush = ink ?: if (spectrum) voiceSpectrum else androidx.compose.ui.graphics.SolidColor(color)
    val width = barWidth * levels.size + gap * (levels.size - 1).coerceAtLeast(0)
    Canvas(modifier.width(width).height(maxHeight)) {
        val bar = barWidth.toPx()
        val step = bar + gap.toPx()
        val min = minHeight.toPx()
        levels.forEachIndexed { index, level ->
            val height = min + (size.height - min) * level
            drawRoundRect(
                brush,
                topLeft = Offset(index * step, (size.height - height) / 2),
                size = Size(bar, height),
                cornerRadius = CornerRadius(bar / 2),
            )
        }
    }
}

/** A gently moving waveform for speech output, which has no input level to follow. */
@Composable
internal fun SpeakingWave(barWidth: Dp = 3.dp, maxHeight: Dp = 18.dp) {
    val phase = if (rememberReducedMotion()) 0f else
        rememberInfiniteTransition(label = "speaking")
            .animateFloat(
                0f,
                (2 * Math.PI).toFloat(),
                infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
                label = "speaking-phase",
            ).value
    // A slow sway rather than a bounce: the agent is talking, not alarming.
    val levels = List(8) { 0.35f + 0.65f * (0.5f + 0.5f * sin(phase + it * 0.8f)) }
    Waveform(
        levels,
        barWidth = barWidth,
        gap = barWidth,
        maxHeight = maxHeight,
        minHeight = maxHeight / 3.6f,
        color = Color.Unspecified,
        ink = liveInk(),
    )
}

@Composable
private fun elapsedLabel(startedAt: Long): String {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(startedAt) {
        while (true) {
            now = SystemClock.elapsedRealtime()
            delay(250)
        }
    }
    val seconds = ((now - startedAt) / 1000).coerceAtLeast(0)
    return "%d:%02d".format(seconds / 60, seconds % 60)
}

/**
 * Push-to-talk across the swap: holding the mic starts a capture, which replaces the mic with the
 * listening panel. The finger's eventual lift lands on whatever is there by then, so the release is
 * tracked on a container that outlives the swap (see [releaseEndsHold]).
 */
@Stable
internal class PushToTalk(private val voice: VoiceInput) {
    internal var holding = false

    fun begin() {
        holding = true
    }

    fun release() {
        if (!holding) return
        holding = false
        voice.finish(VoiceFinish.Send)
    }
}

@Composable
internal fun rememberPushToTalk(voice: VoiceInput): PushToTalk {
    val pushToTalk = remember(voice) { PushToTalk(voice) }
    // A capture that ended on its own (error, "Edit text") is no longer held.
    LaunchedEffect(voice.listening) { if (!voice.listening) pushToTalk.holding = false }
    return pushToTalk
}

/** Ends a held capture when every finger is up. Watches without consuming anything. */
internal fun Modifier.releaseEndsHold(pushToTalk: PushToTalk): Modifier =
    pointerInput(pushToTalk) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (pushToTalk.holding && event.changes.none { it.pressed }) pushToTalk.release()
            }
        }
    }
