package com.example.teethree.ui

import androidx.compose.foundation.border
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.sin

/*
 * Energy: the one place colour lives in Teethree.
 *
 * The rest of the interface is a cool near-black framework. Colour appears only as light, and only
 * while the agent is doing something you should know about: listening to you, working, or waiting
 * on you. Idle screens carry no gradients at all, so when light shows up it means something.
 *
 * Working and listening are violet rising into cyan; waiting on you is rose warming into coral.
 * Surfaces that carry the action itself are filled with flowing resin (AuroFlow.kt); this file
 * holds the softer light that spills onto the screen around them.
 */
internal object Energy {
    val Violet = Color(0xFF7B4DFF)
    val Indigo = Color(0xFF5B6CFF)
    val Cyan = Color(0xFF6FE3F0)
    val Rose = Color(0xFFFF3D7F)
    val Coral = Color(0xFFFF9A6B)
    /** Text tints for live states on the dark framework. */
    val VioletInk = Color(0xFF9C8CFF)
    val RoseInk = Color(0xFFFF7AA5)
    val CyanInk = Color(0xFF7FDDEB)
}

internal enum class EnergyMode(val palette: List<Color>) {
    /** Nothing to signal: no light. */
    Idle(listOf(Energy.Violet, Energy.Violet, Energy.Violet)),
    /** You are talking. Gathers presence with your voice. */
    Listening(listOf(Energy.Indigo, Energy.Cyan, Energy.Violet)),
    /** The agent is reasoning or running tools. Shifts slowly. */
    Working(listOf(Energy.Violet, Energy.Indigo, Energy.Violet)),
    /** The agent stopped to ask you something. Warm, so it reads as a call, not as progress. */
    NeedsYou(listOf(Energy.Rose, Energy.Coral, Energy.Rose)),
}

/** Light from within, bottom to top: used inside small marks and the live waveform. */
internal val voiceSpectrum = Brush.verticalGradient(listOf(Color.White, Color(0xFF8EEBFA)))

// Read the phase in draw, so moving light never recomposes the conversation.
@Composable
private fun energyPhase(active: Boolean, periodMs: Int = 3200): State<Float>? {
    if (!active || rememberReducedMotion()) return null
    return rememberInfiniteTransition(label = "agent energy").animateFloat(
        0f, 6.2831855f,
        infiniteRepeatable(tween(periodMs, easing = LinearEasing)),
        label = "phase",
    )
}

private fun intensityFor(mode: EnergyMode) = when (mode) {
    EnergyMode.Idle -> 0f
    EnergyMode.Listening -> .72f
    EnergyMode.Working -> .46f
    EnergyMode.NeedsYou -> .52f
}

/**
 * The agent's presence behind the composer: soft light that rises from the bottom edge of the
 * screen. It gathers as you speak ([level], 0..1, read during draw), drifts while the agent works,
 * turns warm when it needs you, and recedes as soon as there is nothing left to signal.
 *
 * Drawn outside the composable's bounds (upwards and down past the navigation bar), so apply it to
 * a full-width container that its parents don't clip.
 */
@Composable
internal fun Modifier.agentGlow(mode: EnergyMode, level: () -> Float = { 0f }): Modifier {
    val target = intensityFor(mode)
    val intensity by animateFloatAsState(
        target,
        // Arrive with some weight, leave quickly: the light gets out of the way of the answer.
        tween(if (target > 0f) 650 else 450, easing = FastOutSlowInEasing),
        label = "energy-intensity",
    )
    // Fade out in the colour it had; idle has no colour of its own.
    val lastLit = remember { arrayOf(EnergyMode.Listening) }
    if (mode != EnergyMode.Idle) lastLit[0] = mode
    val palette = lastLit[0].palette
    val c0 by animateColorAsState(palette[0], tween(700), label = "energy-0")
    val c1 by animateColorAsState(palette[1], tween(700), label = "energy-1")
    val c2 by animateColorAsState(palette[2], tween(700), label = "energy-2")
    val phase = energyPhase(intensity > .01f, periodMs = if (mode == EnergyMode.Listening) 5200 else 9000)
    val dark = MaterialTheme.colorScheme.surface.luminance() < .5f
    if (intensity <= .01f) return this
    return drawBehind {
        val t = phase?.value ?: 0f
        val voice = if (mode == EnergyMode.Listening) level().coerceIn(0f, 1f) else 0f
        drawEnergyField(
            listOf(c0, c1, c2), intensity, voice, t,
            alpha = if (dark) .42f else .3f,
            blend = if (dark) BlendMode.Screen else BlendMode.SrcOver,
        )
    }
}

private fun DrawScope.drawEnergyField(
    colors: List<Color>,
    intensity: Float,
    voice: Float,
    t: Float,
    alpha: Float,
    blend: BlendMode,
) {
    val w = size.width
    // Light sits just below the screen's bottom edge and blooms upwards past the composer, so
    // its brighter middle is level with the composer's top edge and the falloff rises above it.
    val baseline = size.height + 40.dp.toPx()
    val above = (70.dp.toPx() + 110.dp.toPx() * intensity) * (1f + .6f * voice)
    val reach = baseline + above
    for (i in colors.indices) {
        val drift = sin(t + i * 2.1f)
        val cx = w * (.16f + .34f * i) + drift * w * .07f
        val radius = w * (.40f + .05f * sin(t * .7f + i)) * (1f + .15f * voice)
        val squash = reach * (.92f + .08f * sin(t * .9f + i * 1.3f)) / radius
        val center = Offset(cx, baseline)
        val a = alpha * intensity.coerceAtMost(1f)
        scale(1f, squash, pivot = center) {
            drawCircle(
                Brush.radialGradient(
                    0f to colors[i].copy(alpha = a),
                    .6f to colors[i].copy(alpha = a * .7f),
                    .82f to colors[i].copy(alpha = a * .3f),
                    1f to colors[i].copy(alpha = 0f),
                    center = center,
                    radius = radius,
                ),
                radius = radius,
                center = center,
                blendMode = blend,
            )
        }
    }
}

/**
 * A small resin orb for lists and status lines: violet while the agent works, rose while it waits
 * on you. Idle draws nothing, so the slot stays empty rather than decorated.
 */
@Composable
internal fun EnergyOrb(mode: EnergyMode, modifier: Modifier = Modifier, size: Dp = 28.dp) {
    if (mode == EnergyMode.Idle) {
        Spacer(modifier.size(size))
        return
    }
    val palette = if (mode == EnergyMode.NeedsYou) Auro.RoseOrb else Auro.Orb
    Spacer(
        modifier.size(size).auroFlow(
            palette, cornerRadius = size / 2, bevel = size * .28f,
            glowAlpha = .4f, glowBlur = size / 2, glowOffset = 0.dp,
        )
    )
}

// The hung strokes mark, in a 170-unit box: three slanted bars hanging from one line, the middle
// one long. Centre lines from (x, top) to (x - dx, bottom), drawn with round caps.
private val markStrokes = listOf(
    floatArrayOf(39.57f, 28.97f, 6.8f, 34f),
    floatArrayOf(88.87f, 28.97f, 22.44f, 112.2f),
    floatArrayOf(138.17f, 28.97f, 6.8f, 34f),
)

/** The Teethree mark. Ink at rest; lit from within while the agent is speaking. */
@Composable
internal fun AgentMark(diameter: Dp, active: Boolean = false, tint: Color = Color.Unspecified) {
    val ink = if (tint.isSpecified) tint else MaterialTheme.colorScheme.onSurface
    Spacer(Modifier.size(diameter).drawWithCache {
        val brush = if (active) voiceSpectrum else SolidColor(ink)
        val unit = size.minDimension / 170f
        onDrawBehind {
            markStrokes.forEach { (x, top, dx, length) ->
                drawLine(
                    brush,
                    Offset(x * unit, top * unit),
                    Offset((x - dx) * unit, (top + length) * unit),
                    strokeWidth = 30f * unit,
                    cap = StrokeCap.Round,
                )
            }
        }
    })
}

/**
 * The composer's surface: a plain neutral container with no outline. Focus and typing are yours,
 * not the agent's, so they never light up; the agent's light comes from [agentGlow] behind it.
 */
@Composable
internal fun Modifier.agentPanel(radius: Dp): Modifier {
    val shape = RoundedCornerShape(radius)
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() < .5f
    return dropShadow(shape, Shadow(32.dp, Color.Black.copy(alpha = if (dark) .5f else .1f), offset = DpOffset(0.dp, 12.dp)))
        .glass(shape, tint = colors.surfaceBright, opacity = .97f)
        .border(1.dp, colors.onSurface.copy(alpha = if (dark) .12f else .08f), shape)
        .clip(shape)
}

/** A quiet neutral pill for status lines such as "Agent running". */
@Composable
internal fun Modifier.quietPill(): Modifier =
    background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(50))
