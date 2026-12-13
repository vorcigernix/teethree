package com.example.teethree.ui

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
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material3.FilledIconButton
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
import kotlin.math.abs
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

internal enum class VoiceTarget(val caption: String, val keyboardLabel: String) {
    NewTask("new task", "Start a task"),
    Reply("reply", "Reply"),
    Offline("queued reply", "Queue a reply"),
    Approval("answering approval", "Reply"),
    Steering("steering current run", "Steer the agent"),
}

internal val LocalCompactDock = androidx.compose.runtime.compositionLocalOf { false }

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
    onAttach: () -> Unit,
    enabled: Boolean,
    attachEnabled: Boolean,
    chips: List<DockChip>,
    hint: String,
    target: VoiceTarget,
    modifier: Modifier = Modifier,
    draftPreview: String = "",
    onSend: (() -> Unit)? = null,
    sendEnabled: Boolean = false,
    sendDescription: String = "Send",
    compactListening: Boolean = false,
    compactLabel: String = "Listening…",
    /** An action is under way (the agent works or waits on you): the mic turns to resin. */
    live: Boolean = false,
    topContent: @Composable ColumnScope.() -> Unit = {},
) {
    val pushToTalk = rememberPushToTalk(voice)
    Box(
        modifier
            .fillMaxWidth()
            .releaseEndsHold(pushToTalk)
            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 4.dp)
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
                    onAttach,
                    enabled,
                    attachEnabled,
                    chips,
                    hint,
                    target,
                    draftPreview,
                    onSend,
                    sendEnabled,
                    sendDescription,
                    live,
                    topContent,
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
    onAttach: () -> Unit,
    enabled: Boolean,
    attachEnabled: Boolean,
    chips: List<DockChip>,
    hint: String,
    target: VoiceTarget,
    draftPreview: String,
    onSend: (() -> Unit)?,
    sendEnabled: Boolean,
    sendDescription: String,
    live: Boolean,
    topContent: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val compact = LocalCompactDock.current && draftPreview.isBlank()
    Surface(
        color = Color.Transparent,
        contentColor = colors.onSurface,
        shape = RoundedCornerShape(36.dp),
        modifier = Modifier.agentPanel(36.dp).fillMaxWidth().testTag("voice-dock"),
    ) {
        Column(
            Modifier.padding(start = 4.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            topContent()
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
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (onSend != null)
                        FilledIconButton(
                            onClick = onSend,
                            enabled = sendEnabled,
                            modifier = Modifier.size(44.dp).testTag("voice-dock-send"),
                        ) {
                            Icon(Icons.Default.ArrowUpward, sendDescription, Modifier.size(20.dp))
                        }
                }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onAttach, enabled = attachEnabled) {
                    Icon(Icons.Outlined.Add, "Attach image or file", Modifier.size(26.dp))
                }
                // The words are the keyboard: tap them to type. The line under them names where
                // the message goes, or how to answer by voice while a request waits.
                val context = chips.joinToString(" · ") { it.label }
                val subline = when {
                    voice.error != null -> voice.error
                    target == VoiceTarget.Approval -> hint
                    target == VoiceTarget.Steering -> "It keeps working while you talk"
                    compact -> null
                    else -> context.ifBlank { hint }
                }
                Column(
                    Modifier.weight(1f).heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(onClick = onKeyboard)
                        .semantics(mergeDescendants = true) { contentDescription = "Type instead" }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                ) {
                    Text(
                        if (draftPreview.isNotBlank()) "Edit draft" else target.keyboardLabel,
                        fontSize = 16.sp,
                        color = colors.onSurface.copy(alpha = .85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (subline != null)
                        Text(
                            subline,
                            fontSize = 12.sp,
                            color = if (voice.error != null) colors.error else colors.outline,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                }
                VoiceHeroButton(
                    Icons.Default.Mic,
                    "Talk to the agent",
                    enabled = enabled,
                    onTap = { onStartVoice(false) },
                    onHoldStart = {
                        pushToTalk.begin()
                        onStartVoice(true)
                    },
                    onHoldEnd = pushToTalk::release,
                    buttonSize = if (compact) 48.dp else 54.dp,
                    haloSize = if (compact) 52.dp else 58.dp,
                    corner = 27.dp,
                    iconSize = 26.dp,
                    resin = live,
                    modifier = Modifier.testTag("voice-mic"),
                )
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
                .auroFlow(Auro.Violet, cornerRadius = 40.dp, bevel = 20.dp,
                    glowAlpha = .4f, glowBlur = 48.dp, glowOffset = 0.dp)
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
                .auroFlow(Auro.Violet, cornerRadius = 36.dp, bevel = 16.dp, glowAlpha = .3f, glowBlur = 32.dp, glowOffset = 0.dp)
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
        SpeakingWave(colors.primary)
        Text(
            "Reading aloud",
            Modifier.weight(1f),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = colors.primary,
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
) {
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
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
                        Modifier.auroFlow(Auro.Orb, corner, bevel = 10.dp, glowAlpha = .5f, glowBlur = 24.dp, glowOffset = 4.dp)
                    else Modifier.clip(shape).background(if (enabled) colors.onSurface else colors.onSurface.copy(.12f))
                )
                .semantics {
                    role = Role.Button
                    contentDescription = description
                    if (enabled) {
                        onClick {
                            onTap()
                            true
                        }
                        if (onHoldStart != null)
                            onLongClick("Hold to talk") {
                                onTap()
                                true
                            }
                    }
                }
                .pointerInput(enabled, onHoldStart != null) {
                    if (!enabled) return@pointerInput
                    awaitEachGesture {
                        awaitFirstDown()
                        pressed = true
                        var released = false
                        val up =
                            withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                waitForUpOrCancellation().also { released = true }
                            }
                        when {
                            released -> if (up != null) onTap()
                            onHoldStart == null -> if (waitForUpOrCancellation() != null) onTap()
                            else -> {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onHoldStart()
                                // Starting a capture usually swaps this button for the listening
                                // panel, which cancels this gesture: that is not a release, so only
                                // a real lift ends it here. [releaseEndsHold] on the container
                                // catches the lift after the swap.
                                if (waitForUpOrCancellation() != null) onHoldEnd()
                            }
                        }
                        pressed = false
                    }
                },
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
) {
    val brush = if (spectrum) voiceSpectrum else androidx.compose.ui.graphics.SolidColor(color)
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
internal fun SpeakingWave(color: Color, barWidth: Dp = 3.dp, maxHeight: Dp = 18.dp) {
    val phase = if (rememberReducedMotion()) 0f else
        rememberInfiniteTransition(label = "speaking")
            .animateFloat(
                0f,
                (2 * Math.PI).toFloat(),
                infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart),
                label = "speaking-phase",
            ).value
    val levels = List(8) { 0.25f + 0.75f * abs(sin(phase + it * 0.8f)) }
    Waveform(
        levels,
        barWidth = barWidth,
        gap = barWidth,
        maxHeight = maxHeight,
        minHeight = maxHeight / 3.6f,
        color = color,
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
