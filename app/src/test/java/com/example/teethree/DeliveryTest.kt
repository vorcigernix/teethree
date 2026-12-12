package com.example.teethree

import com.example.teethree.data.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.*
import org.junit.Test

class DeliveryTest {
    private val draft = ComposerDraft(
        text = "Review",
        attachments = listOf(ChatAttachment("a", "file", "notes.md", "text/plain", 10)),
        importedShareIds = setOf("share"),
        context = buildJsonObject { put("file", "notes.md") },
    )
    private val queued = AppState(outbox = mapOf("a:t" to listOf(draft)))
    private val request = RuntimeRequest("same", "command", "Run tests?", true,
        listOf(ApprovalOption("accept", "Allow once")), emptyList())

    @Test fun queuedEditPreservesAttachmentsAndContext() {
        val edited = queued.takeQueued("a:t", 0, true)
        assertEquals(draft, edited.drafts["a:t"])
        assertTrue(edited.outbox.isEmpty())
        val occupied = queued.copy(drafts = mapOf("a:t" to draft.copy(text = "")))
        assertEquals(occupied.delivery(), occupied.takeQueued("a:t", 0, true).delivery())
        assertEquals(occupied.drafts, occupied.takeQueued("a:t", 0, false).drafts)
    }

    @Test fun activeSendCannotBeRemoved() {
        val active = queued.copy(sendingQueue = "a:t")
        assertEquals(active, active.takeQueued("a:t", 0, false))
    }

    @Test fun repliesSurviveRestartAndAreScopedToConnectionAndThread() {
        val first = PendingReply("a", "t", request, "accept")
        val second = PendingReply("b", "t", request, "decline")
        val other = PendingReply("b", "u", request, "accept")
        val state = queued.copy(pendingReplies = listOf(first, second, other))
        val restored = Json.decodeFromString<DeliverySnapshot>(Json.encodeToString(state.delivery()))
        assertEquals(state.delivery(), restored)
        val remaining = state.withoutDeliveryFor(setOf("a"))
        assertTrue(remaining.outbox.isEmpty())
        assertEquals(listOf(second, other), remaining.pendingReplies)
    }
}
