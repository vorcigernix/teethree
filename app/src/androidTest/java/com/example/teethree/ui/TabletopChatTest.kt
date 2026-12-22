package com.example.teethree.ui

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.example.teethree.data.ApprovalOption
import com.example.teethree.data.ComposerDraft
import com.example.teethree.data.ModelSelection
import com.example.teethree.data.RuntimeRequest
import com.example.teethree.data.T3Thread
import com.example.teethree.data.TimelineItem
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class TabletopChatTest {
    @get:Rule val compose = createComposeRule()

    private val thread =
        T3Thread(
            id = "thread",
            projectId = "showcase",
            title = "Add clamp helper",
            status = "running",
            modelSelection = ModelSelection("codex", "Codex · high"),
            activeRunId = null,
            archived = false,
            preview = "",
            updatedAt = "",
        )

    private fun item(id: String, type: String, text: String = "", title: String? = null) =
        TimelineItem(id, type, text, title, "completed", 0, streaming = false)

    private val timeline =
        listOf(
            item("u", "user", "Add a clamp helper next to sum and cover it with tests."),
            item("r1", "tool", title = "Read package.json"),
            item("r2", "tool", title = "Read src/math.ts"),
            item("e1", "file_change", "src/math.ts"),
            item("e2", "file_change", "test/math.test.ts"),
            item(
                "a",
                "assistant",
                "All six tests pass. I'd like to write two files, **src/math.ts** and `test/math.test.ts`. Should I go ahead?",
            ),
        )

    private val approval =
        RuntimeRequest(
            "request",
            "approval",
            "Write 2 files?",
            canRespond = true,
            options =
                listOf(
                    ApprovalOption("accept", "Allow once"),
                    ApprovalOption("acceptForSession", "Always"),
                    ApprovalOption("decline", "Decline"),
                ),
            questions = emptyList(),
        )

    @Test
    fun tabletopSplitsAtTheHingeAndAnswersTheApproval() {
        val responses = mutableStateListOf<String>()
        compose.setContent {
            T3Theme(AppTheme.Light) {
                val hinge = with(androidx.compose.ui.platform.LocalDensity.current) { 470.dp.toPx() }
                TabletopChat(
                    hingeTop = hinge,
                    hingeBottom = hinge,
                    thread = thread,
                    projectLabel = "showcase",
                    modelLabel = "Codex · high",
                    modeLabel = "Ask first",
                    timeline = timeline,
                    pendingRequests = listOf(approval),
                    draft = ComposerDraft(),
                    busy = false,
                    canOperate = true,
                    onBack = {},
                    onKeyboard = {},
                    onDraftChange = {},
                    onSend = {},
                    onStop = {},
                    onRespond = { _, decision -> responses += decision },
                    onAttach = {},
                )
            }
        }
        compose.onNodeWithTag("tabletop-chat").assertIsDisplayed()
        compose.onNodeWithText("Explored 2 files").assertIsDisplayed()
        compose.onNodeWithText("Say “allow” or “no”").assertIsDisplayed()
        // The run waits on you, not on its work: the line over the reply says so, as the chat
        // header does.
        compose.onNodeWithTag("tabletop-state").assertTextEquals("Needs your OK")
        compose.onNodeWithText("Working…").assertDoesNotExist()
        compose.onNodeWithText("Always").performClick()
        compose.onNodeWithText("Confirm").assertIsDisplayed()
        compose.runOnIdle { assertEquals(emptyList<String>(), responses) }
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Allow once").performClick()
        compose.runOnIdle { assertEquals(listOf("accept"), responses) }
    }

    private fun showTabletop(
        shown: T3Thread,
        steers: Boolean = false,
        asking: String? = null,
        onOpen: (() -> Unit)? = null,
        backToParent: Boolean = false,
        onBack: () -> Unit = {},
    ) {
        compose.setContent {
            T3Theme(AppTheme.Dark) {
                val hinge = with(androidx.compose.ui.platform.LocalDensity.current) { 470.dp.toPx() }
                TabletopChat(
                    hingeTop = hinge, hingeBottom = hinge, thread = shown, projectLabel = "showcase",
                    modelLabel = "Codex · high", modeLabel = "Ask first", timeline = timeline,
                    pendingRequests = emptyList(), draft = ComposerDraft(), busy = false,
                    canOperate = true, onBack = onBack, onKeyboard = {}, onDraftChange = {}, onSend = {},
                    onStop = {}, onRespond = { _, _ -> }, onAttach = {},
                    steersFollowUps = steers, asking = asking, onOpenAsking = onOpen,
                    backToParent = backToParent,
                )
            }
        }
    }

    @Test
    fun withItsOwnRunOverTheRunCardDoesNotPromiseToSteer() {
        // The agent's run completed and a subagent carries on: what you say starts its next turn.
        showTabletop(thread.copy(status = "completed", runningSubagentCount = 1), steers = true)
        compose.onNodeWithText("1 subagent running").assertIsDisplayed()
        compose.onNodeWithText("Talk to it. What you say starts its next turn.").assertIsDisplayed()
    }

    @Test
    fun aRunThatFollowUpsSteerSaysSo() {
        showTabletop(thread.copy(activeRunId = "run"), steers = true)
        compose.onNodeWithText("Agent running").assertIsDisplayed()
        compose.onNodeWithText("Talk to steer it. It hears you between steps.").assertIsDisplayed()
    }

    @Test
    fun aRunThatFollowUpsWaitForSaysWhenItHearsYou() {
        showTabletop(thread.copy(activeRunId = "run"))
        compose.onNodeWithTag("tabletop-state").assertTextEquals("Working…")
        compose.onNodeWithText("Talk to it. It hears you when this run ends.").assertIsDisplayed()
    }

    @Test
    fun aSubagentThatNeedsYouTakesTheCardAndLeadsToIt() {
        var opened = 0
        showTabletop(
            thread.copy(status = "completed", runningSubagentCount = 1),
            asking = "Subagent needs you", onOpen = { opened++ },
        )
        // The work is blocked on you: that comes before "1 subagent running", on the card and in
        // the line over the reply.
        compose.onNodeWithText("It has stopped on something only you can settle.").assertIsDisplayed()
        compose.onNodeWithTag("tabletop-state").assertTextEquals("Subagent needs you")
        compose.onNodeWithText("Working…").assertDoesNotExist()
        compose.onNodeWithText("1 subagent running").assertDoesNotExist()
        compose.onNodeWithText("Open it").performClick()
        compose.runOnIdle { assertEquals(1, opened) }
    }

    @Test
    fun backSaysWhereItLeads() {
        // From a subagent's own conversation, back is the conversation it works for.
        var back = 0
        showTabletop(thread, backToParent = true, onBack = { back++ })
        compose.onNodeWithContentDescription("Back to conversations").assertDoesNotExist()
        compose.onNodeWithContentDescription("Back to the parent conversation").performClick()
        compose.runOnIdle { assertEquals(1, back) }
    }

    @Test
    fun backFromATaskLeadsToTheList() {
        showTabletop(thread)
        compose.onNodeWithContentDescription("Back to conversations").assertIsDisplayed()
    }

    @Test
    fun spokenMessagesAreLabelledAndStepsFoldIntoOneLine() {
        SpokenMessages.record(
            InstrumentationRegistry.getInstrumentation().targetContext,
            timeline.first().text,
            6_000,
        )
        compose.setContent {
            T3Theme(AppTheme.Light) {
                ChatTimeline(
                    timeline,
                    Modifier.size(412.dp, 700.dp),
                )
            }
        }
        compose.onNodeWithText("Voice · 0:06").assertIsDisplayed()
        compose.onNodeWithText("Explored 2 files · edited 2 files").assertIsDisplayed()
        // Folded away until the header is tapped.
        compose.onNodeWithText("package.json").assertDoesNotExist()
        compose.onNodeWithText("Explored 2 files · edited 2 files").performClick()
        compose.onNodeWithText("package.json").assertIsDisplayed()
    }
}
