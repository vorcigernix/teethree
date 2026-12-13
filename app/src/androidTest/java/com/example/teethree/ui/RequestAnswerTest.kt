package com.example.teethree.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.example.teethree.data.ApprovalOption
import com.example.teethree.data.ComposerDraft
import com.example.teethree.data.ModelSelection
import com.example.teethree.data.RuntimeRequest
import com.example.teethree.data.T3Project
import com.example.teethree.data.T3Thread
import com.example.teethree.data.UserQuestion
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Answering requests where they show up: on the chat list and in the conversation's dock. */
class RequestAnswerTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun thread(id: String, title: String, kind: String = "command") = T3Thread(
        id = id, projectId = "showcase", title = title, status = "running",
        modelSelection = ModelSelection("codex", "Codex · high"), activeRunId = "run",
        archived = false, preview = "", updatedAt = "2026-11-06T10:00:00Z",
        needsAttention = true, pendingRequestKind = kind,
    )

    private val command = RuntimeRequest(
        "run-tests", "command", "npm test -- math", canRespond = true,
        options = listOf(
            ApprovalOption("accept", "Approve"),
            ApprovalOption("acceptForSession", "Always allow npm test in showcase"),
            ApprovalOption("decline", "Deny"),
        ),
        questions = emptyList(),
    )

    private val question = RuntimeRequest(
        "runtime", "user_input", "", canRespond = true, options = emptyList(),
        questions = listOf(UserQuestion("q", "Which runtime?", listOf("Node", "Bun"))),
    )

    private val responses = mutableStateListOf<Triple<String, String, String>>()

    private fun showList(requests: Map<String, RuntimeRequest>, answering: Set<String> = emptySet()) {
        compose.setContent {
            T3Theme(AppTheme.Dark) {
                Box(Modifier.size(412.dp, 915.dp)) {
                    WorkspaceScreen(
                        projects = listOf(T3Project("showcase", "showcase", "/repo")),
                        threads = listOf(
                            thread("clamp", "Add clamp helper"),
                            thread("ask", "Choose runtime", kind = "user_input"),
                        ),
                        connectionLabel = "devbox", isConnected = true, loading = false, error = null,
                        showArchived = false, onShowArchivedChange = {}, onThreadOpen = {},
                        onNewThread = {}, onSettings = {}, onConnect = {}, onRefresh = {},
                        listRequests = requests,
                        answeringThreadIds = answering,
                        onListRespond = { ref, request, decision ->
                            responses += Triple(ref.threadId, request.id, decision)
                        },
                    )
                }
            }
        }
    }

    @Test
    fun aPlainApprovalIsAnsweredFromTheList() {
        showList(mapOf("clamp" to command, "ask" to question))
        compose.onNodeWithText("npm test -- math").assertIsDisplayed()
        compose.onNodeWithText("Approve").performClick()
        compose.runOnIdle { assertEquals(listOf(Triple("clamp", "run-tests", "accept")), responses.toList()) }
        // Questions need typing or choosing, so they open the chat instead.
        compose.onNodeWithText("Answer").assertIsDisplayed()
    }

    @Test
    fun anAnswerOnItsWayShowsSending() {
        showList(mapOf("clamp" to command), answering = setOf("clamp"))
        compose.onNodeWithText("Sending…").assertIsDisplayed()
        compose.onNodeWithText("Approve").assertDoesNotExist()
    }

    private fun showChat() {
        compose.setContent {
            T3Theme(AppTheme.Dark) {
                CompositionLocalProvider(
                    LocalComposerInputMode provides ComposerInputMode(voice = true, onChange = {}),
                ) {
                    Box(Modifier.size(412.dp, 915.dp)) {
                        ChatScreen(
                            thread = thread("clamp", "Add clamp helper"),
                            timeline = emptyList(), pendingRequests = listOf(command),
                            loading = false, hasOlderMessages = false, historyLoading = false,
                            historyRevision = 0, draft = ComposerDraft(), busy = false, busyLabel = null,
                            canOperate = true, connected = true, error = null, onBack = {},
                            onDraftChange = {}, onCancelTransfer = {}, onAttach = {},
                            onRemoveAttachment = {}, onOpenAttachment = {}, onTools = {},
                            onSettings = {}, onSend = {}, onStop = {}, onArchive = {},
                            onRespond = { id, decision -> responses += Triple("clamp", id, decision) },
                            onAnswer = { _, _ -> }, onReconnect = {}, onLoadOlder = {},
                            canQueue = false, projectLabel = "showcase",
                        )
                    }
                }
            }
        }
    }

    @Test
    fun theRequestTakesTheDockWithVoiceAndAStandingAllow() {
        showChat()
        compose.onNodeWithTag("request-dock").assertIsDisplayed()
        compose.onNodeWithTag("voice-dock").assertDoesNotExist()
        compose.onNodeWithText("Always allow npm test in showcase").assertIsDisplayed()
        // The standing allow is a switch, not a third button; Approve uses it, after a confirm.
        compose.onNodeWithTag("always-allow").performClick()
        compose.onNodeWithText("Approve").performClick()
        compose.onNodeWithText("Confirm").performClick()
        compose.runOnIdle {
            assertEquals(listOf(Triple("clamp", "run-tests", "acceptForSession")), responses.toList())
        }
    }

    @Test
    fun deniedWithoutTheSwitchIsAPlainDecline() {
        showChat()
        compose.onNodeWithText("Deny").performClick()
        compose.runOnIdle { assertEquals(listOf(Triple("clamp", "run-tests", "decline")), responses.toList()) }
    }
}
