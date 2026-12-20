package com.example.teethree.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * A live surface's light belongs to its screen: it is drawn in one layer behind the screen's
 * content, not by the surface itself, so it can never wash over the text and controls around it.
 */
class AmbientStageTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var glow by mutableStateOf<AmbientGlow?>(AmbientGlow(.7f))

    private fun show(stage: AmbientStage) {
        compose.setContent {
            T3Theme(AppTheme.Dark) {
                CompositionLocalProvider(LocalAmbientStage provides stage) {
                    Box(Modifier.size(320.dp, 400.dp).ambientCanvas(stage), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(200.dp, 80.dp).testTag("card").auroFlow(Auro.Violet, 24.dp, ambient = glow))
                    }
                }
            }
        }
    }

    @Test
    fun aLiveSurfaceHandsItsLightToTheScreen() {
        val stage = AmbientStage()
        show(stage)
        val card = compose.onNodeWithTag("card").getUnclippedBoundsInRoot()
        compose.runOnIdle {
            assertEquals(1, stage.lights.size)
            val light = stage.lights.single()
            // The stage knows where the surface is, and the light has arrived.
            with(compose.density) {
                assertEquals(card.left.toPx(), light.bounds.left, 1f)
                assertEquals(card.top.toPx(), light.bounds.top, 1f)
                assertEquals(200.dp.toPx(), light.bounds.width, 1f)
            }
            assertEquals(.7f, light.strength.value, .01f)
        }
    }

    @Test
    fun theLightLiesBehindTheScreensContent() {
        val stage = AmbientStage()
        val screen = Color(0xFF0B0C10)
        val content = Color(0xFF14161C)
        compose.setContent {
            T3Theme(AppTheme.Dark) {
                CompositionLocalProvider(LocalAmbientStage provides stage) {
                    Box(Modifier.testTag("screen").size(320.dp, 400.dp).background(screen).ambientCanvas(stage)) {
                        // Something of the screen's own, right where the light falls.
                        Box(Modifier.align(Alignment.TopCenter).padding(top = 100.dp).size(120.dp, 30.dp).background(content))
                        Box(Modifier.align(Alignment.Center).size(200.dp, 80.dp)
                            .auroFlow(Auro.Violet, 24.dp, ambient = AmbientGlow(.9f)))
                    }
                }
            }
        }
        compose.waitForIdle()
        val pixels = compose.onNodeWithTag("screen").captureToImage().toPixelMap()
        fun at(x: Int, y: Int) = with(compose.density) { pixels[x.dp.roundToPx(), y.dp.roundToPx()] }
        // The content above the card is untouched by the light...
        assertEquals(content, at(160, 115))
        // ...while the bare screen around the card is lit where the travelling wedge is.
        // The card spans (60, 160) to (260, 240); look just outside it all the way round.
        val around = listOf(46 to 200, 274 to 200, 160 to 146, 160 to 254, 100 to 146, 220 to 146, 100 to 254, 220 to 254)
        val lit = around.map { (x, y) -> at(x, y) }.maxBy { it.red + it.green + it.blue }
        assertTrue("expected light on the screen, got $lit", lit.red + lit.green + lit.blue > screen.red + screen.green + screen.blue + .06f)
    }

    @Test
    fun theLightLeavesTheStageWhenTheSurfaceRests() {
        val stage = AmbientStage()
        show(stage)
        compose.runOnIdle { assertEquals(1, stage.lights.size) }
        glow = null
        // It fades out first, then is gone: nothing keeps the stage drawing.
        compose.waitUntil(3_000) { stage.lights.isEmpty() }
    }

    @Test
    fun lightAboveAScrimIsDrawnByTheSurfaceItself() {
        val stage = AmbientStage()
        glow = AmbientGlow(.7f, inFront = true)
        show(stage)
        compose.runOnIdle { assertTrue(stage.lights.isEmpty()) }
    }

    @Test
    fun aSharedDockLightsTheScreenItBelongsTo() {
        val stage = AmbientStage()
        val host = DockHost()
        compose.setContent {
            T3Theme(AppTheme.Dark) {
                CompositionLocalProvider(LocalDockHost provides host) {
                    Box(Modifier.size(320.dp, 400.dp)) {
                        CompositionLocalProvider(LocalAmbientStage provides stage) {
                            FloatingDockLayout(
                                "detail",
                                Modifier.fillMaxSize().ambientCanvas(stage),
                                dock = {
                                    Box(Modifier.size(200.dp, 60.dp).testTag("dock-card")
                                        .auroFlow(Auro.Violet, 20.dp, ambient = AmbientGlow(.7f)))
                                },
                            ) {}
                        }
                        // The host draws the dock out here, where the screen's stage is not provided.
                        host.Overlay("detail", Modifier.align(Alignment.BottomCenter))
                    }
                }
            }
        }
        compose.onNodeWithTag("dock-card").assertExists()
        compose.runOnIdle { assertEquals(1, stage.lights.size) }
    }
}
