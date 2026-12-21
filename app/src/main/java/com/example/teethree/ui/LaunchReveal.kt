package com.example.teethree.ui

import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/*
 * Launch → reveal. Opening the app paints the saved screen first, as real UI. Loading indicators
 * only join after [IndicatorHoldMs], as a layer on top, so nothing shifts. When the live data
 * lands, only what changed animates: fields crossfade at the same size, new
 * rows expand in, and a light tint fades off whatever changed.
 */

/** Connections that open faster than this never show a loading state. */
internal const val IndicatorHoldMs = 400L

/** True when the system's animator scale is off ("Remove animations"). */
@Composable
internal fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

/**
 * True once the link has been waiting longer than [IndicatorHoldMs]. Before that the screen looks
 * exactly as it was left.
 */
@Composable
internal fun rememberLinkWaiting(): Boolean {
    val link = LocalLink.current ?: return false
    val phase = link.phase
    val waiting = phase == LinkPhase.Connecting || phase == LinkPhase.Unreachable
    val since = link.info.offlineSince
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(waiting, since) {
        if (!waiting) {
            shown = false
            return@LaunchedEffect
        }
        val start = since ?: System.currentTimeMillis()
        delay((start + IndicatorHoldMs - System.currentTimeMillis()).coerceAtLeast(0))
        shown = true
    }
    return shown
}

/**
 * True while the app is trying to reach the desktop right now, once the wait is long enough to
 * show. Light and motion mean something is happening, so in the pauses between retries, and
 * when nothing is retrying at all, the indicators rest.
 *
 * Two things keep that honest rule from flickering. A try that fails at once (no network,
 * connection refused) still shows for [AttemptShownMs], as one calm pulse. And a pause of a few
 * seconds before the next try ([ShortPauseMs], the first two retries) is not worth stopping for.
 */
@Composable
internal fun rememberLinkAttempting(): Boolean {
    val link = LocalLink.current ?: return false
    val attempting = rememberLinkWaiting() && link.attempting
    val nextRetryAt = link.info.nextRetryAt
    var shown by remember { mutableStateOf(attempting) }
    LaunchedEffect(attempting, nextRetryAt) {
        if (attempting) {
            shown = true
            return@LaunchedEffect
        }
        if (!shown) return@LaunchedEffect
        if (link.phase.offline) {
            // Decided when the pause begins, from its whole length: a long wait rests from
            // the start rather than coming alive again shortly before it ends.
            val pause = nextRetryAt?.minus(System.currentTimeMillis())
            if (pause != null && pause in 1..ShortPauseMs) return@LaunchedEffect
            delay(AttemptShownMs)
        }
        // Back online there is nothing to hold for.
        shown = false
    }
    return shown
}

/** How long a retry's indicators stay after it failed, so the shortest try is still legible. */
internal const val AttemptShownMs = 900L

/** Pauses up to this long between tries keep the indicators moving. */
internal const val ShortPauseMs = 4_500L

/**
 * A thread of light under the top bar while the app is reaching for the desktop, with a soft
 * glow behind it. It shows only while a try is in flight ([rememberLinkAttempting]) and fades
 * out between tries. Drawn as an overlay by the caller (aligned in a Box), so it never takes
 * height. It holds still with reduced motion.
 */
@Composable
internal fun WaitingProgressLine(modifier: Modifier = Modifier) {
    val waiting = rememberLinkAttempting()
    AnimatedVisibility(
        visible = waiting,
        modifier = modifier,
        enter = fadeIn(tween(200)),
        exit = fadeOut(tween(150)),
    ) {
        AuroProgressLine(
            Modifier.fillMaxWidth()
                .testTag("waiting-progress")
                .ambientLight(
                    Auro.Violet,
                    AmbientGlow(.5f, reachX = 24.dp, reachY = 64.dp, spread = .3f).takeIf { waiting },
                    cornerRadius = 2.dp,
                )
        )
    }
}

/**
 * A light tint that fades off a row when its [signature] changes after first paint, or when the
 * row is [fresh] (new since the saved copy). 600 ms, secondary container to transparent.
 */
@Composable
internal fun rememberChangeTint(signature: Any, fresh: Boolean): Float {
    val tint = remember { Animatable(if (fresh) 1f else 0f) }
    var last by remember { mutableStateOf(signature) }
    LaunchedEffect(signature, fresh) {
        if (signature != last) {
            last = signature
            tint.snapTo(1f)
        }
        if (tint.value > 0f) {
            delay(250)
            tint.animateTo(0f, tween(600))
        }
    }
    return tint.value
}

private val EmphasizedDecelerateEasing = androidx.compose.animation.core.CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

/**
 * Swaps a field's value in place: the new value fades in (250 ms, emphasized decelerate) over the
 * old one fading out (90 ms), and the box keeps its size so nothing reflows.
 */
@Composable
internal fun <T> SameSizeSwap(value: T, content: @Composable (T) -> Unit) {
    val reduced = rememberReducedMotion()
    androidx.compose.animation.AnimatedContent(
        value,
        transitionSpec = {
            (fadeIn(tween(if (reduced) 150 else 250, easing = EmphasizedDecelerateEasing)) togetherWith
                fadeOut(tween(if (reduced) 150 else 90))) using
                androidx.compose.animation.SizeTransform(clip = false)
        },
        contentAlignment = Alignment.CenterStart,
        label = "same-size-swap",
    ) {
        content(it)
    }
}

