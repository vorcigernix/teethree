package com.example.teethree.ui

import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.example.teethree.data.ComposerDraft
import kotlinx.coroutines.awaitCancellation
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ComposerEditingTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var current = ComposerDraft()
    private val rendered = mutableStateOf(current)

    @OptIn(ExperimentalComposeUiApi::class)
    private fun openEditor(): InputConnection {
        lateinit var connection: InputConnection
        compose.setContent {
            // Drive the real editor connection without a second keyboard modifying its selection.
            InterceptPlatformTextInput(
                interceptor = { request, _ ->
                    connection = request.createInputConnection(EditorInfo())
                    awaitCancellation()
                }
            ) {
                T3Theme(AppTheme.Light) {
                    CompositionLocalProvider(LocalComposerInputMode provides ComposerInputMode(false, {})) {
                        TaskComposer(
                            draft = rendered.value,
                            readDraft = { current },
                            onDraftChange = { current = current.copy(text = it) },
                            onSubmit = {},
                            onAttach = {},
                            onRemoveAttachment = {},
                        )
                    }
                }
            }
        }
        compose.onNodeWithTag("chat-composer").performClick()
        return compose.runOnIdle { connection }
    }

    @Test
    fun keyboardCanDeleteAWordOrOneCharacterAndReplaceASelection() {
        val ime = openEditor()
        compose.runOnIdle { ime.commitText("Fix this typo", 1) }
        compose.runOnIdle { ime.deleteSurroundingText(4, 0) }
        compose.runOnIdle { assertEquals("Fix this ", current.text) }
        compose.runOnIdle { ime.deleteSurroundingText(1, 0) }
        compose.runOnIdle { assertEquals("Fix this", current.text) }
        compose.runOnIdle {
            ime.setSelection(4, 8)
            ime.commitText("it\nplease", 1)
        }
        compose.runOnIdle { assertEquals("Fix it\nplease", current.text) }
    }

    @Test
    fun delayedDraftDoesNotInterruptComposingInTheMiddleOfAText() {
        val ime = openEditor()
        compose.runOnIdle { ime.commitText("Add tests", 1) }
        val old = compose.runOnIdle { current }
        compose.runOnIdle {
            ime.setSelection(4, 4)
            ime.setComposingText("uni", 1)
        }
        compose.runOnIdle { rendered.value = old }
        compose.runOnIdle { ime.commitText("unit ", 1) }
        compose.runOnIdle {
            assertEquals("Add unit tests", current.text)
            rendered.value = current
        }
        compose.runOnIdle { ime.commitText("and UI ", 1) }
        compose.runOnIdle {
            assertEquals("Add unit and UI tests", current.text)
            current = ComposerDraft()
            rendered.value = current
        }
        compose.runOnIdle { ime.commitText("New", 1) }
        compose.runOnIdle { assertEquals("New", current.text) }
    }
}
