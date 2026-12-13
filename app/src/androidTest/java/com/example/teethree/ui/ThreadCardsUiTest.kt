package com.example.teethree.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.example.teethree.data.ChangedFile
import com.example.teethree.data.ComposerDraft
import com.example.teethree.data.ModelSelection
import com.example.teethree.data.T3Thread
import com.example.teethree.data.TimelineItem
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** The thread shows outcomes: the plan, the files changed, and steps folded into one line. */
class ThreadCardsUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun item(id: String, type: String, text: String = "", title: String? = null) =
        TimelineItem(id, type, text, title, "completed", 0, streaming = false)

    // As the desktop sends it: edits name their file and carry no diff; the run's checkpoint
    // says what changed and by how much.
    private val steps =
        listOf(
            item("u", "user", "Add a clamp helper next to sum and cover it with tests."),
            item("todo", "todo_list", "completed: Add clamp next to sum\ncompleted: Cover it with tests\nrunning: Document the edge cases"),
            item("r1", "tool", title = "Read package.json"),
            item("r2", "tool", title = "Read src/math.ts"),
            item("e1", "file_change", "src/math.ts", title = "edit"),
            item("e2", "file_change", "test/math.test.ts", title = "write"),
            item("a", "assistant", "The helper is ready."),
        )
    private val checkpoint =
        item("cp", "checkpoint")
            .copy(
                files = listOf(ChangedFile("src/math.ts", 2, 1), ChangedFile("test/math.test.ts", 3, 0)),
                checkpointId = "saved-1",
            )

    private var timeline by mutableStateOf(steps + checkpoint)
    private var live by mutableStateOf(PlanLive.Working)
    private var running by mutableStateOf(false)
    private var reviewable by mutableStateOf(setOf("saved-1"))
    private var reviewing by mutableStateOf<String?>(null)
    private val reviews = mutableListOf<String?>()

    private fun show() {
        compose.setContent {
            T3Theme(AppTheme.Dark) {
                ChatTimeline(
                    timeline, Modifier.size(412.dp, 800.dp),
                    planLive = live, onReviewChanges = { reviews += it.checkpointId },
                    reviewable = reviewable, reviewing = reviewing, turnRunning = running,
                )
            }
        }
    }

    @Test
    fun thePlanSitsUnderTheRequestAndSaysWhatIsHappeningNow() {
        show()
        compose.onNodeWithTag("plan-card").assertIsDisplayed()
        compose.onNodeWithText("2 of 3").assertIsDisplayed()
        compose.onNodeWithText("Document the edge cases").assertIsDisplayed()
        compose.onNodeWithText("Now").assertIsDisplayed()
        // The same step, once the agent has stopped to ask.
        live = PlanLive.WaitingOnYou
        compose.onNodeWithText("Waiting for you").assertIsDisplayed()
        compose.onNodeWithText("Now").assertDoesNotExist()
        // The to-do list is the card, not a step of its own: the steps are counted without it.
        compose.onNodeWithText("Explored 2 files · edited 2 files").assertIsDisplayed()
    }

    @Test
    fun theReplyCarriesTheFilesItChangedAndOpensThatRunsDiff() {
        show()
        compose.onNodeWithTag("changes-card").assertIsDisplayed()
        compose.onNodeWithText("2 files changed").assertIsDisplayed()
        compose.onNodeWithText("test/math.test.ts").assertIsDisplayed()
        compose.onNodeWithText("+5").assertIsDisplayed()
        // Removed lines show on the file they came from and in the total.
        compose.onAllNodesWithText("−1").assertCountEquals(2)
        compose.onNodeWithText("Review diff").performClick()
        // The card asks for its own checkpoint, not for the whole conversation.
        compose.runOnIdle { assertEquals(listOf<String?>("saved-1"), reviews) }
        // While it is on its way the button says so and takes no more taps.
        reviewing = "saved-1"
        compose.onNodeWithText("Opening…").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, reviews.size) }
    }

    @Test
    fun aCardWhoseChangesTheDesktopCannotShowOffersNoDiff() {
        // The checkpoint of a run you stopped, or of a conversation restored past it.
        reviewable = emptySet()
        show()
        compose.onNodeWithText("2 files changed").assertIsDisplayed()
        compose.onNodeWithText("Review diff").assertDoesNotExist()
    }

    @Test
    fun withoutACheckpointTheFilesAreNamedAndNoLinesAreMadeUp() {
        timeline = steps
        show()
        compose.onNodeWithText("2 files changed").assertIsDisplayed()
        compose.onNodeWithText("src/math.ts").assertIsDisplayed()
        // The desktop sends no diff: unknown is not "+0", and there is none to open.
        compose.onAllNodesWithText("+", substring = true).assertCountEquals(0)
        compose.onNodeWithText("Review diff").assertDoesNotExist()
    }

    @Test
    fun aTurnStillGoingHasNoChangesCardUntilItIsOver() {
        timeline = steps
        running = true
        show()
        compose.onNodeWithText("The helper is ready.").assertIsDisplayed()
        compose.onNodeWithTag("changes-card").assertDoesNotExist()
        running = false
        compose.onNodeWithTag("changes-card").assertIsDisplayed()
    }

    @Test
    fun aRunStoppedBeforeItRepliedStillShowsWhatItChanged() {
        timeline = steps.dropLast(1) + checkpoint
        show()
        compose.onNodeWithText("The helper is ready.").assertDoesNotExist()
        compose.onNodeWithTag("changes-card").assertIsDisplayed()
        compose.onNodeWithText("+5").assertIsDisplayed()
        // Failed before it was saved: the edits it made are still named, under its steps.
        timeline = steps.dropLast(1)
        compose.onNodeWithTag("changes-card").assertIsDisplayed()
        compose.onNodeWithText("test/math.test.ts").assertIsDisplayed()
    }

    @Test
    fun stepsAreOneLineUntilOpened() {
        show()
        compose.onNodeWithText("Explored 2 files · edited 2 files").assertIsDisplayed()
        compose.onNodeWithText("package.json").assertDoesNotExist()
        compose.onNodeWithText("Explored 2 files · edited 2 files").performClick()
        compose.onNodeWithText("package.json").assertIsDisplayed()
    }

    @androidx.compose.runtime.Composable
    private fun Chat(loadDiff: suspend (String) -> String) {
        T3Theme(AppTheme.Dark) {
            CompositionLocalProvider(LocalComposerInputMode provides ComposerInputMode(voice = true, onChange = {})) {
                Box(Modifier.size(412.dp, 915.dp)) {
                    ChatScreen(
                        thread =
                            T3Thread(
                                id = "clamp", projectId = "showcase", title = "Add clamp helper", status = "completed",
                                modelSelection = ModelSelection("codex", "Codex high"), activeRunId = null,
                                archived = false, preview = "", updatedAt = "2026-11-06T10:00:00Z",
                            ),
                        timeline = timeline, pendingRequests = emptyList(),
                        loading = false, hasOlderMessages = false, historyLoading = false,
                        historyRevision = 0, draft = ComposerDraft(), busy = false, busyLabel = null,
                        canOperate = true, connected = true, error = null, onBack = {},
                        onDraftChange = {}, onCancelTransfer = {}, onAttach = {},
                        onRemoveAttachment = {}, onOpenAttachment = {}, onTools = {},
                        onSettings = {}, onSend = {}, onStop = {}, onArchive = {},
                        onRespond = { _, _ -> }, onAnswer = { _, _ -> }, onReconnect = {},
                        onLoadOlder = {}, projectLabel = "showcase",
                        loadDiff = loadDiff,
                        reviewable = setOf("saved-1"),
                    )
                }
            }
        }
    }

    @Test
    fun reviewDiffOpensWhatThatCheckpointSaved() {
        val asked = mutableListOf<String>()
        val diff = CompletableDeferred<String>()
        compose.setContent { Chat { id -> asked += id; diff.await() } }
        compose.onNodeWithText("Review diff").performClick()
        // Asked for, and saying so, until the desktop answers.
        compose.onNodeWithText("Opening…").assertIsDisplayed()
        compose.runOnIdle { assertEquals(listOf("saved-1"), asked) }
        diff.complete("diff --git a/src/math.ts b/src/math.ts\n+export const clamp = 1")
        compose.onNodeWithText("Saved changes").assertIsDisplayed()
        compose.onNodeWithText("+export const clamp = 1").assertIsDisplayed()
    }

    @Test
    fun whatYouOpenedIsStillOpenAfterTurningThePhone() {
        val asked = mutableListOf<String>()
        val restore = StateRestorationTester(compose)
        restore.setContent { Chat { id -> asked += id; "diff --git a/src/math.ts b/src/math.ts\n+export const clamp = 1" } }
        // A folded run of steps, opened to read it.
        compose.onNodeWithText("Explored 2 files · edited 2 files").performClick()
        compose.onNodeWithText("package.json").assertIsDisplayed()
        restore.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("package.json").assertIsDisplayed()
        // A diff, turned to landscape to read its wide lines: it comes back, loaded again
        // rather than kept, since a patch is too large to save.
        compose.onNodeWithText("Review diff").performClick()
        compose.onNodeWithText("+export const clamp = 1").assertIsDisplayed()
        restore.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Saved changes").assertIsDisplayed()
        compose.onNodeWithText("+export const clamp = 1").assertIsDisplayed()
        compose.runOnIdle { assertEquals(listOf("saved-1", "saved-1"), asked) }
    }

    @Test
    fun aDiffYouNeverSawDoesNotOpenByItselfWhenYouComeBack() {
        val asked = mutableListOf<String>()
        val diff = CompletableDeferred<String>()
        val restore = StateRestorationTester(compose)
        restore.setContent { Chat { id -> asked += id; diff.await() } }
        compose.onNodeWithText("Review diff").performClick()
        compose.onNodeWithText("Opening…").assertIsDisplayed()
        // You left before it arrived. Coming back, the card is as it was: asking again is a tap,
        // and nothing covers the conversation on its own.
        restore.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Review diff").assertIsDisplayed()
        compose.onNodeWithText("Opening…").assertDoesNotExist()
        diff.complete("diff --git a/src/math.ts b/src/math.ts\n+export const clamp = 1")
        compose.waitForIdle()
        compose.onNodeWithText("Saved changes").assertDoesNotExist()
        compose.runOnIdle { assertEquals(listOf("saved-1"), asked) }
    }

    /** The chat as the app hosts it: its saved state is kept while you are somewhere else. */
    private var here by mutableStateOf(true)

    @androidx.compose.runtime.Composable
    private fun Hosted(loadDiff: suspend (String) -> String) {
        val kept = rememberSaveableStateHolder()
        if (here) kept.SaveableStateProvider("clamp") { Chat(loadDiff) }
    }

    private val patch = "diff --git a/src/math.ts b/src/math.ts\n+export const clamp = 1"

    @Test
    fun aDiffBeingBroughtBackIsLetGoIfYouLeaveBeforeItArrives() {
        val asked = mutableListOf<String>()
        val again = CompletableDeferred<String>()
        val restore = StateRestorationTester(compose)
        restore.setContent { Hosted { id -> asked += id; if (asked.size == 1) patch else again.await() } }
        compose.onNodeWithText("Review diff").performClick()
        compose.onNodeWithText("Saved changes").assertIsDisplayed()
        // Turned to landscape, it is on its way back...
        restore.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Opening…").assertIsDisplayed()
        // ...and you go to the list before it arrives. Back in the conversation nothing opens
        // by itself, now or when the answer comes.
        here = false
        compose.waitForIdle()
        here = true
        compose.onNodeWithText("Review diff").assertIsDisplayed()
        again.complete(patch)
        compose.waitForIdle()
        compose.onNodeWithText("Saved changes").assertDoesNotExist()
        compose.runOnIdle { assertEquals(listOf("saved-1", "saved-1"), asked) }
    }

    @Test
    fun aDiffYouWereReadingIsThereWhenYouComeBackToTheConversation() {
        val asked = mutableListOf<String>()
        compose.setContent { Hosted { id -> asked += id; patch } }
        compose.onNodeWithText("Review diff").performClick()
        compose.onNodeWithText("+export const clamp = 1").assertIsDisplayed()
        // Folded to the tabletop and back, say: the conversation's screen went away with the
        // diff on it.
        here = false
        compose.waitForIdle()
        compose.onNodeWithText("Saved changes").assertDoesNotExist()
        here = true
        compose.onNodeWithText("+export const clamp = 1").assertIsDisplayed()
        compose.runOnIdle { assertEquals(listOf("saved-1", "saved-1"), asked) }
    }

    @Test
    fun aDiffThatCannotBeBroughtBackIsLetGoQuietly() {
        var calls = 0
        val restore = StateRestorationTester(compose)
        restore.setContent {
            Chat { if (++calls == 1) patch else throw IllegalStateException("The desktop could not read that checkpoint.") }
        }
        compose.onNodeWithText("Review diff").performClick()
        compose.onNodeWithText("Saved changes").assertIsDisplayed()
        restore.emulateSavedInstanceStateRestore()
        // Nobody asked just now: no dialog about it, and the card is ready to be asked again.
        compose.onNodeWithText("Review diff").assertIsDisplayed()
        compose.onNodeWithText("Couldn't open the diff").assertDoesNotExist()
        compose.onNodeWithText("Saved changes").assertDoesNotExist()
        compose.runOnIdle { assertEquals(2, calls) }
    }

    @Test
    fun aDiffThatCannotBeLoadedSaysSoOnceAndLeavesTheCardReady() {
        compose.setContent { Chat { throw IllegalStateException("The desktop could not read that checkpoint.") } }
        compose.onNodeWithText("Review diff").performClick()
        compose.onNodeWithText("Couldn't open the diff").assertIsDisplayed()
        compose.onNodeWithText("The desktop could not read that checkpoint.").assertIsDisplayed()
        compose.onNodeWithText("OK").performClick()
        compose.onNodeWithText("Couldn't open the diff").assertDoesNotExist()
        compose.onNodeWithText("Review diff").assertIsDisplayed()
    }
}
