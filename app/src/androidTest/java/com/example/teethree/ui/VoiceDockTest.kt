package com.example.teethree.ui

import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.teethree.data.ComposerDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class VoiceDockTest {
    @get:Rule val compose = createComposeRule()

    private val voiceMode = mutableStateOf(true)
    private var modelOptionsOpened = 0

    private fun show(dark: Boolean = false, blur: Boolean = true, width: Dp = 412.dp) {
        compose.setContent {
            T3Theme(if (dark) AppTheme.Dark else AppTheme.Light) {
                CompositionLocalProvider(
                    LocalComposerInputMode provides
                        ComposerInputMode(voice = voiceMode.value, onChange = { voiceMode.value = it }),
                    LocalGlassBlur provides blur,
                ) {
                    TaskComposer(
                        draft = ComposerDraft(),
                        onDraftChange = {},
                        onSubmit = {},
                        onAttach = {},
                        onRemoveAttachment = {},
                        modifier = Modifier.width(width),
                        modelLabel = "Codex · high",
                        modeLabel = "Ask first",
                        onModelOptions = { modelOptionsOpened++ },
                        onModeOptions = {},
                        projectLabel = "showcase",
                    )
                }
            }
        }
    }

    @Test
    fun voiceLeadsAndTheKeyboardIsOneTapAway() {
        show()
        val dock = compose.onNodeWithTag("voice-dock").assertIsDisplayed()
        val bounds = dock.getUnclippedBoundsInRoot()
        assertTrue(bounds.bottom - bounds.top <= 164.dp)
        // The sheet's first line: where the message goes, how the agent will handle it, and
        // what kind of message it is.
        compose.onNodeWithText("showcase").assertIsDisplayed()
        compose.onNodeWithText("· Codex · high · Ask first").assertIsDisplayed()
        compose.onNodeWithText("Reply").assertIsDisplayed()
        compose.onNodeWithText("Type").assertIsDisplayed()
        compose.onNodeWithText("Talk").assertIsDisplayed()
        compose.onNodeWithContentDescription("Type instead").performClick()
        compose.runOnIdle { assertFalse(voiceMode.value) }
        compose.onNodeWithTag("chat-composer").assertIsDisplayed()
        compose.onNodeWithContentDescription("Talk instead").performClick()
        compose.runOnIdle { assertTrue(voiceMode.value) }
        compose.onNodeWithTag("voice-dock").assertIsDisplayed()
    }

    @Test
    fun theTuneButtonOpensTheTaskOptions() {
        show()
        compose.onNodeWithContentDescription("Task options").performClick()
        compose.onNodeWithContentDescription("Ask first. Choose interaction mode").assertIsDisplayed()
        compose.onNodeWithContentDescription("Model Codex · high. Choose model").performClick()
        compose.runOnIdle { assertEquals(1, modelOptionsOpened) }
    }

    @Test
    fun aNarrowDockKeepsTheKeyboardButtonAsAnIcon() {
        // A small phone, or the list pane beside an open chat: no room for the word next to
        // the orb, so the button is its icon rather than a clipped label.
        show(width = 320.dp)
        compose.onNodeWithContentDescription("Type instead").assertIsDisplayed()
        compose.onNodeWithText("Type").assertDoesNotExist()
        compose.onNodeWithTag("voice-mic").assertIsDisplayed()
    }

    @Test
    fun lowEndDevicesGetTheSolidPanel() {
        show(blur = false)
        compose.onNodeWithTag("voice-dock").assertIsDisplayed()
        compose.onNodeWithContentDescription("Type instead").performClick()
        compose.onNodeWithTag("chat-composer").assertIsDisplayed()
    }

    @Test
    fun listeningKeepsTheTargetAndExitControlsVisible() {
        compose.setContent {
            T3Theme(AppTheme.Dark) {
                Box(Modifier.width(340.dp)) {
                    ListeningPanel(rememberVoiceInput(), VoiceTarget.Steering) {}
                }
            }
        }
        compose.onNodeWithText("· steering current run").assertIsDisplayed()
        compose.onNodeWithContentDescription("Send now").assertIsDisplayed()
        compose.onNodeWithContentDescription("Discard what you said").assertIsDisplayed()
        compose.onNodeWithContentDescription("Edit before sending").assertIsDisplayed()
    }

    @Test
    fun darkThemeDock() {
        show(dark = true)
        compose.onNodeWithTag("voice-dock").assertIsDisplayed()
    }
}
