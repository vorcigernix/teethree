package com.example.teethree.ui

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Picture
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

/**
 * The light's shaders compile only on a device, when a surface first draws: a mistake in them
 * would crash the screen. These build them, set every uniform the app sets, and draw them.
 */
class AuroShadersTest {
    @Before
    fun runtimeShaders() = assumeTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)

    private fun Color.rgb() = floatArrayOf(red, green, blue)

    private fun RuntimeShader.field(field: GlowPalette) {
        setFloatUniform("colorDark", field.dark.rgb())
        setFloatUniform("colorMid", field.mid.rgb())
        setFloatUniform("colorLight", field.light.rgb())
        setFloatUniform("colorAccent", field.accent.rgb())
    }

    private fun RuntimeShader.light(seconds: Float, palette: AuroPalette) {
        setFloatUniform("time", lightTime(seconds, palette))
        setFloatUniform("orbitTurn", 40f)
        setFloatUniform("boost", .3f)
    }

    /** Runtime shaders only draw on the GPU: record the drawing, render it there, read it back. */
    private fun draw(shader: RuntimeShader, width: Int, height: Int): Bitmap {
        val picture = Picture()
        picture.beginRecording(width, height)
            .drawRect(0f, 0f, width.toFloat(), height.toFloat(), Paint().apply { this.shader = shader })
        picture.endRecording()
        return Bitmap.createBitmap(picture).copy(Bitmap.Config.ARGB_8888, false)
    }

    @Test
    fun aSurfaceIsItsBaseInTheMiddleAndLitAtItsEdges() {
        val palette = Auro.Violet
        val width = 600
        val height = 320
        val shader = RuntimeShader(AURO_FLOW_AGSL).apply {
            setFloatUniform("size", width.toFloat(), height.toFloat())
            setFloatUniform("density", 2.625f)
            setFloatUniform("level", 1f)
            setFloatUniform("baseColor", palette.base.rgb())
            field(palette.field)
            setFloatUniform("particleColor", palette.particle.rgb())
            setFloatUniform("particleDensity", palette.density)
            setFloatUniform("dotScale", palette.dotScale)
            setFloatUniform("edgeMask", palette.edgeMask)
            setFloatUniform("orbitMask", palette.orbitMask)
            setFloatUniform("opacity", palette.opacity)
            light(3f, palette)
        }
        val bitmap = draw(shader, width, height)
        // The light keeps to the edges: the very middle is the surface itself...
        val middle = bitmap.getPixel(width / 2, height / 2)
        val base = palette.base.toArgb()
        for (shift in listOf(0, 8, 16)) assertEquals(((base shr shift) and 0xFF).toFloat(), ((middle shr shift) and 0xFF).toFloat(), 2f)
        // ...and somewhere round the edge it is lit, opaque all the same.
        var brightest = 0
        for (x in 0 until width step 7) for (y in listOf(6, height - 7)) {
            val pixel = bitmap.getPixel(x, y)
            assertEquals(0xFF, pixel ushr 24)
            brightest = maxOf(brightest, (pixel shr 16 and 0xFF) + (pixel shr 8 and 0xFF) + (pixel and 0xFF))
        }
        assertTrue("expected light at the edges", brightest > (base shr 16 and 0xFF) + (base shr 8 and 0xFF) + (base and 0xFF) + 60)
    }

    @Test
    fun theGlowSpillsPastTheRimAndEndsInsideItsBox() {
        val palette = Auro.Rose
        val density = 2.625f
        val reach = (110 * density).toInt()
        val card = intArrayOf(500, 220)
        val box = intArrayOf(card[0] + 2 * reach, card[1] + 2 * reach)
        val shader = RuntimeShader(AMBIENT_GLOW_AGSL).apply {
            setFloatUniform("box", box[0].toFloat(), box[1].toFloat())
            setFloatUniform("cardSize", card[0].toFloat(), card[1].toFloat())
            setFloatUniform("cardCenter", box[0] / 2f, box[1] / 2f)
            setFloatUniform("density", density)
            setFloatUniform("radius", 30 * density)
            setFloatUniform("cut", 2 * density)
            setFloatUniform("intensity", .82f)
            setFloatUniform("spread", .58f)
            setFloatUniform("orbitMask", .88f)
            setFloatUniform("grain", .016f)
            field(palette.field)
            light(3f, palette)
        }
        val bitmap = draw(shader, box[0], box[1])
        // Nothing is drawn under the card, which hides it...
        assertEquals(0, bitmap.getPixel(box[0] / 2, box[1] / 2) ushr 24)
        // ...the light is strongest just past its rim, somewhere round it...
        val rim = listOf(
            box[0] / 2 to reach - 6, box[0] / 2 to reach + card[1] + 5,
            reach - 6 to box[1] / 2, reach + card[0] + 5 to box[1] / 2,
        ).maxOf { (x, y) -> bitmap.getPixel(x, y) ushr 24 }
        assertTrue("expected light past the rim, got alpha $rim", rim > 40)
        // ...and it has gone before the edge of its box.
        for (x in 0 until box[0] step 13) assertEquals(0, bitmap.getPixel(x, 0) ushr 24)
    }

    @Test
    fun everyPaletteCompiles() {
        listOf(Auro.Rose, Auro.Violet, Auro.Listening, Auro.Composer, Auro.Steer, Auro.Running, Auro.Orb, Auro.RoseOrb)
            .forEach { palette ->
                val shader = RuntimeShader(AURO_FLOW_AGSL).apply {
                    setFloatUniform("size", 120f, 120f)
                    setFloatUniform("density", 2f)
                    setFloatUniform("level", .6f)
                    setFloatUniform("baseColor", palette.base.rgb())
                    field(palette.field)
                    setFloatUniform("particleColor", palette.particle.rgb())
                    setFloatUniform("particleDensity", palette.density)
                    setFloatUniform("dotScale", palette.dotScale)
                    setFloatUniform("edgeMask", palette.edgeMask)
                    setFloatUniform("orbitMask", palette.orbitMask)
                    setFloatUniform("opacity", palette.opacity)
                    light(0f, palette)
                }
                draw(shader, 120, 120)
            }
    }
}
