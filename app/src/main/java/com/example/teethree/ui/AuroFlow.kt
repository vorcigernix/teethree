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
 * Behind a live surface sits its ambient light. Three soft lights travel slowly around the
 * surface's edge, on the surface's own clock: one circuit for every two waves of its flow. Where
 * a light passes, the glass rim of the surface catches its colour, so the backdrop reads as a
 * reflection of what the surface is doing, not as decoration next to it. The light is drawn by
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
 * read as still. Everything runs [Tempo] times faster and the resin flows [FlowBoost] times
 * further, keeping the ratios between surfaces: calm, but visibly alive.
 */
private const val Tempo = 4.5f
private const val FlowBoost = 1.7f

/** How strongly a surface's rim picks up the colour of a light passing behind it. */
private const val RimEcho = .5f

// Shared by the resin and its glow, so both agree on where each light is at every moment.
//
// perimeter(): how far along the rounded rectangle's edge the point nearest to p lies, 0..1
// clockwise from the top centre (p relative to the centre, y down; b = half size minus radius).
// lights(): how strongly each of the three lights reaches that part of the edge. Where the
// lights are comes in as lightsAt, worked out once per frame by [lightsAt] below.
private const val AMBIENT_LIGHTS_AGSL = """
uniform float3 lightsAt;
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

float lobe(float u, float at, float width) {
    float d = abs(fract(u - at + 0.5) - 0.5) / width;
    return exp(-d * d);
}

float3 lights(float u) {
    return float3(lobe(u, lightsAt.x, 0.17), lobe(u, lightsAt.y, 0.17), lobe(u, lightsAt.z, 0.15));
}
"""

/**
 * Where the three lights are along a surface's edge (0..1, clockwise from the top centre) at
 * resin time [tau] = time * speed. A and B sit opposite each other and circle once for every two
 * waves of the flow; C wanders at a little over half their pace, so the composition keeps
 * changing. At tau = 0, A is at the lower left, by the resin's accent, and B at the upper right,
 * by its cool light. The resin and its glow both use this, so they always agree.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun RuntimeShader.setLightsAt(tau: Float) {
    val turn = tau / (4f * PI.toFloat())
    fun wrap(x: Float) = x - floor(x)
    setFloatUniform(
        "lightsAt",
        wrap(.625f + turn + .03f * sin(tau * .7f)),
        wrap(.125f + turn + .03f * sin(tau * .6f + 2f)),
        wrap(.375f + turn * .55f),
    )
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
uniform float3 accent;
uniform float3 body;
uniform float3 pool;
uniform float3 coolColor;
uniform float3 glowA;
uniform float3 glowB;
uniform float3 glowC;

float hash(float2 p) { return fract(sin(dot(p, float2(127.1, 311.7))) * 43758.5453); }
$AMBIENT_LIGHTS_AGSL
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
        // The glass edge catches whichever ambient light is passing behind it.
        float3 w = lights(perimeter(p, inner, radius));
        float3 passing = glowA * w.x + glowB * w.y + glowC * (0.8 * w.z);
        col += passing * echo * (0.9 * exp(-dist / 2.2) + 0.16 * exp(-dist / max(bevel * 0.8, 1.0)));
    }
    float fx = (q.x - 0.67) / 0.15;
    float frost = exp(-fx * fx) * smoothstep(0.4, 0.9, q.y);
    col += (hash(floor(frag)) - 0.5) * grain * (0.2 + frost * 2.0);
    return half4(half3(clamp(col, 0.0, 1.0)), 1.0);
}
"""

// The light behind a surface. Its strength falls off with the distance from the surface's edge,
// measured in units of the glow's reach on each axis, so it ends exactly at the reach on every
// side. It reaches further and shines brighter where a light currently is, and keeps a faint
// halo everywhere else. Premultiplied output, so it composites as light.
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
$AMBIENT_LIGHTS_AGSL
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

    float3 w = lights(perimeter(p, inner, radius));
    float lit = w.x + w.y + 0.8 * w.z;
    // Saturate smoothly where lights overlap: a hard clamp would draw a crease along the edge
    // of the overlap.
    float glow = 1.0 - exp(-1.6 * lit);
    float xr = x / (0.68 + 0.42 * glow);
    float fall = exp(-xr * xr * 4.2) * (1.0 - smoothstep(0.6, 1.0, x));
    float3 col = (colorA * w.x + colorB * w.y + colorC * (0.8 * w.z) + (colorA + colorB + colorC) * 0.05) / (lit + 0.15);
    float alpha = clamp(intensity * fall * (0.2 + 0.95 * glow), 0.0, 0.85);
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
        val rx = glow.reachX.toPx()
        val ry = glow.reachY.toPx()
        val box = Size(surface.width + 2 * rx, surface.height + 2 * ry)
        val swell = 1f + .45f * (glow.level?.invoke() ?: 0f).coerceIn(0f, 1f)
        // On a dark screen the glow adds light; on a light one it is a faint tint.
        val blend = if (dark) BlendMode.Screen else BlendMode.SrcOver
        val scale = if (dark) 1f else .42f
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
                s.setLightsAt(time() * speed)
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
                            0f to colors.a.copy(alpha = .4f * amount * scale),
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
            light.strength.animateTo(0f, tween(450))
            if (!light.attached) lights -= light
        }
    }
}

/** The stage live surfaces below this point light. Null where no screen draws one. */
internal val LocalAmbientStage = compositionLocalOf<AmbientStage?> { null }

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
 * is larger than half the height), with a soft dark shadow under it. When [ambient] is given it
 * lights the screen behind it and its rim catches that light as it passes. The resin flows while
 * [moving] (by default, whenever it glows) and otherwise holds still. Lay content on top in
 * white. [bevel] is the width of the lit glass edge.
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
): Modifier {
    val time = rememberResinTime(moving)
    val shape = RoundedCornerShape(cornerRadius)
    val shadow = if (shadowAlpha > 0f) {
        Modifier.dropShadow(
            shape,
            Shadow(radius = shadowBlur, color = shadowColor.copy(alpha = shadowAlpha), offset = DpOffset(0.dp, shadowOffset)),
        )
    } else Modifier
    val light = remember { AmbientLight().apply { opaque = true } }
    return this
        .ambientSource(light, palette.glow, ambient, cornerRadius, time, palette.speed * Tempo)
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
                val speed = palette.speed * Tempo
                onDrawBehind {
                    val now = time()
                    shader.setFloatUniform("time", now)
                    shader.setLightsAt(now * speed)
                    // The rim only echoes light that is actually there.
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
internal fun Modifier.ambientLight(colors: GlowPalette, glow: AmbientGlow?, cornerRadius: Dp): Modifier {
    val time = rememberResinTime(moving = glow != null)
    val light = remember { AmbientLight() }
    return ambientSource(light, colors, glow, cornerRadius, time, Auro.Violet.speed * Tempo)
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
): Modifier {
    val stage = LocalAmbientStage.current
    val target = glow?.intensity ?: 0f
    val staged = stage != null && glow?.inFront != true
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
    // Light arrives with some weight and leaves quickly, rather than switching.
    LaunchedEffect(target, staged) {
        light.strength.animateTo(target, tween(if (target > 0f) 650 else 450))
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
