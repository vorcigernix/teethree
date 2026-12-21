package com.example.teethree.ui

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import kotlin.math.floor
import kotlin.math.min
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/*
 * Aurō flow: the light on surfaces that carry an ongoing action, and the light they throw.
 *
 * It is the design's port of Gemini's image cards. Under the surface lies a soft field of colour:
 * dark in the corners, rising through a mid tone to a highlight, with an accent glowing at its
 * core. A band of light sweeps slowly across the field's contours and back, eight seconds each
 * way; where it passes, a honeycomb of tiny dots lights up and drifts like a shoal. A broad
 * spotlight orbits the surface every half minute or so, and the light gathers at its edges, so
 * the middle, where the words are, stays calm.
 *
 * The app adds what a still design cannot show. Each time the work moves on (a new step, the
 * agent starting or finishing a reply) the spotlight surges ahead and brightens, then settles;
 * the listening sheet brightens with your voice; a card that scrolls rolls its spotlight round,
 * as if lit from a fixed point. When the action ends the light dims over a breath and everything
 * goes still.
 *
 * Behind a live surface the same light spills out onto the screen, following the spotlight. It is
 * drawn by the screen, in one layer behind all of its content (see [AmbientStage]); it never
 * washes over text, cards or the dock.
 *
 * Only what the agent is doing right now moves: a request waiting on you, a running task, the
 * live step, the listening sheet. Everything at rest holds still and a little dimmer, so moving
 * light always means "something is happening".
 */

/**
 * The colour field a surface's light reads, and that its glow spills onto the screen: [dark] in
 * the corners, through [mid] to the [light] highlight, with [accent] at the core.
 */
@Immutable
internal data class GlowPalette(val dark: Color, val mid: Color, val light: Color, val accent: Color)

@Immutable
internal data class AuroPalette(
    /** What the surface is made of, where the light is not. */
    val base: Color,
    val field: GlowPalette,
    /** The dots, added onto the field where the sweep lights them. */
    val particle: Color,
    /** How fast the sweep, the dots and the spotlight move: 1 is a turn of the spotlight in 24 s. */
    val speed: Float,
    /**
     * Where in their cycles the surface's lights start, in seconds, so neighbouring surfaces never
     * move in step. Its glow shares it, so the two always agree.
     */
    val phase: Float,
    /** How close the dots sit (1 is the design's spacing) and how large they grow. */
    val density: Float = 1f,
    val dotScale: Float = 1f,
    /** How strongly the light keeps to the edges, leaving the middle calm (0 lights it evenly). */
    val edgeMask: Float = 1f,
    /** How much the orbiting spotlight shapes the light (0 lights all the way round). */
    val orbitMask: Float = .82f,
    /** How strongly the light shows over [base]. */
    val opacity: Float = .92f,
)

internal object Auro {
    internal val RoseGlow =
        GlowPalette(Color(0xFF1E0E1A), Color(0xFFA33666), Color(0xFFF5A084), Color(0xFFE0487E))
    internal val VioletGlow =
        GlowPalette(Color(0xFF10122E), Color(0xFF4944A8), Color(0xFF5BD0E8), Color(0xFF7A50F0))
    private val RunningField =
        GlowPalette(Color(0xFF141620), Color(0xFF2A2B4A), Color(0xFF3E6B84), Color(0xFF44387A))

    /** Waiting on you: approvals and questions. */
    val Rose = AuroPalette(
        base = Color(0xFF120B12),
        field = RoseGlow,
        particle = Color(0xFFFFDCE8),
        speed = .85f,
        phase = 17.6f,
    )

    /** Working: the live step. */
    val Violet = AuroPalette(
        base = Color(0xFF0B0C18),
        field = VioletGlow,
        particle = Color(0xFFD8EEFF),
        speed = .9f,
        phase = 17.8f,
    )

    /** Listening, the composer, and the same sheet leading with the live step in a running chat. */
    val Listening = Violet.copy(phase = 17.9f)
    val Composer = Violet.copy(phase = 18f)
    val Steer = Violet.copy(phase = 17.7f)

    /**
     * A running task on the chat list: the quiet one. A dark card with only a breath of the light,
     * which never spills onto the screen: the request and the dock keep that.
     */
    val Running = AuroPalette(
        base = Color(0xFF14161C),
        field = RunningField,
        particle = Color(0xFFB8D6F0),
        speed = .7f,
        phase = 0f,
        dotScale = .9f,
        orbitMask = .85f,
        opacity = .34f,
    )

    /**
     * Round marks: the talk orb and the running orb. Too small for the design's lattice, so the
     * dots sit closer and smaller, and the light reaches into the middle.
     */
    val Orb = Violet.copy(density = 2f, dotScale = .6f, edgeMask = .45f, orbitMask = .7f, opacity = 1f)

    /** The round mark in rose, for a task that stopped to ask you something. */
    val RoseOrb = Rose.copy(density = 2f, dotScale = .6f, edgeMask = .45f, orbitMask = .7f, opacity = 1f)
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

/** How much of its light a surface keeps at rest, held still. */
private const val RestLevel = .6f

/** Light arrives with some weight, and leaves over a breath, gathering pace, rather than switching off. */
private const val ArriveMillis = 900
private const val FadeMillis = 1400
private val FadeEasing = CubicBezierEasing(.4f, 0f, 1f, 1f)

/** A surge: how far round the spotlight jumps ahead when the work moves on, and how it settles. */
private const val SurgeTurn = .22f
private const val SurgeMillis = 1300
private val SurgeEasing = CubicBezierEasing(.16f, 1f, .3f, 1f)

/**
 * How far round a surface's spotlight turns as the surface travels one [PositionSpan] down the
 * screen, as if lit from a fixed point: scroll a live card and its light rolls with it.
 */
private const val PositionTurn = .25f
private val PositionSpan = 800.dp

/** Where the spotlight stands, how strongly it burns and how far it reaches, as both shaders take it. */
private const val LIGHT_AGSL = """
uniform float time;
uniform float orbitTurn;
uniform float boost;

// The sweep: a band of light that runs across the field's contours, from its brightest to its
// darkest over eight seconds and back, easing in at each end. 0..1 at a point of raw luma.
float contour(float rawLuma, float t) {
    float pingPong = 0.5 - 0.5 * cos(3.14159265 * t / 8.0);
    float progress = clamp(0.08 + 0.84 * pingPong, 0.0, 1.0);
    float scanPos = mix(1.0952381, -0.0952381, progress);
    float envelope = smoothstep(0.0, 0.08, progress) * (1.0 - smoothstep(0.92, 1.0, progress));
    float band = 1.0 - smoothstep(0.0, 0.8, abs(rawLuma - scanPos));
    return clamp(pow(band, 1.2) * envelope, 0.0, 1.0);
}

// How far, in degrees clockwise, a point lies past the start of the orbiting spotlight. c is the
// point from the surface's centre, stretched to its shape, y down. The spotlight turns once in
// 24 units of time, plus the turn surges and scrolling give it.
float orbitAngle(float2 c, float t) {
    float cy = abs(c.y) < 0.00001 ? 0.00001 : -c.y;
    float ang = mod(atan(c.x, cy) * 57.2957795 + 360.0, 360.0);
    float rot = mod(t * 15.0 + orbitTurn, 360.0);
    return mod(ang - rot + 360.0, 360.0);
}
"""

// The light on a surface. A port of the design's gemini-image-effect shader, which draws every
// dot of the lattice near each pixel; this finds the few that can reach a pixel instead, so a
// phone can run it. Positions are in dp, scaled to the design's units of ten.
internal const val AURO_FLOW_AGSL = """
uniform float2 size;
uniform float density;
uniform float level;
uniform float3 baseColor;
uniform float3 colorDark;
uniform float3 colorMid;
uniform float3 colorLight;
uniform float3 colorAccent;
uniform float3 particleColor;
uniform float particleDensity;
uniform float dotScale;
uniform float edgeMask;
uniform float orbitMask;
uniform float opacity;
$LIGHT_AGSL
float3 sourceField(float2 uv) {
    float diag = clamp((uv.x + uv.y) * 0.5, 0.0, 1.0);
    float3 col = (diag < 0.5 ? mix(colorDark, colorMid, diag * 2.0) : mix(colorMid, colorLight, (diag - 0.5) * 2.0)) * 0.5;
    float a1 = clamp(1.0 - length((uv - float2(0.34, 0.32)) * float2(1.0, 1.3333)) / 0.5, 0.0, 1.0) * 0.34;
    col = mix(col, mix(colorLight, float3(1.0), 0.25), a1);
    float a2 = clamp(1.0 - length((uv - float2(0.72, 0.70)) * float2(1.0, 1.3333)) / 0.55, 0.0, 1.0) * 0.6;
    col = mix(col, colorDark * 0.7, a2);
    float a3 = clamp(1.0 - length((uv - float2(0.5, 0.5)) * float2(1.0, 1.3333)) / 0.35, 0.0, 1.0) * 0.45;
    col = mix(col, colorAccent, a3);
    return clamp(col, 0.0, 1.0);
}

float blurredLuma(float2 uv) {
    float2 o = float2(0.035, 0.028);
    float3 c = sourceField(uv) * 0.28;
    c += (sourceField(clamp(uv + float2(o.x, 0.0), 0.0, 1.0)) + sourceField(clamp(uv - float2(o.x, 0.0), 0.0, 1.0))
        + sourceField(clamp(uv + float2(0.0, o.y), 0.0, 1.0)) + sourceField(clamp(uv - float2(0.0, o.y), 0.0, 1.0))) * 0.12;
    c += (sourceField(clamp(uv + o, 0.0, 1.0)) + sourceField(clamp(uv + float2(-o.x, o.y), 0.0, 1.0))
        + sourceField(clamp(uv + float2(o.x, -o.y), 0.0, 1.0)) + sourceField(clamp(uv - o, 0.0, 1.0))) * 0.06;
    return dot(c, float3(0.299, 0.587, 0.114));
}

// The design's turbulence, each octave's sines doubled from the one before (sin 2a = 2 sin a cos a).
float2 turbulence(float2 p) {
    float3 p1 = float3(p.x * 3.6 + 12.34, p.y * 4.0 + 56.78, (p.x + p.y) * 2.4 + 91.23);
    float3 p2 = p1 + float3(74.52, 128.6, 140.1);
    float3 s1 = sin(p1);
    float3 s2 = sin(p2);
    float3 s1b = 2.0 * s1 * cos(p1);
    float3 s2b = 2.0 * s2 * cos(p2);
    float3 s1c = 2.0 * s1b * (1.0 - 2.0 * s1 * s1);
    float3 s2c = 2.0 * s2b * (1.0 - 2.0 * s2 * s2);
    float3 one = float3(1.0);
    return float2(dot(s1 + 0.5 * s1b + 0.25 * s1c, one), dot(s2 + 0.5 * s2b + 0.25 * s2c, one)) * 0.57142857;
}

// How far the drifting current carries the dot of a lattice site, in design units.
float2 displace(float2 site, float2 drift) {
    float2 n = clamp(turbulence(site * 0.045 + drift) * 0.5 + 0.5, 0.0, 1.0);
    return smoothstep(float2(0.0), float2(0.74), n) * 2.0 - 1.0;
}

// The design's 3D noise that swells and shrinks the dots.
float fbm3(float3 p) {
    float3 q = p;
    q += 0.35 * sin(q.yzx * 1.4 + float3(0.0, 2.1, 4.2));
    q += 0.25 * cos(q.zxy * 2.3 + float3(1.5, 3.7, 0.8));
    float3x3 m = float3x3(0.0, 0.8, 0.6, -0.8, 0.36, -0.48, -0.6, -0.48, 0.64);
    float val = 0.0;
    float amp = 0.5;
    for (int i = 0; i < 4; i++) {
        float d1 = dot(q, float3(0.81, 0.43, -0.39));
        float d2 = dot(q, float3(-0.42, 0.77, 0.48));
        float d3 = dot(q, float3(0.41, -0.47, 0.78));
        float wave = sin(d1) * cos(d2) + sin(d2) * cos(d3) + sin(d3) * cos(d1);
        wave += 0.3 * sin(d1 * 1.3 - d2 * 1.7 + d3 * 1.1);
        val += amp * wave;
        q = m * q * 1.97 + float3(1.71, 2.93, 4.17);
        q += 0.15 * sin(q.yzx * 1.8);
        amp *= 0.5;
    }
    return val * 0.55;
}

// How much of a dot covers this pixel. The lattice is a honeycomb turned 45 degrees, and every dot
// drifts up to a unit from its site. Undoing the drift as it is at this pixel lands near the site
// whose dot is here; its dot and those of its neighbours are the only ones that can reach.
float particles(float2 uv, float2 res, float t, float luma) {
    float matte = smoothstep(0.0, 0.3, luma);
    if (matte < 0.0001) return 0.0;
    float spacing = 0.47 / max(0.3, particleDensity);
    float inv = 1.0 / spacing;
    float2x2 rotM = float2x2(0.70710678, 0.70710678, -0.70710678, 0.70710678);
    float2x2 unrotM = float2x2(0.70710678, -0.70710678, 0.70710678, 0.70710678);
    // The pixel, carried along with the dots as the sweep passes.
    float2 here = (uv - 0.5) * res * 0.1 + float2(luma * 0.185);
    float2 drift = float2(t * 0.3);
    float base = 0.098 * dotScale;
    float reach = max(0.08, base * 1.833) * 1.1;
    float2 q = unrotM * (here - displace(here, drift));
    float row0 = floor(q.y * inv);
    float acc = 0.0;
    for (int r = 0; r <= 1; r++) {
        float row = row0 + float(r);
        float offset = (1.0 - fract(row * 0.5) * 2.0) * spacing * 0.5;
        float col0 = floor((q.x - offset) * inv);
        for (int k = 0; k <= 1; k++) {
            float2 site = rotM * float2((col0 + float(k)) * spacing + offset, row * spacing);
            float2 center = site + displace(site, drift);
            float2 diff = here - center;
            float d2 = dot(diff, diff);
            if (d2 < reach * reach) {
                float3 np = float3(center * 0.08, 0.0) + float3(0.79, 0.74, 1.0) * (t * 0.7);
                float n = clamp(fbm3(np) * 0.5 + 0.5, 0.0, 1.0);
                float n4 = n * n;
                n4 *= n4;
                float rawRadius = base * mix(1.0, mix(0.167, 1.833, n4), 0.98);
                float dotRadius = max(0.08, rawRadius);
                float outer = dotRadius * 1.1;
                if (d2 < outer * outer) {
                    float coverage = (1.0 - smoothstep(dotRadius * 0.5, outer, sqrt(d2))) * smoothstep(0.0, 0.08, rawRadius);
                    float w = coverage * matte;
                    acc = acc + w * (1.0 - acc);
                }
            }
        }
    }
    return acc;
}

half4 main(float2 frag) {
    float2 res = size / density;
    float2 uv = frag / size;
    float t = time;
    // Where the light is: at the edges, more than in the middle, and most under the spotlight.
    float hx = clamp(min(uv.x, 1.0 - uv.x) / 0.496, 0.0, 1.0);
    float mx = 1.0 - hx * hx * (3.0 - 2.0 * hx);
    float hy = clamp(min(uv.y, 1.0 - uv.y) / 0.44, 0.0, 1.0);
    float my = 1.0 - hy * hy * (3.0 - 2.0 * hy);
    float host = mix(1.0, clamp(mx + my - mx * my, 0.0, 1.0), edgeMask);
    float2 c = (uv - 0.5) * float2(res.x / max(1.0, res.y), 1.0);
    float a = orbitAngle(c, t);
    float conic = mix(0.16, 1.0, smoothstep(0.0, 90.0, a) * (1.0 - smoothstep(190.0, 280.0, a)));
    conic = mix(0.16, conic, smoothstep(0.0, 0.22, length(c)));
    float fx = clamp(opacity * host * mix(1.0, conic, orbitMask) * level * (1.0 + 0.35 * boost), 0.0, 1.0);
    if (fx < 0.003) return half4(half3(baseColor), 1.0);

    // The field, rippling a little, and the sweep across it.
    float aspect = max(0.001, res.x / res.y);
    float2 pWave = uv * float2(aspect, 1.0);
    float wA = sin(dot(pWave, float2(0.8, 0.6)) * 5.0 + t * 1.1);
    float wB = sin(dot(pWave, float2(-0.6, 0.8)) * 7.0 - t * 0.8) * 0.5;
    float2 wave = (float2(-0.6, 0.8) * wA + float2(0.8, 0.6) * wB) * 0.002 * min(res.x, res.y);
    float2 baseUv = clamp(uv + wave / res, 0.0, 1.0);
    float luma = contour(blurredLuma(baseUv), t);
    float3 bg = sourceField(clamp(baseUv + luma * (float2(1.85) / res), 0.0, 1.0));
    // The sweep brightens the field as a colour dodge, in linear light.
    float3 linB = pow(bg, float3(2.2));
    float linF = pow(luma, 2.2);
    float3 lit = pow(clamp(linB / max(float3(0.0001), float3(1.0 - linF * 0.91)), 0.0, 1.0), float3(0.454545));
    // The dots, added on top.
    float dots = particles(uv, res, t, luma);
    float3 rgb = mix(lit, clamp(lit + particleColor * 1.2, 0.0, 1.0), dots);
    return half4(half3(rgb * fx + baseColor * (1.0 - fx)), 1.0);
}
"""

// The light a surface throws on the screen: a port of the design's ambient-glow shader. The same
// field and sweep as the surface, spilling past its rounded rim, close and bright, then wide and
// faint, under the same orbiting spotlight, and gone before the edge of the box it is drawn in.
// Premultiplied output, so it composites as light.
internal const val AMBIENT_GLOW_AGSL = """
uniform float2 box;
uniform float2 cardSize;
uniform float2 cardCenter;
uniform float density;
uniform float radius;
uniform float cut;
uniform float intensity;
uniform float spread;
uniform float orbitMask;
uniform float grain;
uniform float3 colorDark;
uniform float3 colorMid;
uniform float3 colorLight;
uniform float3 colorAccent;
$LIGHT_AGSL
float hash(float2 p) { return fract(sin(dot(p, float2(127.1, 311.7))) * 43758.5453); }

float3 glowField(float2 uv) {
    float diag = clamp((uv.x + uv.y) * 0.5, 0.0, 1.0);
    float3 col = (diag < 0.5 ? mix(colorDark, colorMid, diag * 2.0) : mix(colorMid, colorLight, (diag - 0.5) * 2.0)) * 0.65;
    float a1 = clamp(1.0 - length((uv - float2(0.34, 0.32)) * float2(1.0, 1.3333)) / 0.5, 0.0, 1.0) * 0.42;
    col = mix(col, mix(colorLight, float3(1.0), 0.15), a1);
    float a2 = clamp(1.0 - length((uv - float2(0.72, 0.70)) * float2(1.0, 1.3333)) / 0.55, 0.0, 1.0) * 0.35;
    col = mix(col, colorMid, a2);
    float a3 = clamp(1.0 - length((uv - float2(0.5, 0.5)) * float2(1.0, 1.3333)) / 0.42, 0.0, 1.0) * 0.55;
    col = mix(col, colorAccent, a3);
    return clamp(col, 0.0, 1.0);
}

half4 main(float2 frag) {
    float2 px = (frag - cardCenter) / density;
    float2 cardSz = max(cardSize / density, float2(32.0));
    float2 halfCard = cardSz * 0.5;
    float r = min(radius / density, min(halfCard.x, halfCard.y));
    float2 q = abs(px) - (halfCard - float2(r));
    float sd = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
    // Under an opaque surface the light is never seen: skip the work, and leave no filled shape
    // behind should the surface be clipped away while its light is not.
    if (sd * density < -cut) return half4(0.0);
    float t = time;
    float aspect = max(0.001, cardSz.x / cardSz.y);
    float2 cardUv = clamp(px / cardSz + 0.5, 0.0, 1.0);
    float2 pWave = cardUv * float2(aspect, 1.0);
    float wA = sin(dot(pWave, float2(0.8, 0.6)) * 5.0 + t * 1.1);
    float wB = sin(dot(pWave, float2(-0.6, 0.8)) * 7.0 - t * 0.8) * 0.5;
    float2 wave = (float2(-0.6, 0.8) * wA + float2(0.8, 0.6) * wB) * 0.006 * min(cardSz.x, cardSz.y);
    float3 field = glowField(clamp(cardUv + wave / cardSz, 0.0, 1.0));
    float luma = contour(dot(field, float3(0.299, 0.587, 0.114)), t);
    float3 linB = pow(field, float3(2.2));
    float linF = pow(luma * 0.85, 2.2);
    float3 dodged = pow(clamp(linB / max(float3(0.0001), float3(1.0 - linF * 0.82)), 0.0, 1.0), float3(0.454545));

    float a = orbitAngle((px / cardSz) * float2(aspect, 1.0), t);
    float conic = mix(0.12, 1.0, smoothstep(0.0, 105.0, a) * (1.0 - smoothstep(185.0, 295.0, a)));
    float orbit = mix(1.0, conic, orbitMask);

    float dOut = max(sd, 0.0);
    float reach = max(18.0, spread * 100.0) * (0.9 + 0.22 * luma);
    float tight = exp(-dOut / (reach * 0.42));
    float halo = tight * 0.58 + exp(-dOut / (reach * 1.15)) * 0.42;
    float edge = min(min(frag.x, box.x - frag.x), min(frag.y, box.y - frag.y)) / density;
    float alpha = halo * orbit * smoothstep(0.0, 32.0, edge) * (0.78 + 0.32 * luma) * intensity * (1.0 + 0.5 * boost);
    alpha = clamp(alpha, 0.0, 0.88);
    float3 col = mix(dodged, mix(colorAccent, colorLight, 0.45), tight * 0.35);
    float n = (hash(floor(frag)) - 0.5) * grain * alpha;
    return half4(half3(clamp(col * alpha + n, 0.0, 1.0)), alpha);
}
"""

/** The design's still frame: the moment a surface shows while it rests, and starts moving from. */
private const val StillTime = 0f

/**
 * A surface's light time, in the units its shaders take: the design's clock, offset by its phase
 * and run at its speed, so a surface and its glow always show the same moment.
 */
internal fun lightTime(seconds: Float, palette: AuroPalette) = (seconds + 2.5f) * palette.speed + palette.phase

/**
 * One clock for all light, advanced by the frames of whichever live surfaces are on screen.
 * Counting frame time ourselves (rather than each surface running its own animation) keeps a
 * surface and its light in step even though the screen draws them in different places, and
 * means a pause in drawing, such as leaving the app, never makes the light jump.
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

/** A surface's own light time: it runs on [AuroClock] while live and holds its frame at rest. */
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
private fun RuntimeShader.setField(field: GlowPalette) {
    setFloatUniform("colorDark", field.dark.rgb())
    setFloatUniform("colorMid", field.mid.rgb())
    setFloatUniform("colorLight", field.light.rgb())
    setFloatUniform("colorAccent", field.accent.rgb())
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun auroShader(palette: AuroPalette) = RuntimeShader(AURO_FLOW_AGSL).apply {
    setFloatUniform("baseColor", palette.base.rgb())
    setField(palette.field)
    setFloatUniform("particleColor", palette.particle.rgb())
    setFloatUniform("particleDensity", palette.density)
    setFloatUniform("dotScale", palette.dotScale)
    setFloatUniform("edgeMask", palette.edgeMask)
    setFloatUniform("orbitMask", palette.orbitMask)
    setFloatUniform("opacity", palette.opacity)
}

/**
 * How strongly a live surface lights the screen behind it, and how far: at most [reachX] to its
 * sides and [reachY] above and below, falling off over about [spread] × 100 dp. [level] (0..1,
 * read during draw) swells it, e.g. with the speaker's voice. Light normally lies behind all of
 * the screen's content; [inFront] draws it right behind the surface instead, for a sheet that
 * sits above a scrim the light must not disappear under.
 */
@Immutable
internal data class AmbientGlow(
    val intensity: Float,
    val reachX: Dp = 110.dp,
    val reachY: Dp = 110.dp,
    val spread: Float = .6f,
    val level: (() -> Float)? = null,
    val inFront: Boolean = false,
)

/** The design's spotlight focus for the light on the screen: a touch broader than on the surface. */
private const val GlowOrbitMask = .88f

/** One surface's light, as the stage draws it. */
@Stable
internal class AmbientLight {
    var palette by mutableStateOf(Auro.Violet)
    var glow by mutableStateOf(AmbientGlow(0f))
    var cornerRadius by mutableStateOf(0.dp)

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

    /** How far round the edge surges have carried the spotlight, in rounds; it eases to each new target. */
    val surge = Animatable(0f)

    /** The last [auroFlow] pulse key seen, to tell a change from the first sight of one. */
    internal var pulse: Any? = NoPulse
    internal var attached = false
    private var shader: RuntimeShader? = null

    /**
     * Points the spotlight for the moment [seconds]: where it is, with any surge and the turn its
     * place on screen gives it ([span] is [PositionSpan] in pixels), and how much brighter it
     * burns (a surge settling, or the voice the surface listens to). The surface and its light on
     * the screen both use this, so they always agree.
     */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun RuntimeShader.setLight(seconds: Float, span: Float) {
        setFloatUniform("time", lightTime(seconds, palette))
        val turn = surge.value + PositionTurn * bounds.top / span
        setFloatUniform("orbitTurn", (turn - floor(turn)) * 360f)
        val surging = ((surge.targetValue - surge.value) / SurgeTurn).coerceIn(0f, 1f)
        val voice = (glow.level?.invoke() ?: 0f).coerceIn(0f, 1f)
        setFloatUniform("boost", maxOf(surging, .8f * voice))
    }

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
        val swell = 1f + .3f * (glow.level?.invoke() ?: 0f).coerceIn(0f, 1f)
        // On a dark screen the glow is light; on a light one it is a faint tint.
        val scale = if (dark) 1f else .42f
        translate(topLeft.x - rx, topLeft.y - ry) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val s = shader ?: RuntimeShader(AMBIENT_GLOW_AGSL).also { shader = it }
                s.setFloatUniform("box", box.width, box.height)
                s.setFloatUniform("cardSize", surface.width, surface.height)
                s.setFloatUniform("cardCenter", box.width / 2, box.height / 2)
                s.setFloatUniform("density", density)
                s.setFloatUniform("radius", min(cornerRadius.toPx(), surface.minDimension / 2f))
                // Keep a hair of light under the antialiased edge. Once the surface is gone its
                // light fades out whole, as a soft pool rather than an empty outline.
                s.setFloatUniform("cut", if (opaque && attached) 2f * density else 1e9f)
                s.setLight(time(), PositionSpan.toPx())
                s.setFloatUniform("intensity", amount * swell * scale)
                s.setFloatUniform("spread", glow.spread)
                s.setFloatUniform("orbitMask", GlowOrbitMask)
                s.setFloatUniform("grain", .016f)
                s.setField(palette.field)
                drawRect(ShaderBrush(s), size = box)
            } else {
                // Android 12 has no runtime shaders: a still halo in the accent, as wide and as
                // tall as the light would reach.
                val center = Offset(box.width / 2, box.height / 2)
                val r = box.height / 2
                scale(box.width / box.height, 1f, center) {
                    drawCircle(
                        Brush.radialGradient(
                            0f to palette.field.accent.copy(alpha = .4f * amount * scale),
                            1f to Color.Transparent,
                            center = center,
                            radius = r,
                        ),
                        r,
                        center,
                        blendMode = if (dark) BlendMode.Screen else BlendMode.SrcOver,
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
 * Fills the element with a lit surface, clipped to a rounded rectangle of [cornerRadius] (a pill
 * when it is larger than half the height), with a soft dark shadow under it. When [ambient] is
 * given the surface comes alive: its light brightens and moves, and spills onto the screen behind.
 * Each change of [pulse] while it is alive makes the spotlight surge ahead. The light moves while
 * [moving] (by default, whenever it glows) and otherwise holds still, a little dimmer. Lay content
 * on top in white.
 */
@Composable
internal fun Modifier.auroFlow(
    palette: AuroPalette,
    cornerRadius: Dp,
    ambient: AmbientGlow? = null,
    moving: Boolean = ambient != null,
    shadowColor: Color = Color.Black,
    shadowAlpha: Float = .34f,
    shadowBlur: Dp = 28.dp,
    shadowOffset: Dp = 12.dp,
    pulse: Any? = LocalLightPulse.current,
): Modifier {
    val light = remember { AmbientLight().apply { opaque = true } }
    // The light finishes dimming before the surface goes still.
    val active = moving || ambient != null
    val level = remember { Animatable(if (active) 1f else 0f) }
    val reduced = rememberReducedMotion()
    LaunchedEffect(active) {
        if (active) level.animateTo(1f, if (reduced) tween(0) else tween(ArriveMillis, easing = FastOutSlowInEasing))
        else level.animateTo(0f, if (reduced) tween(0) else tween(FadeMillis, easing = FadeEasing))
    }
    val fading by remember(light) { derivedStateOf { light.strength.value > .01f || level.value in .01f..<.99f } }
    val time = rememberResinTime(moving || fading)
    val shape = RoundedCornerShape(cornerRadius)
    val shadow = if (shadowAlpha > 0f) {
        Modifier.dropShadow(
            shape,
            Shadow(radius = shadowBlur, color = shadowColor.copy(alpha = shadowAlpha), offset = DpOffset(0.dp, shadowOffset)),
        )
    } else Modifier
    return this
        .ambientSource(light, palette, ambient, cornerRadius, time, pulse)
        .then(shadow)
        .clip(shape)
        .drawWithCache {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val shader = auroShader(palette).apply {
                    setFloatUniform("size", size.width, size.height)
                    setFloatUniform("density", density)
                }
                val brush = ShaderBrush(shader)
                val span = PositionSpan.toPx()
                onDrawBehind {
                    with(light) { shader.setLight(time(), span) }
                    shader.setFloatUniform("level", RestLevel + (1f - RestLevel) * level.value)
                    drawRect(brush)
                }
            } else {
                // Android 12 has no runtime shaders: the field as a still gradient over the base.
                val field = palette.field
                val alpha = palette.opacity * .55f
                val brush = Brush.linearGradient(
                    0f to field.dark.copy(alpha = alpha),
                    .5f to field.mid.copy(alpha = alpha),
                    1f to field.light.copy(alpha = alpha * .6f),
                    start = Offset.Zero,
                    end = Offset(size.width, size.height),
                )
                onDrawBehind {
                    drawRect(palette.base)
                    drawRect(brush)
                }
            }
        }
}

/**
 * The same light for a surface that is not lit itself but carries something live: the keyboard
 * composer while the agent works, the line that shows the app reaching for the desktop. Apply it
 * before any clip.
 */
@Composable
internal fun Modifier.ambientLight(
    palette: AuroPalette,
    glow: AmbientGlow?,
    cornerRadius: Dp,
    pulse: Any? = LocalLightPulse.current,
): Modifier {
    val light = remember { AmbientLight() }
    val fading by remember(light) { derivedStateOf { light.strength.value > .01f } }
    val time = rememberResinTime(moving = glow != null || fading)
    return ambientSource(light, palette, glow, cornerRadius, time, pulse)
}

/**
 * Reports this element to the screen's [AmbientStage] as a source of light, or, where there is
 * no stage (dialogs, previews) or the glow asks to be [AmbientGlow.inFront], draws the light
 * right here, outside the element's bounds and under it.
 */
@Composable
private fun Modifier.ambientSource(
    light: AmbientLight,
    palette: AuroPalette,
    glow: AmbientGlow?,
    cornerRadius: Dp,
    time: () -> Float,
    pulse: Any?,
): Modifier {
    val stage = LocalAmbientStage.current
    val target = glow?.intensity ?: 0f
    val staged = stage != null && glow?.inFront != true
    val reduced = rememberReducedMotion()
    SideEffect {
        light.palette = palette
        light.cornerRadius = cornerRadius
        light.time = time
        // Keep the last glow's reach while it fades out.
        if (glow != null) light.glow = glow
        // On a stage, attaching and releasing say whether the surface is still there.
        if (!staged) light.attached = glow != null
    }
    if (staged && glow == null) return this
    LaunchedEffect(target, staged) {
        if (target > 0f) light.strength.animateTo(target, tween(if (reduced) 0 else ArriveMillis, easing = FastOutSlowInEasing))
        else light.strength.animateTo(0f, tween(if (reduced) 0 else FadeMillis, easing = FadeEasing))
    }
    // The work moved on: the spotlight surges ahead, burning brighter, then settles. Quick changes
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
