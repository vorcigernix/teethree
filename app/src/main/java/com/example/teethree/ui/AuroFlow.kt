package com.example.teethree.ui

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import kotlin.math.min

/*
 * Aurō flow: lit resin for surfaces that carry an ongoing action.
 *
 * A port of the design's auro-flow shader. A warm accent pools along the lower left, a dark pool
 * settles at the top, a cool light catches the upper right, and the whole body drifts slowly like a
 * liquid behind a bevelled glass edge. Only things the agent is doing right now get it: a request
 * waiting on you, a running task, the live step bar and the listening sheet. Everything at rest
 * stays flat, so the resin always means "something is happening".
 */

@Immutable
internal data class AuroPalette(
    val accent: Color,
    val body: Color,
    val pool: Color,
    val cool: Color,
    /** Edge light and specular strength. */
    val light: Float = .7f,
    /** Where the warm band sits, 0 at the bottom edge and 1 at the top. */
    val height: Float = .3f,
    /** The outer shadow that makes the surface glow onto the screen around it. */
    val glow: Color,
)

internal object Auro {
    /** Waiting on you: approvals and questions. */
    val Rose = AuroPalette(
        accent = Color(0xFFFF4F86),
        body = Color(0xFFB5405A),
        pool = Color(0xFF16060F),
        cool = Color(0xFFFF9A6B),
        glow = Color(0xFFFF3D7F),
    )

    /** Working and listening: the large live surfaces. */
    val Violet = AuroPalette(
        accent = Color(0xFF8A55FF),
        body = Color(0xFF4B46C8),
        pool = Color(0xFF08071A),
        cool = Color(0xFF38C6E0),
        glow = Color(0xFF7B4DFF),
    )

    /** Small round marks such as the running orb and the live microphone. */
    val Orb = AuroPalette(
        accent = Color(0xFF8A55FF),
        body = Color(0xFF8FA6FF),
        pool = Color(0xFF08071A),
        cool = Color(0xFF6FE3F0),
        light = 1f,
        height = .5f,
        glow = Color(0xFF7B4DFF),
    )

    /** The round mark in the rose palette, for a task that stopped to ask you something. */
    val RoseOrb = Rose.copy(body = Color(0xFFFF8FB0), light = 1f, height = .5f)
}

private const val AURO_FLOW_AGSL = """
uniform float2 size;
uniform float radius;
uniform float density;
uniform float time;
uniform float bevel;
uniform float lightAmt;
uniform float height;
uniform float3 accent;
uniform float3 body;
uniform float3 pool;
uniform float3 coolColor;

float hash(float2 p) { return fract(sin(dot(p, float2(127.1, 311.7))) * 43758.5453); }

half4 main(float2 frag) {
    float2 p = frag - size * 0.5;
    float2 d = abs(p) - (size * 0.5 - float2(radius));
    float outside = length(max(d, 0.0)) + min(max(d.x, d.y), 0.0) - radius;
    float dist = max(-outside, 0.0) / density;
    float2 g = d.x > 0.0 && d.y > 0.0 ? normalize(d) : (d.x > d.y ? float2(1.0, 0.0) : float2(0.0, 1.0));
    float2 inward = -g * float2(p.x >= 0.0 ? 1.0 : -1.0, p.y >= 0.0 ? -1.0 : 1.0);
    float2 uv = float2(frag.x / size.x, 1.0 - frag.y / size.y);

    float shoulder = 1.0 - clamp(dist / max(bevel, 0.1), 0.0, 1.0);
    float z = sqrt(max(0.001, 1.0 - shoulder * shoulder));
    float3 normal = normalize(float3(-inward * shoulder * 0.27, z));
    float2 q = uv + inward * shoulder * 0.27 * 0.028;
    float t = time * 0.5;
    q += 0.8 * float2(0.045 * sin(q.y * 5.0 + t), 0.060 * sin(q.x * 5.5 - t * 0.8));

    float wy = (q.y - height + 0.025) / 0.21;
    float warm = exp(-wy * wy) * (1.0 - smoothstep(0.12, 0.88, q.x));
    float3 col = mix(body, accent, clamp(warm * 1.2, 0.0, 0.98));
    float px = abs((q.x - 0.34) / 0.49);
    float py = abs((q.y - 0.92) / (1.08 - height));
    float poolMask = exp(-px * px * px * px - py * py * py * py);
    col = mix(col, pool, smoothstep(0.12, 0.86, poolMask));
    float cool = smoothstep(0.52, 0.98, q.x) * smoothstep(0.50, 0.98, q.y);
    col = mix(col, coolColor, clamp(cool, 0.0, 1.0));
    float left = 1.0 - smoothstep(0.08, 0.48, uv.x);
    float accentEdge = exp(-dist / (bevel * 0.60)) * left;
    col = mix(col, accent, clamp(accentEdge * 1.2 * 0.88, 0.0, 0.95));

    float3 lightDir = normalize(float3(-0.65, 0.65, 0.8));
    float diffuse = dot(normal, lightDir);
    col *= 1.0 - 0.27 * 0.23 * shoulder + 0.27 * 0.14 * shoulder * diffuse;
    float spec = pow(max(dot(normal, normalize(lightDir + float3(0.0, 0.0, 1.0))), 0.0), 22.0);
    col += mix(float3(1.0), body, 0.5) * spec * shoulder * lightAmt * 0.6;
    float rim = exp(-dist / 1.6);
    col += rim * lightAmt * mix(accent * 0.34, coolColor * 0.75, uv.x);
    float fx = (q.x - 0.67) / 0.15;
    float frost = exp(-fx * fx) * smoothstep(0.4, 0.9, q.y);
    col += (hash(floor(frag)) - 0.5) * 0.06 * (0.2 + frost * 2.0);
    return half4(half3(clamp(col, 0.0, 1.0)), 1.0);
}
"""

// Read during draw only, so the flowing resin redraws without recomposing anything.
@Composable
private fun auroTime(): State<Float>? {
    if (rememberReducedMotion()) return null
    return rememberInfiniteTransition(label = "auro flow").animateFloat(
        0f, 600f,
        infiniteRepeatable(tween(600_000, easing = LinearEasing)),
        label = "time",
    )
}

private fun Color.rgb() = floatArrayOf(red, green, blue)

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun auroShader(palette: AuroPalette, bevel: Float) = RuntimeShader(AURO_FLOW_AGSL).apply {
    setFloatUniform("bevel", bevel)
    setFloatUniform("lightAmt", palette.light)
    setFloatUniform("height", palette.height)
    setFloatUniform("accent", palette.accent.rgb())
    setFloatUniform("body", palette.body.rgb())
    setFloatUniform("pool", palette.pool.rgb())
    setFloatUniform("coolColor", palette.cool.rgb())
}

/**
 * Fills the element with flowing resin, clipped to a rounded rectangle of [cornerRadius] (a pill
 * when it is larger than half the height), and casts the palette's glow around it. Lay content on
 * top in white. [bevel] is the width of the lit glass edge.
 */
@Composable
internal fun Modifier.auroFlow(
    palette: AuroPalette,
    cornerRadius: Dp,
    bevel: Dp = 16.dp,
    glowAlpha: Float = .19f,
    glowBlur: Dp = 32.dp,
    glowOffset: Dp = 8.dp,
): Modifier {
    val time = auroTime()
    val shape = RoundedCornerShape(cornerRadius)
    val glow = if (glowAlpha > 0f) {
        Modifier.dropShadow(
            shape,
            Shadow(radius = glowBlur, color = palette.glow.copy(alpha = glowAlpha), offset = DpOffset(0.dp, glowOffset)),
        )
    } else Modifier
    return this
        .then(glow)
        .clip(shape)
        .drawWithCache {
            val radius = min(cornerRadius.toPx(), size.minDimension / 2f)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val shader = auroShader(palette, bevel.value).apply {
                    setFloatUniform("size", size.width, size.height)
                    setFloatUniform("radius", radius)
                    setFloatUniform("density", density)
                }
                onDrawBehind {
                    // A still frame that shows all three lights when motion is reduced.
                    shader.setFloatUniform("time", time?.value ?: 2.4f)
                    drawRect(ShaderBrush(shader))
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
