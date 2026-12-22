package com.example.teethree.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.example.teethree.data.ComposerDraft
import com.example.teethree.data.ApprovalOption
import com.example.teethree.data.ModelSelection
import com.example.teethree.data.RuntimeRequest
import com.example.teethree.data.T3Model
import com.example.teethree.data.T3Project
import com.example.teethree.data.T3Provider
import com.example.teethree.data.T3Thread
import com.example.teethree.data.TimelineItem
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/**
 * A task that has handed its work to subagents is at its busiest while its own run stands still
 * or is over. It has to read as working, everywhere, and say who is doing what.
 */
class SubagentsUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    /** The agent's own run is over; two subagents carry on. */
    private val parked =
        T3Thread(
            id = "clamp", projectId = "showcase", title = "Add clamp helper to math module",
            status = "completed", modelSelection = ModelSelection("codex", "Codex high"),
            activeRunId = null, archived = false,
            preview = "Split it into edge-case tests and an API diff check.",
            updatedAt = "2026-11-06T10:00:00Z",
            pendingBackgroundTasks =
                Json.parseToJsonElement(
                    """[{"taskId":"a","kind":"subagent"},{"taskId":"b","kind":"subagent"}]"""
                ).jsonArray,
        )

    private fun item(id: String, type: String, text: String = "", title: String? = null) =
        TimelineItem(id, type, text, title, "completed", 0, streaming = false)

    private val timeline =
        listOf(
            item("u", "user", "Add a clamp helper next to sum and cover it with tests."),
            item("r1", "tool", title = "Read src/math.ts"),
            item("a", "assistant", "I split this into edge-case tests and an API diff check."),
        )

    private val agents =
        listOf(
            SubagentInfo("a", "Edge-case tests", "Writing NaN & Infinity cases", SubagentState.Active, null, "child-a"),
            SubagentInfo("b", "Docs pass", "Waiting", SubagentState.Active, null, null),
            SubagentInfo("d", "API diff check", "Public surface unchanged", SubagentState.Done, null, "child-d"),
        )

    private var thread by mutableStateOf(parked)
    private var subagents by mutableStateOf(agents)
    private var voiceFirst by mutableStateOf(true)
    private var requests by mutableStateOf(emptyList<RuntimeRequest>())
    private var asking by mutableStateOf<String?>(null)
    private var childWorking by mutableStateOf(false)
    private var steers by mutableStateOf(false)
    private var providers by mutableStateOf(emptyList<T3Provider>())
    private var height by mutableStateOf(915.dp)
    private var width by mutableStateOf(412.dp)
    private val opened = mutableListOf<String>()
    private var stops = 0

    private fun tasks(json: String) = Json.parseToJsonElement(json).jsonArray

    private fun showChat() {
        compose.setContent {
            T3Theme(AppTheme.Dark) {
                CompositionLocalProvider(
                    LocalComposerInputMode provides ComposerInputMode(voice = voiceFirst, onChange = {}),
                ) {
                    Box(Modifier.size(width, height)) {
                        ChatScreen(
                            thread = thread, timeline = timeline, pendingRequests = requests,
                            loading = false, hasOlderMessages = false, historyLoading = false,
                            historyRevision = 0, draft = ComposerDraft(), busy = false, busyLabel = null,
                            canOperate = true, connected = true, error = null, onBack = {},
                            onDraftChange = {}, onCancelTransfer = {}, onAttach = {},
                            onRemoveAttachment = {}, onOpenAttachment = {}, onTools = {},
                            onSettings = {}, onSend = {}, onStop = { stops++ }, onArchive = {},
                            onRespond = { _, _ -> }, onAnswer = { _, _ -> }, onReconnect = {},
                            onLoadOlder = {}, projectLabel = "showcase",
                            subagents = subagents, onOpenSubagent = { opened += it },
                            subagentAsking = asking, childWorking = childWorking,
                            steersFollowUps = steers, providers = providers,
                        )
                    }
                }
            }
        }
    }

    @Test
    fun aTaskWhoseOwnRunIsOverStillReadsAsRunningWhileSubagentsWork() {
        showChat()
        compose.onNodeWithText("Running · 2 subagents · Codex high").assertIsDisplayed()
        // The live step leads the sheet, with Stop, though the agent has no run of its own. It
        // names who is working, not the agent's last step, which finished before its reply.
        compose.onNodeWithText("Subagents at work").assertIsDisplayed()
        compose.onNodeWithText("2 subagents running").assertIsDisplayed()
        compose.onNodeWithText("Read src/math.ts").assertDoesNotExist()
        compose.onNodeWithText("Stop").assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(1, stops) }
        // There is no run to steer: what you say starts the agent's next turn.
        compose.onNodeWithText("Talk").assertIsDisplayed()
        compose.onNodeWithText("Steer").assertDoesNotExist()
        compose.onNodeWithText("Subagents keep working · tap one to focus").assertIsDisplayed()
    }

    @Test
    fun aRunningAgentCountsItsSubagentsFromTheirRecordsAndCanBeSteered() {
        // The agent's own run is going, as the design draws it: the desktop then sends no list
        // of background work, and only the records say who is working.
        thread = parked.copy(status = "running", activeRunId = "run", pendingBackgroundTasks = tasks("[]"))
        steers = true
        showChat()
        compose.onNodeWithText("Running · 2 subagents · Codex high").assertIsDisplayed()
        // Its own step is the news, with who it coordinates.
        compose.onNodeWithText("Read src/math.ts").assertIsDisplayed()
        compose.onNodeWithText("Coordinating 2 subagents · step 1").assertIsDisplayed()
        compose.onNodeWithTag("subagents-tray").assertIsDisplayed()
        compose.onNodeWithText("Stop").assertIsEnabled()
        compose.onNodeWithText("Steer").assertIsDisplayed()
        compose.onNodeWithText("Steer all or tap a subagent to focus").assertIsDisplayed()
    }

    @Test
    fun whereFollowUpsQueueTheDockDoesNotPromiseToSteer() {
        // The same running agent, with follow-ups left to wait for the run to end: the default.
        thread = parked.copy(status = "running", activeRunId = "run", pendingBackgroundTasks = tasks("[]"))
        showChat()
        compose.onNodeWithText("Coordinating 2 subagents · step 1").assertIsDisplayed()
        compose.onNodeWithText("Talk").assertIsDisplayed()
        compose.onNodeWithText("Steer").assertDoesNotExist()
        compose.onNodeWithText("Heard after this run · tap a subagent").assertIsDisplayed()
    }

    @Test
    fun theKeyboardFieldPromisesOnlyWhatAMessageWillDo() {
        voiceFirst = false
        thread = parked.copy(status = "running", activeRunId = "run", pendingBackgroundTasks = tasks("[]"))
        showChat()
        // Follow-ups wait for the run to end, the default: the field does not say "steer".
        compose.onNodeWithText("Reply · heard when this run ends").assertIsDisplayed()
        compose.onNodeWithText("steer", substring = true, ignoreCase = true).assertDoesNotExist()
        steers = true
        compose.onNodeWithText("Reply, or steer the agent…").assertIsDisplayed()
        // Its own run over, there is nothing to steer and nothing to wait for.
        thread = parked
        compose.onNodeWithText("Reply to the agent…").assertIsDisplayed()
    }

    @Test
    fun aRequestForYouDoesNotHideThatTheOthersCarryOn() {
        requests =
            listOf(
                RuntimeRequest(
                    "r", "command", "npm test", canRespond = true,
                    options = listOf(ApprovalOption("accept", "Approve"), ApprovalOption("decline", "Deny")),
                    questions = emptyList(),
                )
            )
        showChat()
        compose.onNodeWithText("Needs your OK · 2 subagents running").assertIsDisplayed()
        compose.onNodeWithText("Waiting · 2 subagents running").assertIsDisplayed()
        compose.onNodeWithText("Stop").assertIsEnabled()
    }

    @Test
    fun aSubagentThatStoppedToAskIsPointedOut() {
        asking = "child-a"
        showChat()
        compose.onNodeWithText("Subagent needs you").assertIsDisplayed()
        // Its row says so in place of the time it has been going, and opens it.
        compose.onNodeWithText("Needs you").assertIsDisplayed()
        compose.onNodeWithText("Waiting for your answer").assertIsDisplayed()
        compose.onNodeWithText("Edge-case tests").performClick()
        compose.runOnIdle { assertEquals(listOf("child-a"), opened) }
    }

    @Test
    fun theSubagentThatNeedsYouKeepsARowHoweverManyAreWorking() {
        // More subagents than the tray lists, and the last of them is the one that asks.
        subagents =
            ('a'..'f').map { SubagentInfo("$it", "Agent $it", "Working", SubagentState.Active, null, "child-$it") }
        asking = "child-f"
        showChat()
        compose.onNodeWithText("and 2 more").assertIsDisplayed()
        compose.onNodeWithText("Needs you").assertIsDisplayed()
        compose.onNodeWithText("Agent f").assertHasClickAction().performClick()
        compose.runOnIdle { assertEquals(listOf("child-f"), opened) }
        // The others kept their places.
        compose.onNodeWithText("Agent a").assertIsDisplayed()
        compose.onNodeWithText("Agent d").assertDoesNotExist()
    }

    @Test
    fun whereThereIsNoRoomForTheTrayTheHeaderLeadsToTheSubagentThatNeedsYou() {
        height = 500.dp
        asking = "child-a"
        showChat()
        // A short window keeps its room for the conversation: no tray, and so no row to tap.
        compose.onNodeWithTag("subagents-tray").assertDoesNotExist()
        compose.onNodeWithText("Subagent needs you").assertIsDisplayed()
        compose.onNodeWithTag("open-asking-cue", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("open-asking").assertHasClickAction().performClick()
        compose.runOnIdle { assertEquals(listOf("child-a"), opened) }
    }

    @Test
    fun onANarrowPhoneTheHeaderStillShowsThatItOpensSomething() {
        // Narrower than any phone: the room the header has left on a small one once the
        // hands-free pill takes its share.
        width = 280.dp
        height = 500.dp
        asking = "child-a"
        showChat()
        // The words may be cut short; what says "this opens" is not.
        compose.onNodeWithTag("open-asking-cue", useUnmergedTree = true).assertIsDisplayed().assertWidthIsEqualTo(16.dp)
        compose.onNodeWithTag("open-asking").assertHasClickAction().performClick()
        compose.runOnIdle { assertEquals(listOf("child-a"), opened) }
    }

    @Test
    fun aHeaderThatOpensNothingShowsNoWayIn() {
        // Working: nothing behind the header to open.
        showChat()
        compose.onNodeWithTag("open-asking-cue", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag("open-asking").assertDoesNotExist()
        // A subagent asks, and so does this conversation: its own request is answered right
        // here first, so the header stays a title.
        asking = "child-a"
        requests =
            listOf(
                RuntimeRequest(
                    "r", "command", "npm test", canRespond = true,
                    options = listOf(ApprovalOption("accept", "Approve"), ApprovalOption("decline", "Deny")),
                    questions = emptyList(),
                )
            )
        compose.onNodeWithText("Needs your OK · 2 subagents running").assertIsDisplayed()
        compose.onNodeWithTag("open-asking-cue", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag("open-asking").assertDoesNotExist()
    }

    @Test
    fun aWatchedPullRequestWaitsQuietly() {
        thread =
            parked.copy(
                pendingBackgroundTasks =
                    tasks("""[{"taskId":"pull-request-watch:github.com/o/r#12","description":"Watching pull request #12","kind":"monitor","awaited":true}]""")
            )
        subagents = emptyList()
        showChat()
        // Parked for days with nobody working: it says what it waits for and claims no run.
        compose.onNodeWithText("Watching pull request #12 · Codex high").assertIsDisplayed()
        compose.onNodeWithText("Stop").assertDoesNotExist()
        compose.onNodeWithText("Talk").assertIsDisplayed()
    }

    @Test
    fun aFailedRunDoesNotReadAsRunning() {
        thread = parked.copy(status = "failed")
        showChat()
        compose.onNodeWithText("Codex high").assertIsDisplayed()
        compose.onNodeWithText("Stop").assertDoesNotExist()
        compose.onNodeWithTag("subagents-tray").assertDoesNotExist()
    }

    @Test
    fun aSubagentsOwnConversationReadsAsWorkingWhileItWorks() {
        // A provider's own subagent: a conversation with no run and nothing in the background.
        thread =
            parked.copy(
                pendingBackgroundTasks = tasks("[]"), creationSource = "provider",
                lineage = Json.parseToJsonElement("""{"parentThreadId":"clamp","relationshipToParent":"subagent"}""").jsonObject,
            )
        subagents = emptyList()
        childWorking = true
        showChat()
        compose.onNodeWithText("Running · Codex high").assertIsDisplayed()
        // Its steps are news. Stopping it is its parent's to do, so no Stop is offered here.
        compose.onNodeWithText("Read src/math.ts").assertIsDisplayed()
        compose.onNodeWithText("Stop").assertDoesNotExist()
        childWorking = false
        compose.onNodeWithText("Running · Codex high").assertDoesNotExist()
        compose.onNodeWithText("Stop").assertDoesNotExist()
    }

    @Test
    fun theHeaderAndTheKeyboardComposerNameTheModelAsTheSwitchDoes() {
        // The catalogue knows the model: both say its name, never its id.
        providers =
            listOf(T3Provider("codex", "Codex", listOf(T3Model("gpt-5.5", "GPT-5.5", isDefault = true)), available = true))
        thread =
            parked.copy(
                status = "running", activeRunId = "run", pendingBackgroundTasks = tasks("[]"),
                modelSelection = ModelSelection("codex", "gpt-5.5"),
            )
        subagents = emptyList()
        voiceFirst = false
        showChat()
        compose.onNodeWithText("Running · GPT-5.5").assertIsDisplayed()
        compose.onNodeWithText("GPT-5.5").assertIsDisplayed()
        compose.onNodeWithText("Running · gpt-5.5").assertDoesNotExist()
        compose.onNodeWithText("gpt-5.5").assertDoesNotExist()
    }

    @Test
    fun theTrayNamesEachSubagentAndOpensItsConversation() {
        showChat()
        compose.onNodeWithTag("subagents-tray").assertIsDisplayed()
        compose.onNodeWithText("Subagents · 2 active · 1 done").assertIsDisplayed()
        compose.onNodeWithText("Parallel").assertIsDisplayed()
        compose.onNodeWithText("Writing NaN & Infinity cases").assertIsDisplayed()
        compose.onNodeWithText("Done").assertIsDisplayed()
        compose.onNodeWithText("Edge-case tests").assertHasClickAction().performClick()
        compose.onNodeWithText("API diff check").performClick()
        // One without a conversation of its own is a line, not a button.
        compose.onNodeWithText("Docs pass").performClick()
        compose.runOnIdle { assertEquals(listOf("child-a", "child-d"), opened) }
    }

    @Test
    fun theCountAloneKeepsTheTaskLiveBeforeTheRecordsArrive() {
        subagents = emptyList()
        showChat()
        compose.onNodeWithText("Running · 2 subagents · Codex high").assertIsDisplayed()
        compose.onNodeWithText("2 subagents running").assertIsDisplayed()
        compose.onNodeWithTag("subagents-tray").assertDoesNotExist()
        compose.onNodeWithText("Subagents keep working while you talk").assertIsDisplayed()
        // Once they are done the task is done: no live step, an ordinary reply.
        thread = parked.copy(pendingBackgroundTasks = tasks("[]"))
        compose.onNodeWithText("Codex high").assertIsDisplayed()
        compose.onNodeWithText("Stop").assertDoesNotExist()
        compose.onNodeWithText("Talk").assertIsDisplayed()
    }

    @Test
    fun theKeyboardComposerCarriesTheTrayInItsOwnBar() {
        voiceFirst = false
        showChat()
        compose.onNodeWithText("2 subagents running").assertIsDisplayed()
        compose.onNodeWithTag("subagents-tray").assertIsDisplayed()
    }

    @Test
    fun theListSaysSubagentsAreRunningInsteadOfDone() {
        compose.setContent {
            T3Theme(AppTheme.Dark) {
                Box(Modifier.size(412.dp, 915.dp)) {
                    WorkspaceScreen(
                        projects = listOf(T3Project("showcase", "showcase", "/repo")),
                        threads = listOf(parked, parked.copy(id = "other", title = "Fix flaky reconnect",
                            pendingBackgroundTasks = Json.parseToJsonElement("[]").jsonArray)),
                        connectionLabel = "devbox", isConnected = true, loading = false, error = null,
                        showArchived = false, onShowArchivedChange = {}, onThreadOpen = {},
                        onNewThread = {}, onSettings = {}, onConnect = {}, onRefresh = {},
                    )
                }
            }
        }
        // It sits with the running tasks, alone there, and its line leads with who is working.
        compose.onNodeWithText("Running · 1").assertIsDisplayed()
        compose.onNodeWithText("Earlier · 1").assertIsDisplayed()
        compose.onNodeWithText("Add clamp helper to math module").assertIsDisplayed()
        compose.onNodeWithText("2 subagents · Split it into edge-case tests and an API diff check.").assertIsDisplayed()
    }

    @Test
    fun theListKeepsAWatchingChatQuietAndRaisesAParentWhoseSubagentAsks() {
        val watching =
            parked.copy(
                id = "watch", title = "Ship the clamp helper",
                pendingBackgroundTasks =
                    tasks("""[{"taskId":"pull-request-watch:github.com/o/r#12","description":"Watching pull request #12","kind":"monitor","awaited":true}]"""),
            )
        val asker =
            parked.copy(
                id = "child", title = "Edge-case tests", needsAttention = true, pendingRequestKind = "command",
                childAwaitsUser = true, pendingBackgroundTasks = tasks("[]"),
                lineage = Json.parseToJsonElement("""{"parentThreadId":"clamp","relationshipToParent":"subagent"}""").jsonObject,
            )
        compose.setContent {
            T3Theme(AppTheme.Dark) {
                Box(Modifier.size(412.dp, 915.dp)) {
                    WorkspaceScreen(
                        projects = listOf(T3Project("showcase", "showcase", "/repo")),
                        threads = listOf(parked, watching, asker),
                        connectionLabel = "devbox", isConnected = true, loading = false, error = null,
                        showArchived = false, onShowArchivedChange = {}, onThreadOpen = {},
                        onNewThread = {}, onSettings = {}, onConnect = {}, onRefresh = {},
                    )
                }
            }
        }
        // The subagent itself is on no list; its parent says it needs you.
        compose.onNodeWithText("Needs you · 1").assertIsDisplayed()
        compose.onNodeWithText("Subagent needs you", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Edge-case tests").assertDoesNotExist()
        // Nobody is working on the watched one: it is not under Running, and says what it waits for.
        compose.onNodeWithText("Running · 1").assertDoesNotExist()
        compose.onNodeWithText("Watching pull request #12 · showcase").assertIsDisplayed()
    }
}
