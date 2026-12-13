package com.example.teethree.ui

import androidx.compose.foundation.border
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/*
 * Energy: the one place colour lives in Teethree.
 *
 * The rest of the interface is a cool near-black framework. Colour appears only as light, and only
 * while the agent is doing something you should know about: listening to you, working, or waiting
 * on you. Idle screens carry no gradients at all, so when light shows up it means something.
 *
 * Working and listening are violet rising into cyan; waiting on you is rose warming into coral.
 * Surfaces that carry the action itself are filled with flowing resin, and light the screen
 * behind them (AuroFlow.kt); this file holds the colours and the small marks.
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

internal enum class EnergyMode {
    /** Nothing to signal: no light. */
    Idle,
    /** You are talking. */
    Listening,
    /** The agent is reasoning or running tools. */
    Working,
    /** The agent stopped to ask you something. Warm, so it reads as a call, not as progress. */
    NeedsYou,
}

/** Text tint for work in progress: a running step, the live step of a running task. */
@Composable
internal fun workingInk(): Color =
    if (MaterialTheme.colorScheme.surface.luminance() < .5f) Color(0xFFB9B4F5) else Color(0xFF5646D0)

/** Text tint for something that is waiting on you. */
@Composable
internal fun attentionInk(): Color =
    if (MaterialTheme.colorScheme.surface.luminance() < .5f) Energy.RoseInk else Color(0xFFC2255C)

/** Text tint for the agent's voice: what it is saying or reading aloud right now. */
@Composable
internal fun voiceInk(): Color =
    if (MaterialTheme.colorScheme.surface.luminance() < .5f) Energy.CyanInk else Color(0xFF187A90)

/** Light from within, bottom to top: used inside small marks and the live waveform. */
internal val voiceSpectrum = Brush.verticalGradient(listOf(Color.White, Color(0xFF8EEBFA)))

/**
 * A small resin orb for lists and status lines: violet while the agent works, rose while it waits
 * on you. Idle draws nothing, so the slot stays empty rather than decorated.
 */
@Composable
internal fun EnergyOrb(
    mode: EnergyMode,
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
    /** False holds the resin still, for a state we only know from a saved copy. */
    moving: Boolean = true,
) {
    if (mode == EnergyMode.Idle) {
        Spacer(modifier.size(size))
        return
    }
    val palette = if (mode == EnergyMode.NeedsYou) Auro.RoseOrb else Auro.Orb
    Spacer(
        modifier.size(size).auroFlow(
            palette, cornerRadius = size / 2, bevel = size * .25f, moving = moving,
            shadowColor = palette.glow.a, shadowAlpha = .27f, shadowBlur = size * .45f, shadowOffset = 0.dp,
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
    val live = liveInk()
    Spacer(Modifier.size(diameter).drawWithCache {
        val brush = if (active) live else SolidColor(ink)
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
 * not the agent's, so they never light up; the agent's light lies behind it.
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
