package com.example.teethree.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

/*
 * Progress in the Aurō language. Stock Material indicators (bars in the primary colour, the wavy
 * line, spinning arcs) say "loading" in a voice the rest of the app no longer uses. Here activity
 * is light: a thread of violet-to-cyan light for anything linear, a ring a light travels round
 * for anything small and circular. Both hold still when animations are turned off.
 */

/** Violet into cyan: the colour of work in progress. */
internal val ProgressLight = listOf(Energy.Violet, Energy.Cyan)

/**
 * A thread of light. Without [progress] it is indeterminate: a soft segment travels along the
 * track for as long as the work lasts. With [progress] (0..1, read during draw) the track fills
 * from the start.
 */
@Composable
internal fun AuroProgressLine(
    modifier: Modifier = Modifier,
    progress: (() -> Float)? = null,
    height: Dp = 3.dp,
    colors: List<Color> = ProgressLight,
) {
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = .08f)
    val travel =
        if (progress != null || rememberReducedMotion()) null
        else rememberInfiniteTransition(label = "progress").animateFloat(
            0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "travel",
        )
    Box(
        modifier
            .height(height)
            .semantics {
                progressBarRangeInfo =
                    if (progress != null) ProgressBarRangeInfo(progress().coerceIn(0f, 1f), 0f..1f)
                    else ProgressBarRangeInfo.Indeterminate
            }
            .clip(CircleShape)
            .background(track)
            .drawBehind {
                val radius = CornerRadius(size.height)
                if (progress != null) {
                    val w = size.width * progress().coerceIn(0f, 1f)
                    if (w > 0f)
                        drawRoundRect(
                            // The gradient spans the whole track, so the fill warms up as it grows.
                            Brush.horizontalGradient(colors, startX = 0f, endX = size.width),
                            size = Size(w, size.height),
                            cornerRadius = radius,
                        )
                } else {
                    val t = travel?.value ?: .25f
                    val w = size.width * .48f
                    val x = -w + (size.width + w) * t
                    drawRoundRect(
                        Brush.horizontalGradient(colors, startX = x, endX = x + w),
                        topLeft = Offset(x, 0f),
                        size = Size(w, size.height),
                        cornerRadius = radius,
                    )
                }
            }
    )
}

/**
 * A meter: how much of something is left or used. It is a value, not activity, so it is drawn in
 * plain ink and keeps the violet-to-cyan light for work that is actually in progress.
 */
@Composable
internal fun MeterLine(progress: () -> Float, modifier: Modifier = Modifier, height: Dp = 3.dp) {
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    AuroProgressLine(modifier, progress, height, colors = listOf(ink, ink))
}

/**
 * A small ring with a light travelling round it: the spinner for anything that is busy but is
 * not the agent itself (loading a list, saving, connecting). The agent's own work is shown by
 * [EnergyOrb] and the live step bar instead.
 */
@Composable
internal fun AuroSpinner(
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
    strokeWidth: Dp = 2.dp,
    colors: List<Color> = ProgressLight,
) {
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = .1f)
    val turn =
        if (rememberReducedMotion()) null
        else rememberInfiniteTransition(label = "spinner").animateFloat(
            0f, 360f, infiniteRepeatable(tween(1500, easing = LinearEasing)), label = "turn",
        )
    Spacer(
        modifier
            .size(size)
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate }
            // Turning the layer, not redrawing: the ring is drawn once and the frames in between
            // cost nothing but a rotation.
            .graphicsLayer { rotationZ = turn?.value ?: 300f }
            .drawWithCache {
                val stroke = strokeWidth.toPx()
                val inset = stroke / 2
                val arc = Size(this.size.width - stroke, this.size.height - stroke)
                // A comet: transparent at the tail, full colour at the head.
                val comet = Brush.sweepGradient(
                    0f to colors.first().copy(alpha = 0f),
                    .5f to colors.first(),
                    .78f to colors.last(),
                    1f to colors.last(),
                )
                val r = arc.width / 2
                val head = Math.toRadians(280.0)
                val tip = Offset(this.size.width / 2 + r * cos(head).toFloat(), this.size.height / 2 + r * sin(head).toFloat())
                onDrawBehind {
                    drawArc(track, 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(stroke))
                    drawArc(comet, 0f, 280f, false, Offset(inset, inset), arc, style = Stroke(stroke, cap = StrokeCap.Butt))
                    drawCircle(colors.last(), stroke / 2, tip)
                }
            }
    )
}

/**
 * One line for anything being fetched or saved: the ring, then what is happening in words.
 * Use it wherever a bare "Loading…" used to stand alone.
 */
@Composable
internal fun BusyLine(
    text: String,
    modifier: Modifier = Modifier,
    // Inherit the surrounding text style, as the bare Text this replaces did.
    style: TextStyle = LocalTextStyle.current,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    colors: List<Color> = ProgressLight,
) {
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AuroSpinner(size = 16.dp, colors = colors)
        Text(text, style = style, color = color)
    }
}

/**
 * Ink for small marks that are live right now (the agent's mark while it writes, the bars while
 * it speaks): white into cyan on a dark screen, violet into teal on a light one, where white
 * would vanish.
 */
@Composable
internal fun liveInk(): Brush =
    if (MaterialTheme.colorScheme.surface.luminance() < .5f) voiceSpectrum
    else Brush.verticalGradient(listOf(Energy.Violet, Color(0xFF2FA9C4)))
