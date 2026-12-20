package com.example.teethree.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.background
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/*
 * Aurō flow: lit resin for surfaces that carry an ongoing action, and the light they throw.
 *
 * The resin is a port of the design's auro-flow shader: a warm accent pools along the lower left,
 * a dark pool settles at the top, a cool light catches the upper right, and the body drifts like
 * a liquid behind a bevelled glass edge.
 *
 * Its light follows the luma sweep of Gemini's image cards: calm, but always going somewhere.
 * When a surface comes alive the light blooms out from its middle like an opening iris, then
 * draws back to the glass rim, where one broad wedge of it travels round the edge: violet at its
 * tail and cyan at its head, or rose into coral for a request. The wedge glides rather than
 * spins. Its pace eases a little faster and slower and never quite repeats. Each time the work
 * moves on (a new step, the agent starting or finishing a reply) the wedge surges ahead and
 * brightens, then settles, and the listening sheet's rim brightens with your voice, so the
 * motion answers what is actually happening. When the action ends the light fades out over a
 * breath, and everything goes still.
 *
 * Behind a live surface a short, soft halo follows the wedge out onto the screen. It is drawn by
 * the screen, in one layer behind all of its content (see [AmbientStage]); it never washes over
 * text, cards or the dock.
 *
 * Only what the agent is doing right now gets either: a request waiting on you, a running task,
 * the live step bar, the listening sheet. Everything at rest stays still, so moving light always
 * means "something is happening".
 */

/** The light a resin surface throws behind it. [a] echoes its accent, [b] its cool light. */
@Immutable
internal data class GlowPalette(val a: Color, val b: Color, val c: Color)

@Immutable
internal data class AuroPalette(
    /** The warm accent along the lower left and the lit edge. */
    val accent: Color,
    val body: Color,
    /** The dark pool that settles towards the top. */
    val pool: Color,
    /** The cool light in the upper right. */
    val cool: Color,
    val glow: GlowPalette,
    val speed: Float = .16f,
    val flow: Float = .28f,
    val depth: Float = .2f,
    /** Edge light and specular strength. */
    val light: Float = .45f,
    val accentAmount: Float = .52f,
    val dark: Float = .96f,
    /** Where the warm band sits, 0 at the bottom edge and 1 at the top. */
    val height: Float = .4f,
    val coolAmount: Float = .42f,
    val grain: Float = .028f,
)

internal object Auro {
    internal val RoseGlow = GlowPalette(Color(0xFFFF3D7F), Color(0xFFFF9264), Color(0xFFA83BFF))
    internal val VioletGlow = GlowPalette(Color(0xFF7B4DFF), Color(0xFF38C6E0), Color(0xFF5B6CFF))

    /** Waiting on you: approvals and questions. */
    val Rose = AuroPalette(
        accent = Color(0xFFE0487E),
        body = Color(0xFF4A2334),
        pool = Color(0xFF120B12),
        cool = Color(0xFFE0896C),
        glow = RoseGlow,
    )

    /** Working: the live step bar. */
    val Violet = AuroPalette(
        accent = Color(0xFF734CE8),
        body = Color(0xFF252452),
        pool = Color(0xFF0B0C18),
        cool = Color(0xFF48B5CE),
        glow = VioletGlow,
        accentAmount = .5f,
        coolAmount = .48f,
    )

    /** Listening: a touch brighter than working, since you are the one speaking. */
    val Listening = Violet.copy(light = .52f, accentAmount = .58f, coolAmount = .58f)

    /** The composer sheet, and the same sheet leading with the live step in a running chat. */
    val Composer = Violet.copy(light = .48f, accentAmount = .52f, coolAmount = .52f)
    val Steer = Violet.copy(light = .5f, accentAmount = .54f, coolAmount = .54f)

    /** A running task on the chat list: a shade deeper and a little livelier than the sheets. */
    val Running = Violet.copy(
        body = Color(0xFF23234A),
        speed = .22f,
        flow = .36f,
        depth = .18f,
        light = .42f,
        accentAmount = .44f,
        dark = .97f,
        height = .42f,
        coolAmount = .46f,
        grain = .024f,
    )

    /** Round marks: the talk orb and the running orb. Livelier than the large surfaces. */
    val Orb = AuroPalette(
        accent = Color(0xFF8354F5),
        body = Color(0xFF4B5AA8),
        pool = Color(0xFF090A1A),
        cool = Color(0xFF5BD0E5),
        glow = VioletGlow,
        speed = .24f,
        flow = .42f,
        depth = .25f,
        light = .72f,
        accentAmount = .8f,
        dark = .95f,
        height = .48f,
        coolAmount = .75f,
        grain = .03f,
    )

    /** The round mark in rose, for a task that stopped to ask you something. */
    val RoseOrb = Orb.copy(
        accent = Color(0xFFF0558A),
        body = Color(0xFF8E3F5E),
        pool = Color(0xFF14080F),
        cool = Color(0xFFFF9A6B),
        glow = RoseGlow,
    )
}

/**
 * Ink for anything laid on resin, which is dark in both themes: white type, and stock controls
 * (chips, switches, text buttons) recoloured to read on it.
 */
@Composable
internal fun resinColorScheme() = MaterialTheme.colorScheme.copy(
    primary = Color.White,
    onPrimary = ResinInk,
    tertiary = Color.White,
    onTertiary = ResinInk,
    onSurface = Color.White,
    onSurfaceVariant = Color.White.copy(alpha = .82f),
    surfaceContainerHighest = Color(0x660B0C10),
    secondaryContainer = Color.White,
    onSecondaryContainer = ResinInk,
    outline = Color.White.copy(alpha = .35f),
    outlineVariant = Color.White.copy(alpha = .25f),
)

/** Lays [content] out in [resinColorScheme], with white as the content colour. */
@Composable
internal fun OnResin(content: @Composable () -> Unit) {
    val outside = MaterialTheme.colorScheme
    MaterialTheme(colorScheme = resinColorScheme()) {
        CompositionLocalProvider(
            LocalContentColor provides Color.White,
            LocalOffResinColors provides outside,
            content = content,
        )
    }
}

private val LocalOffResinColors = compositionLocalOf<ColorScheme?> { null }

/**
 * Back to the app's own colours, for what is opened from a resin surface but does not sit on it:
 * a menu or a dialog would otherwise get resin's white ink on its own light surface.
 */
@Composable
internal fun OffResin(content: @Composable () -> Unit) {
    val outside = LocalOffResinColors.current
    if (outside == null) content()
    else
        MaterialTheme(colorScheme = outside) {
            CompositionLocalProvider(LocalContentColor provides outside.onSurface, content = content)
        }
}

/**
 * The design's speeds and flow are tuned for a canvas preview; on a phone at arm's length they
 * read as still. The resin's body runs [Tempo] times faster and flows [FlowBoost] times further,
 * keeping the ratios between surfaces. The travelling wedge carries the motion now, so the body
 * only has to drift.
 */
private const val Tempo = 3.2f
private const val FlowBoost = 1.4f

/** How strongly a surface's rim carries its light. */
private const val RimEcho = .5f

/** Rounds of the edge per second the wedge travels at a palette speed of 1: about nine seconds a round for the sheets. */
private const val SweepTempo = .7f

/** The bloom: from the first light in the middle to the light settled on the rim. */
private const val BloomMillis = 2600

/** Light arrives with some weight, and leaves over a breath, gathering pace, rather than switching off. */
private const val ArriveMillis = 900
private const val FadeMillis = 1400
private val FadeEasing = CubicBezierEasing(.4f, 0f, 1f, 1f)

/** A surge: how far round the wedge jumps ahead when the work moves on, and how it settles. */
private const val SurgeTurn = .22f
private const val SurgeMillis = 1300
private val SurgeEasing = CubicBezierEasing(.16f, 1f, .3f, 1f)

/** How brightly light floods a surface while it blooms, and lights its rim once settled. */
private const val FloodGain = .8f
private const val RimGain = 1.5f

/**
 * The halo a live surface throws on the screen, relative to the reach and strength each surface
 * asks for: shorter and softer than the light on the surface itself, so the screen stays calm.
 */
private const val HaloReach = .62f
private const val HaloGain = .8f

/**
 * How far round a surface's wedge turns as the surface travels one [PositionSpan] down the
 * screen, as if lit from a fixed point: scroll a live card and its light rolls with it.
 */
private const val PositionTurn = .25f
private val PositionSpan = 800.dp

private const val TwoPi = (2 * PI).toFloat()

// Shared by the resin and its halo, so both agree on where the light is at every moment.
//
// perimeter(): how far along the rounded rectangle's edge the point nearest to p lies, 0..1
// clockwise from the top centre (p relative to the centre, y down; b = half size minus radius).
// wedge(): the one broad wedge of light, given how far past its tail a point of the edge lies
// (0..1). It rises over a quarter of the edge, holds for a little over a quarter, and falls over
// a quarter; the rest of the edge stays dark. sweepColor(): the tail of the wedge in a, its head
// in b, the dark rest in c. Where the tail is comes in as sweepAt, worked out once per frame by
// [sweepAt] below; boost brightens the wedge (a surge, or a voice), and reveal is the bloom.
private const val SWEEP_AGSL = """
uniform float sweepAt;
uniform float boost;
uniform float reveal;
float perimeter(float2 p, float2 b, float r) {
    float2 a = abs(p);
    float2 q = a - b;
    float quarter = max(b.x + b.y + 1.5708 * r, 0.001);
    float s;
    if (q.x > 0.0 && q.y > 0.0) {
        s = b.x + r * atan(q.x, q.y);
    } else if (q.y > q.x) {
        s = min(a.x, b.x);
    } else {
        s = b.x + 1.5708 * r + (b.y - min(a.y, b.y));
    }
    float along = p.x >= 0.0
        ? (p.y < 0.0 ? s : 2.0 * quarter - s)
        : (p.y >= 0.0 ? 2.0 * quarter + s : 4.0 * quarter - s);
    return along / (4.0 * quarter);
}

float wedge(float d) {
    return smoothstep(0.0, 0.25, d) * (1.0 - smoothstep(0.53, 0.78, d));
}

float3 sweepColor(float d, float w, float3 a, float3 b, float3 c) {
    return mix(c, mix(a, b, smoothstep(0.12, 0.7, d)), w);
}
"""

/**
 * Where the tail of the wedge is along a surface's edge (0..1, clockwise from the top centre) at
 * resin time [t], for a surface whose palette runs at [speed]. A calm glide: on two slow beats
 * that never line up it eases a little faster and slower, so the pace never quite repeats. At
 * rest the wedge lights the upper left, from the resin's warm accent towards its cool light.
 */
private fun sweepAt(t: Float, speed: Float): Float {
    val breathe = .055f * sin(t * TwoPi / 11.3f) + .025f * sin(t * TwoPi / 7.1f + 1.3f)
    val x = .62f + t * speed * SweepTempo + breathe
    return x - floor(x)
}

/**
 * Points [light]'s wedge for resin time [t]: where it is, plus any surge and the turn its place
 * on screen gives it ([span] is [PositionSpan] in pixels); how much brighter it burns (a surge
 * settling, or the voice the surface listens to); and how far its bloom has got. The resin and
 * its halo both use this, so they always agree.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun RuntimeShader.setSweep(light: AmbientLight, t: Float, speed: Float, span: Float) {
    val at = sweepAt(t, speed) + light.surge.value + PositionTurn * light.bounds.top / span
    setFloatUniform("sweepAt", at - floor(at))
    val surging = ((light.surge.targetValue - light.surge.value) / SurgeTurn).coerceIn(0f, 1f)
    val voice = (light.glow.level?.invoke() ?: 0f).coerceIn(0f, 1f)
    setFloatUniform("boost", maxOf(surging, .8f * voice))
    setFloatUniform("reveal", light.reveal.value)
}

private const val AURO_FLOW_AGSL = """
uniform float2 size;
uniform float radius;
uniform float density;
uniform float time;
uniform float bevel;
uniform float speed;
uniform float flow;
uniform float depth;
uniform float lightAmt;
uniform float accentAmt;
uniform float darkAmt;
uniform float height;
uniform float coolAmt;
uniform float grain;
uniform float echo;
uniform float floodGain;
uniform float rimGain;
uniform float2 focus;
uniform float3 accent;
uniform float3 body;
uniform float3 pool;
uniform float3 coolColor;
uniform float3 glowA;
uniform float3 glowB;
uniform float3 glowC;

float hash(float2 p) { return fract(sin(dot(p, float2(127.1, 311.7))) * 43758.5453); }
$SWEEP_AGSL
half4 main(float2 frag) {
    float2 p = frag - size * 0.5;
    float2 inner = size * 0.5 - float2(radius);
    float2 d = abs(p) - inner;
    float outside = length(max(d, 0.0)) + min(max(d.x, d.y), 0.0) - radius;
    float dist = max(-outside, 0.0) / density;
    float2 g = d.x > 0.0 && d.y > 0.0 ? normalize(d) : (d.x > d.y ? float2(1.0, 0.0) : float2(0.0, 1.0));
    float2 inward = -g * float2(p.x >= 0.0 ? 1.0 : -1.0, p.y >= 0.0 ? -1.0 : 1.0);
    float2 uv = float2(frag.x / size.x, 1.0 - frag.y / size.y);

    float shoulder = 1.0 - clamp(dist / max(bevel, 0.1), 0.0, 1.0);
    float z = sqrt(max(0.001, 1.0 - shoulder * shoulder));
    float3 normal = normalize(float3(-inward * shoulder * depth, z));
    float2 q = uv + inward * shoulder * depth * 0.028;
    float t = time * speed;
    q += flow * float2(0.045 * sin(q.y * 5.0 + t), 0.060 * sin(q.x * 5.5 - t * 0.8));

    float wy = (q.y - height + 0.025) / 0.21;
    float warm = exp(-wy * wy) * (1.0 - smoothstep(0.12, 0.88, q.x));
    float3 col = mix(body, accent, clamp(warm * accentAmt, 0.0, 0.98));
    float px = abs((q.x - 0.34) / 0.49);
    float py = abs((q.y - 0.92) / (1.08 - height));
    float px2 = px * px;
    float py2 = py * py;
    float poolMask = exp(-px2 * px2 - py2 * py2);
    col = mix(col, pool, smoothstep(0.12, 0.86, poolMask) * darkAmt);
    float cool = smoothstep(0.52, 0.98, q.x) * smoothstep(0.50, 0.98, q.y);
    col = mix(col, coolColor, clamp(cool * coolAmt, 0.0, 1.0));
    float left = 1.0 - smoothstep(0.08, 0.48, uv.x);
    float accentEdge = exp(-dist / (bevel * 0.60)) * left;
    col = mix(col, accent, clamp(accentEdge * accentAmt * 0.88, 0.0, 0.95));

    float3 lightDir = normalize(float3(-0.65, 0.65, 0.8));
    float diffuse = dot(normal, lightDir);
    col *= 1.0 - depth * 0.23 * shoulder + depth * 0.14 * shoulder * diffuse;
    float spec = pow(max(dot(normal, normalize(lightDir + float3(0.0, 0.0, 1.0))), 0.0), 22.0);
    col += mix(float3(1.0), body, 0.5) * spec * shoulder * lightAmt * 0.6;
    float rim = exp(-dist / 1.6);
    col += rim * lightAmt * mix(accent * 0.34, coolColor * 0.75, uv.x);
    if (echo > 0.0) {
        // Where along the edge, read along a ray from the middle: the nearest edge would jump
        // across the card's midline, which the bloom would show as a seam.
        float2 edgePoint = p / max(max(abs(p.x) / (size.x * 0.5), abs(p.y) / (size.y * 0.5)), 0.0001);
        float past = fract(perimeter(edgePoint, inner, radius) - sweepAt);
        float w = wedge(past);
        // Towards the middle the sweep gives way to an even glow, so its sectors never meet in
        // a point there.
        float around = smoothstep(0.0, 0.7, length(p / (size * 0.5)));
        float lit = mix(0.45, w, around);
        // The bloom opens out from the focus like an iris, stretched to the surface's shape so
        // it reaches every edge together, with a soft front rather than a hard circle...
        float2 fo = focus * size;
        float2 extent = max(max(fo, size - fo), float2(1.0));
        float spread = length((frag - fo) / extent) * 0.7071;
        float iris = 1.0 - smoothstep(reveal * 1.35 - 0.35, reveal * 1.35, spread);
        // ...then hollows out from the middle and leaves the light on the glass rim, where only
        // the wedge stays bright.
        float hole = clamp((reveal - 0.3) / 0.7, 0.0, 1.0);
        float rest = 1.0 - hole * 0.93;
        float soft = mix(min(size.x, size.y) * 0.5 / density, bevel * 1.15, hole);
        float rimShape = 0.5 * exp(-dist / 1.8) + 0.55 * exp(-dist / max(soft, 1.0));
        float frame = mix(1.0, rimShape, hole);
        float amount = iris * frame * (rest + (1.0 - rest) * lit) * (1.0 + boost * lit);
        col += sweepColor(past, w * around, glowA, glowB, glowC) * amount * echo * mix(floodGain, rimGain, hole);
    }
    float fx = (q.x - 0.67) / 0.15;
    float frost = exp(-fx * fx) * smoothstep(0.4, 0.9, q.y);
    col += (hash(floor(frag)) - 0.5) * grain * (0.2 + frost * 2.0);
    return half4(half3(clamp(col, 0.0, 1.0)), 1.0);
}
"""

// The halo behind a surface. Its strength falls off with the distance from the surface's edge,
// measured in units of the halo's reach on each axis, so it ends exactly at the reach on every
// side. It reaches further and shines brighter where the wedge is, keeps only a faint glow
// everywhere else, and grows out with the bloom. Premultiplied output, so it composites as light.
private const val AMBIENT_GLOW_AGSL = """
uniform float2 cardSize;
uniform float2 cardCenter;
uniform float2 reach;
uniform float radius;
uniform float cut;
uniform float intensity;
uniform float grain;
uniform float3 colorA;
uniform float3 colorB;
uniform float3 colorC;

float hash(float2 p) { return fract(sin(dot(p, float2(127.1, 311.7))) * 43758.5453); }
$SWEEP_AGSL
half4 main(float2 frag) {
    float2 p = frag - cardCenter;
    float2 inner = cardSize * 0.5 - float2(radius);
    float2 d = abs(p) - inner;
    float2 o = max(d, 0.0);
    float len = length(o);
    float sd = len + min(max(d.x, d.y), 0.0) - radius;
    // Under an opaque surface the light is never seen: skip the work, and leave no filled shape
    // behind should the surface be clipped away while its light is not.
    if (sd < -cut) { return half4(0.0); }
    float2 dir = len > 0.0001 ? o / len : (d.x > d.y ? float2(1.0, 0.0) : float2(0.0, 1.0));
    float x = length(dir * max(sd, 0.0) / reach);

    float past = fract(perimeter(p, inner, radius) - sweepAt);
    float w = wedge(past);
    float lit = w * (1.0 + 0.6 * boost);
    float xr = x / (0.5 + 0.5 * min(lit, 1.3));
    float fall = exp(-xr * xr * 4.0) * (1.0 - smoothstep(0.6, 1.0, x));
    float3 col = sweepColor(past, w, colorA, colorB, colorC);
    float alpha = clamp(intensity * smoothstep(0.0, 0.55, reveal) * fall * (0.1 + 0.9 * lit), 0.0, 0.8);
    float n = (hash(floor(frag)) - 0.5) * grain * alpha;
    return half4(half3(clamp(col * alpha + n, 0.0, 1.0)), alpha);
}
"""

/** A frame that shows all three lights of the resin, held while a surface rests. */
private const val StillTime = .8f / 3f

/**
 * One clock for all resin, advanced by the frames of whichever live surfaces are on screen.
 * Counting frame time ourselves (rather than each surface running its own animation) keeps a
 * surface and its light in step even though the screen draws them in different places, and
 * means a pause in drawing, such as leaving the app, never makes the resin jump.
 */
private object AuroClock {
    val seconds = mutableFloatStateOf(0f)
    private var last = Long.MIN_VALUE
    private var published = Long.MIN_VALUE
    private var elapsed = 0.0

    suspend fun run(): Nothing {
        while (true) {
            withInfiniteAnimationFrameNanos { now ->
                val step = if (last == Long.MIN_VALUE) 0L else now - last
                last = now
                // Several surfaces tick the same frame; a long gap is a pause, not elapsed flow.
                if (step in 1..250_000_000L) elapsed = (elapsed + step / 1e9) % 7200.0
                // The light moves a pixel or two a frame at most, so sixty frames a second are
                // plenty: on a 120 Hz display this halves the drawing a live surface costs.
                if (published == Long.MIN_VALUE || now - published >= PublishEveryNanos || now < published) {
                    published = now
                    seconds.floatValue = elapsed.toFloat()
                }
            }
        }
    }

    private const val PublishEveryNanos = 15_000_000L
}

/** A surface's own resin time: it runs on [AuroClock] while live and holds its frame at rest. */
private class ResinTime {
    private var offset = 0f
    private var value = StillTime
    private var paused = true

    /** Read during draw, so the surface redraws with the clock without recomposing. */
    fun read(running: Boolean): Float {
        if (!running) {
            paused = true
            return value
        }
        val now = AuroClock.seconds.floatValue
        // Resuming, or the clock wrapped around: carry on from the frame we were showing.
        if (paused || now - offset < value) {
            offset = now - value
            paused = false
        }
        value = now - offset
        return value
    }
}

@Composable
private fun rememberResinTime(moving: Boolean): () -> Float {
    val running = moving && !rememberReducedMotion()
    val time = remember { ResinTime() }
    if (running) LaunchedEffect(Unit) { AuroClock.run() }
    return remember(running) { { time.read(running) } }
}

private fun Color.rgb() = floatArrayOf(red, green, blue)

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun auroShader(palette: AuroPalette, bevel: Float) = RuntimeShader(AURO_FLOW_AGSL).apply {
    setFloatUniform("bevel", bevel)
    setFloatUniform("speed", palette.speed * Tempo)
    setFloatUniform("flow", palette.flow * FlowBoost)
    setFloatUniform("depth", palette.depth)
    setFloatUniform("lightAmt", palette.light)
    setFloatUniform("accentAmt", palette.accentAmount)
    setFloatUniform("darkAmt", palette.dark)
    setFloatUniform("height", palette.height)
    setFloatUniform("coolAmt", palette.coolAmount)
    setFloatUniform("grain", palette.grain)
    setFloatUniform("floodGain", FloodGain)
    setFloatUniform("rimGain", RimGain)
    // The bloom opens from the middle of the surface.
    setFloatUniform("focus", .5f, .5f)
    setFloatUniform("accent", palette.accent.rgb())
    setFloatUniform("body", palette.body.rgb())
    setFloatUniform("pool", palette.pool.rgb())
    setFloatUniform("coolColor", palette.cool.rgb())
    setFloatUniform("glowA", palette.glow.a.rgb())
    setFloatUniform("glowB", palette.glow.b.rgb())
    setFloatUniform("glowC", palette.glow.c.rgb())
}

/**
 * How strongly a live surface lights the screen behind it, and how far: [reachX] to its sides and
 * [reachY] above and below. [level] (0..1, read during draw) swells it, e.g. with the speaker's
 * voice. Light normally lies behind all of the screen's content; [inFront] draws it right behind
 * the surface instead, for a sheet that sits above a scrim the light must not disappear under.
 */
@Immutable
internal data class AmbientGlow(
    val intensity: Float,
    val reachX: Dp = 84.dp,
    val reachY: Dp = 96.dp,
    val level: (() -> Float)? = null,
    val inFront: Boolean = false,
)

/** One surface's light, as the stage draws it. */
@Stable
internal class AmbientLight {
    var colors by mutableStateOf(Auro.VioletGlow)
    var glow by mutableStateOf(AmbientGlow(0f))
    var cornerRadius by mutableStateOf(0.dp)
    var speed by mutableFloatStateOf(0f)

    /** The surface's box in root coordinates, unclipped. */
    var bounds by mutableStateOf(Rect.Zero)

    /**
     * The part of [bounds] that the surface's ancestors do not clip away, e.g. what is left of a
     * card as it scrolls out under the list's top edge. The light hugs this part and dims with
     * it, so a surface that is leaving takes its light along.
     */
    var visible by mutableStateOf(Rect.Zero)

    /** The surface hides whatever is under it, so no light needs drawing there. */
    var opaque = false

    /** Where the surface is laid out, for mapping its position into the stage's own space. */
    internal var coordinates: LayoutCoordinates? = null
    var time: () -> Float = { StillTime }

    /** Fades in when the surface starts glowing and out when it stops or leaves. */
    val strength = Animatable(0f)

    /** The bloom, 0..1: light opening out from the middle of the surface, then settling on its rim. */
    val reveal = Animatable(0f)

    /** How far round the edge surges have carried the wedge, in rounds; it eases to each new target. */
    val surge = Animatable(0f)

    /** The last [auroFlow] pulse key seen, to tell a change from the first sight of one. */
    internal var pulse: Any? = NoPulse
    internal var attached = false
    private var shader: RuntimeShader? = null

    /**
     * Draws the light around the visible part of a surface whose (unclipped) top left corner is
     * at [origin] in this scope.
     */
    fun DrawScope.draw(origin: Offset, dark: Boolean) {
        val shown = visible.intersect(bounds)
        if (bounds.isEmpty || shown.width <= 0f || shown.height <= 0f) return
        val share = (shown.width * shown.height) / (bounds.width * bounds.height)
        val amount = strength.value * share.coerceIn(0f, 1f)
        if (amount <= .004f) return
        val surface = shown.size
        val topLeft = origin + (shown.topLeft - bounds.topLeft)
        val rx = glow.reachX.toPx() * HaloReach
        val ry = glow.reachY.toPx() * HaloReach
        val box = Size(surface.width + 2 * rx, surface.height + 2 * ry)
        val swell = 1f + .3f * (glow.level?.invoke() ?: 0f).coerceIn(0f, 1f)
        // On a dark screen the glow adds light; on a light one it is a faint tint.
        val blend = if (dark) BlendMode.Screen else BlendMode.SrcOver
        val scale = (if (dark) 1f else .42f) * HaloGain
        translate(topLeft.x - rx, topLeft.y - ry) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val s = shader ?: RuntimeShader(AMBIENT_GLOW_AGSL).also { shader = it }
                s.setFloatUniform("cardSize", surface.width, surface.height)
                s.setFloatUniform("cardCenter", box.width / 2, box.height / 2)
                s.setFloatUniform("reach", rx, ry)
                s.setFloatUniform("radius", min(cornerRadius.toPx(), surface.minDimension / 2f))
                // Keep a hair of light under the antialiased edge. Once the surface is gone its
                // light fades out whole, as a soft pool rather than an empty outline.
                s.setFloatUniform("cut", if (opaque && attached) 2f * density else 1e9f)
                s.setSweep(this@AmbientLight, time(), speed, PositionSpan.toPx())
                s.setFloatUniform("intensity", amount * swell * scale)
                s.setFloatUniform("grain", .016f)
                s.setFloatUniform("colorA", colors.a.rgb())
                s.setFloatUniform("colorB", colors.b.rgb())
                s.setFloatUniform("colorC", colors.c.rgb())
                drawRect(ShaderBrush(s), size = box, blendMode = blend)
            } else {
                // Android 12 has no runtime shaders: a still halo in the leading colour, as wide
                // and as tall as the light would reach.
                val center = Offset(box.width / 2, box.height / 2)
                val r = box.height / 2
                scale(box.width / box.height, 1f, center) {
                    drawCircle(
                        Brush.radialGradient(
                            0f to colors.a.copy(alpha = .4f * amount * scale * reveal.value),
                            1f to Color.Transparent,
                            center = center,
                            radius = r,
                        ),
                        r,
                        center,
                        blendMode = blend,
                    )
                }
            }
        }
    }
}

/**
 * A screen's ambient light: the glows of every live surface on it, drawn in one layer behind all
 * of its content by [ambientCanvas]. Surfaces register themselves through [auroFlow]; they only
 * report where they are, the stage does the drawing. That is what keeps light behind text, cards
 * and the dock, however the surfaces themselves are stacked.
 */
@Stable
internal class AmbientStage {
    internal val lights = mutableStateListOf<AmbientLight>()
    internal var origin by mutableStateOf(Offset.Zero)
    internal var coordinates: LayoutCoordinates? = null
    internal var scope: CoroutineScope? = null

    /**
     * Where [light]'s surface sits in the canvas. Mapped through the layout tree while both are
     * attached, which stays right when a pane between them is scaled or moved by a transition;
     * the root positions are the fallback, and reading them keeps the canvas redrawing on moves.
     */
    internal fun positionOf(light: AmbientLight): Offset {
        val fallback = light.bounds.topLeft - origin
        val from = light.coordinates?.takeIf { it.isAttached } ?: return fallback
        val to = coordinates?.takeIf { it.isAttached } ?: return fallback
        return to.localPositionOf(from, Offset.Zero)
    }

    internal fun attach(light: AmbientLight) {
        light.attached = true
        if (light !in lights) lights += light
    }

    /** The surface is gone or stopped glowing: its light fades out, then leaves the stage. */
    internal fun release(light: AmbientLight) {
        light.attached = false
        val scope = scope
        if (scope == null) {
            lights -= light
            return
        }
        scope.launch {
            light.strength.animateTo(0f, tween(FadeMillis, easing = FadeEasing))
            if (!light.attached) lights -= light
        }
    }
}

/** The stage live surfaces below this point light. Null where no screen draws one. */
internal val LocalAmbientStage = compositionLocalOf<AmbientStage?> { null }

/**
 * What the agent is doing right now, as a key that changes each time its work moves on. Live
 * surfaces below this point surge when it changes (see [auroFlow]). Null where nothing drives them.
 */
internal val LocalLightPulse = compositionLocalOf<Any?> { null }

/** Marks an [AmbientLight] that has not seen a pulse key yet. */
private object NoPulse

@Composable
internal fun rememberAmbientStage(): AmbientStage = remember { AmbientStage() }

/**
 * Draws the [stage]'s light behind this element's content. Put it on a screen's root, after its
 * background colour, and keep whatever sits above it (top bars, scaffolds) transparent.
 */
@Composable
internal fun Modifier.ambientCanvas(stage: AmbientStage): Modifier {
    val scope = rememberCoroutineScope()
    DisposableEffect(stage, scope) {
        stage.scope = scope
        onDispose { if (stage.scope === scope) stage.scope = null }
    }
    val dark = MaterialTheme.colorScheme.surface.luminance() < .5f
    return onGloballyPositioned {
            stage.coordinates = it
            stage.origin = it.positionInRoot()
        }
        .drawBehind {
            if (stage.lights.isEmpty()) return@drawBehind
            clipRect {
                stage.lights.forEach { light -> with(light) { draw(stage.positionOf(light), dark) } }
            }
        }
}

/**
 * A screen's background with its [stage]'s light on it, as a node of its own: put it first in the
 * screen's root Box and keep everything above it transparent. Being its own layer matters: the
 * light redraws many times a second while anything is live, and this keeps that from redrawing
 * the screen's content along with it.
 */
@Composable
internal fun AmbientBackdrop(stage: AmbientStage, color: Color, modifier: Modifier = Modifier) {
    Spacer(modifier.graphicsLayer().background(color).ambientCanvas(stage))
}

/**
 * Fills the element with resin, clipped to a rounded rectangle of [cornerRadius] (a pill when it
 * is larger than half the height), with a soft dark shadow under it. When [ambient] is given the
 * surface comes alive: light blooms out from its middle and settles on its rim, where a wedge of
 * it travels round, with a halo on the screen behind. Each change of [pulse] while it is alive
 * makes the wedge surge ahead. The resin flows while [moving] (by default, whenever it glows) and
 * otherwise holds still. Lay content on top in white. [bevel] is the width of the lit glass edge.
 */
@Composable
internal fun Modifier.auroFlow(
    palette: AuroPalette,
    cornerRadius: Dp,
    bevel: Dp = 16.dp,
    ambient: AmbientGlow? = null,
    moving: Boolean = ambient != null,
    shadowColor: Color = Color.Black,
    shadowAlpha: Float = .34f,
    shadowBlur: Dp = 28.dp,
    shadowOffset: Dp = 12.dp,
    pulse: Any? = LocalLightPulse.current,
): Modifier {
    val light = remember { AmbientLight().apply { opaque = true } }
    // The light finishes fading out before the resin goes still.
    val fading by remember(light) { derivedStateOf { light.strength.value > .01f } }
    val time = rememberResinTime(moving || fading)
    val shape = RoundedCornerShape(cornerRadius)
    val shadow = if (shadowAlpha > 0f) {
        Modifier.dropShadow(
            shape,
            Shadow(radius = shadowBlur, color = shadowColor.copy(alpha = shadowAlpha), offset = DpOffset(0.dp, shadowOffset)),
        )
    } else Modifier
    return this
        .ambientSource(light, palette.glow, ambient, cornerRadius, time, palette.speed, pulse)
        .then(shadow)
        .clip(shape)
        .drawWithCache {
            val radius = min(cornerRadius.toPx(), size.minDimension / 2f)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val shader = auroShader(palette, bevel.value).apply {
                    setFloatUniform("size", size.width, size.height)
                    setFloatUniform("radius", radius)
                    setFloatUniform("density", density)
                }
                val brush = ShaderBrush(shader)
                val span = PositionSpan.toPx()
                onDrawBehind {
                    val now = time()
                    shader.setFloatUniform("time", now)
                    shader.setSweep(light, now, palette.speed, span)
                    // The surface carries only light that is actually there.
                    shader.setFloatUniform("echo", RimEcho * light.strength.value.coerceAtMost(1f))
                    drawRect(brush)
                }
            } else {
                // Android 12 has no runtime shaders: the same lights as a still gradient.
                val brush = Brush.linearGradient(
                    0f to palette.accent,
                    .35f to palette.body,
                    .75f to palette.pool,
                    1f to palette.cool.copy(alpha = .9f),
                    start = Offset(0f, size.height),
                    end = Offset(size.width, 0f),
                )
                onDrawBehind { drawRect(brush) }
            }
        }
}

/**
 * The same travelling light for a surface that is not resin itself but carries something live:
 * the keyboard composer while the agent works, the line that shows the app reaching for the
 * desktop. Apply it before any clip.
 */
@Composable
internal fun Modifier.ambientLight(
    colors: GlowPalette,
    glow: AmbientGlow?,
    cornerRadius: Dp,
    pulse: Any? = LocalLightPulse.current,
): Modifier {
    val light = remember { AmbientLight() }
    val fading by remember(light) { derivedStateOf { light.strength.value > .01f } }
    val time = rememberResinTime(moving = glow != null || fading)
    return ambientSource(light, colors, glow, cornerRadius, time, Auro.Violet.speed, pulse)
}

/**
 * Reports this element to the screen's [AmbientStage] as a source of light, or, where there is
 * no stage (dialogs, previews) or the glow asks to be [AmbientGlow.inFront], draws the light
 * right here, outside the element's bounds and under it.
 */
@Composable
private fun Modifier.ambientSource(
    light: AmbientLight,
    colors: GlowPalette,
    glow: AmbientGlow?,
    cornerRadius: Dp,
    time: () -> Float,
    speed: Float,
    pulse: Any?,
): Modifier {
    val stage = LocalAmbientStage.current
    val target = glow?.intensity ?: 0f
    val staged = stage != null && glow?.inFront != true
    val reduced = rememberReducedMotion()
    SideEffect {
        light.colors = colors
        light.cornerRadius = cornerRadius
        light.speed = speed
        light.time = time
        // Keep the last glow's reach while it fades out.
        if (glow != null) light.glow = glow
        // On a stage, attaching and releasing say whether the surface is still there.
        if (!staged) light.attached = glow != null
    }
    if (staged && glow == null) return this
    LaunchedEffect(target, staged) {
        if (target > 0f) {
            if (reduced) light.reveal.snapTo(1f)
            else {
                // Light that had gone blooms again; light that is still there carries on.
                if (light.strength.value < .25f) light.reveal.snapTo(0f)
                launch { light.reveal.animateTo(1f, tween(BloomMillis, easing = FastOutSlowInEasing)) }
            }
            light.strength.animateTo(target, tween(ArriveMillis, easing = FastOutSlowInEasing))
        } else light.strength.animateTo(0f, tween(FadeMillis, easing = FadeEasing))
    }
    // The work moved on: the wedge surges ahead, burning brighter, then settles. Quick changes
    // keep it gliding a surge ahead rather than piling up into a spin.
    LaunchedEffect(pulse) {
        val previous = light.pulse
        light.pulse = pulse
        if (previous === NoPulse || previous == pulse || reduced || light.strength.targetValue <= 0f) return@LaunchedEffect
        val surge = light.surge
        surge.animateTo(maxOf(surge.targetValue, surge.value + SurgeTurn), tween(SurgeMillis, easing = SurgeEasing))
    }
    if (stage != null && staged) {
        DisposableEffect(stage, light) {
            stage.attach(light)
            onDispose { stage.release(light) }
        }
        return onGloballyPositioned {
            light.coordinates = it
            light.bounds = Rect(it.positionInRoot(), it.size.toSize())
            light.visible = it.boundsInRoot()
        }
    }
    val dark = MaterialTheme.colorScheme.surface.luminance() < .5f
    return onSizeChanged {
            val all = Rect(Offset.Zero, it.toSize())
            light.bounds = all
            light.visible = all
        }
        .drawBehind { with(light) { draw(Offset.Zero, dark) } }
}
